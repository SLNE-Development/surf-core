package dev.slne.surf.core.core.client.transaction.command

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.api.transaction.TransactionOutcomeUnknownException
import dev.slne.surf.core.api.transaction.TransactionResult
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.currency.CurrencyDisabledException
import dev.slne.surf.core.api.transaction.currency.CurrencyScale
import dev.slne.surf.core.api.transaction.currency.CurrencyScale.Companion.maxValue
import dev.slne.surf.core.api.transaction.data.TransactionData
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.transaction.ClientTransactionService
import dev.slne.surf.core.core.client.transaction.TransactionClient
import dev.slne.surf.core.core.client.transaction.TransactionEvents
import dev.slne.surf.core.core.client.transaction.TransactionMessages
import dev.slne.surf.core.core.client.transaction.TransactionMessages.translate
import dev.slne.surf.core.core.client.transaction.account.ClientAccountService
import dev.slne.surf.core.core.client.transaction.currency.ClientCurrencyService
import dev.slne.surf.core.core.client.transaction.redis.events.pay.PaymentReceivedEvent
import dev.slne.surf.core.core.client.transaction.redis.events.transaction.AdminTransactionEvent
import dev.slne.surf.core.core.client.util.resolvePlayerName
import dev.slne.surf.core.core.client.util.usernameOrUuid
import dev.slne.surf.core.core.common.transaction.ExternalDepositResult
import dev.slne.surf.core.core.common.transaction.ExternalDeposits
import dev.slne.surf.core.core.common.transaction.TransactionAmounts
import dev.slne.surf.core.core.common.transaction.currency.CurrencyCreateResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyDefaultResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyEnabledResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyImpl
import dev.slne.surf.core.core.common.transaction.currency.CurrencyTransferableResult
import java.math.BigDecimal
import java.util.*
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CancellationException
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent

/**
 * A notice dialog of `/pay` (or a chat message where surf-transaction sent one).
 */
sealed interface PayOutcome {
    data class Notice(val title: Component, val body: Component) : PayOutcome
    data class Chat(val message: Component) : PayOutcome
}

/**
 * The transaction commands every platform runs: the platforms parse the arguments, check the
 * permissions and show the dialogs; everything is rendered in the sender's `language`.
 */
object TransactionCommands {
    private val log = logger()

    /**
     * The initiator of admin transactions made from the console (the nil UUID); an admin's own
     * transactions carry the admin's UUID.
     */
    val CONSOLE_INITIATOR: UUID = UUID(0, 0)

    private fun fail(language: String, key: String, vararg placeholders: Pair<String, Any?>) =
        failure(translate(language, key, *placeholders))

    private fun answer(language: String, key: String, vararg placeholders: Pair<String, Any?>) =
        reply(translate(language, key, *placeholders))

    // ---------------------------------------------------------------------------------------
    // /balance
    // ---------------------------------------------------------------------------------------

    /**
     * The balance of [target] in [currency] for the viewer [viewer] (`null` for the console);
     * [seesDisabled] lets admins query disabled currencies.
     */
    suspend fun balance(
        viewer: UUID?,
        target: UUID,
        currency: Currency,
        seesDisabled: Boolean,
        showCurrencyHint: Boolean,
        language: String
    ): CommandOutcome {
        val balance = try {
            if (target == viewer) {
                SurfPlayer(target).balance(currency, ignoreDisabled = seesDisabled)
            } else {
                // Looking at someone else's balance must not create an account for them.
                val account = ClientAccountService.findDefaultAccount(target)
                if (account != null) {
                    SurfTransactionApi.balance(account, currency, ignoreDisabled = seesDisabled)
                } else {
                    if (!currency.enabled && !seesDisabled) return failure(TransactionMessages.disabled(language, currency))
                    BigDecimal.ZERO
                }
            }
        } catch (_: CurrencyDisabledException) {
            return failure(TransactionMessages.disabled(language, currency))
        }

        var message = if (target == viewer) {
            translate(language, "transaction.balance.own", "amount" to currency.format(balance))
        } else {
            translate(
                language,
                "transaction.balance.other",
                "player" to usernameOrUuid(target),
                "amount" to currency.format(balance)
            )
        }

        if (!currency.enabled) {
            message = message.append(translate(language, "transaction.currency.disabled-tag"))
        }

        if (showCurrencyHint && target == viewer) {
            val command = translate(language, "transaction.balance.currency-hint-command")
                .hoverEvent(HoverEvent.showText(translate(language, "transaction.balance.currency-hint-hover")))
                .clickEvent(ClickEvent.suggestCommand("/balance "))
            message = message.appendNewline()
                .append(translate(language, "transaction.balance.currency-hint", "command" to command))
        }

        return reply(message)
    }

    // ---------------------------------------------------------------------------------------
    // /pay
    // ---------------------------------------------------------------------------------------

    /**
     * Checks a payment of [amount] of [currency] (the default currency, read once by the caller
     * and passed on to [confirmationBody] and [pay]) from [sender] to [receiver] before the
     * confirmation dialog: `null` when it may go ahead, otherwise the failure.
     */
    fun checkPayment(
        sender: UUID,
        receiver: UUID,
        amount: Double,
        currency: Currency,
        language: String
    ): CommandOutcome? {
        if (sender == receiver) return fail(language, "transaction.pay.self")

        val config = TransactionClient.config.value
        if (amount < config.payMinimum || amount > config.payMaximum) {
            return fail(
                language,
                "transaction.pay.amount-out-of-range",
                "minimum" to currency.format(config.payMinimum),
                "maximum" to currency.format(config.payMaximum)
            )
        }

        invalidAmount(language, currency, amount.toBigDecimal())?.let { return it }
        if (!currency.transferable) return failure(TransactionMessages.transfersLocked(language, currency))

        return null
    }

    /**
     * The failure for an [amount] that cannot be booked in [currency] (not positive, more
     * fractional digits than the currency has, too large; see [TransactionAmounts]), or `null`.
     * Shown before anything is booked, so the amount a sender confirms is exactly the one booked.
     */
    private fun invalidAmount(language: String, currency: Currency, amount: BigDecimal): CommandOutcome? {
        TransactionAmounts.problem(amount, currency.scale) ?: return null
        return fail(
            language,
            "transaction.amount.invalid",
            "amount" to amount.toPlainString(),
            "currency" to currency.displayName,
            "decimals" to currency.scale.fractionDigits,
            "maximum" to currency.format(currency.scale.maxValue())
        )
    }

    fun confirmationTitle(language: String) = translate(language, "transaction.pay.confirm-title")
    fun confirmationCancel(language: String) = translate(language, "transaction.pay.confirm-cancel")
    fun confirmationConfirm(language: String) = translate(language, "transaction.pay.confirm-confirm")

    fun confirmationBody(language: String, receiverName: String, amount: Double, currency: Currency) = translate(
        language,
        "transaction.pay.confirm-body",
        "receiver" to receiverName,
        "amount" to currency.format(amount)
    )

    /** The notice shown when the payment failed or was cancelled. */
    fun paymentFailed(language: String) = PayOutcome.Notice(
        translate(language, "transaction.pay.failure-title"),
        translate(language, "transaction.pay.failure-body")
    )

    /**
     * Transfers [amount] of [currency] from [sender] to [receiver] after confirming; [currency] is
     * the one the sender confirmed, even if the default currency changed meanwhile.
     */
    suspend fun pay(
        sender: UUID,
        senderName: String,
        receiver: UUID,
        receiverName: String,
        amount: Double,
        currency: Currency,
        language: String
    ): PayOutcome {
        val identifier = UUID.randomUUID()
        val result = try {
            SurfPlayer(sender).transfer(
                amount = amount.toBigDecimal(),
                currency = currency,
                receiver = SurfPlayer(receiver).defaultAccount(),
                identifier = identifier
            )
        } catch (cause: TransactionOutcomeUnknownException) {
            log.atWarning().withCause(cause)
                .log("Outcome of the payment %s of %s (%s) to %s is unknown", identifier, senderName, sender, receiver)
            return PayOutcome.Notice(
                translate(language, "transaction.pay.unknown-title"),
                translate(language, "transaction.pay.unknown-body")
            )
        }

        return when (result) {
            is TransactionResult.Success, is TransactionResult.TransferSuccess -> {
                TransactionEvents.publish(
                    PaymentReceivedEvent(receiver, senderName, currency, amount),
                    "the payment notification of $senderName to $receiver"
                )
                PayOutcome.Notice(
                    translate(language, "transaction.pay.success-title"),
                    translate(
                        language,
                        "transaction.pay.success-body",
                        "amount" to currency.format(amount),
                        "receiver" to receiverName
                    )
                )
            }

            TransactionResult.ReceiverInsufficientFunds -> PayOutcome.Notice(
                translate(language, "transaction.pay.insufficient-title"),
                translate(
                    language,
                    "transaction.pay.receiver-insufficient",
                    "receiver" to receiverName,
                    "currency" to currency.displayName
                )
            )

            TransactionResult.SenderInsufficientFunds -> PayOutcome.Notice(
                translate(language, "transaction.pay.insufficient-title"),
                translate(language, "transaction.pay.sender-insufficient", "currency" to currency.displayName)
            )

            is TransactionResult.DatabaseError -> {
                log.atSevere()
                    .withCause(result.cause.buildFakeThrowable())
                    .log("Database error during a payment of $senderName ($sender)")
                paymentFailed(language)
            }

            is TransactionResult.CurrencyDisabled -> PayOutcome.Chat(TransactionMessages.disabled(language, currency))
            is TransactionResult.TransfersLocked -> PayOutcome.Chat(TransactionMessages.transfersLocked(language, currency))
        }
    }

    // ---------------------------------------------------------------------------------------
    // /surfcore transaction add|remove|deposit
    // ---------------------------------------------------------------------------------------

    /**
     * Adds ([add]) or removes [amount] of [currency] to or from [target]. [initiator] is the admin's
     * UUID (`null` for the console, booked as [CONSOLE_INITIATOR]) and becomes the transaction's
     * initiator; [mayUseCurrency] is the per-currency permission.
     *
     * The platforms run this without the interactive timeout: when the microservice does not
     * answer within the RabbitMQ request timeout, the admin is told that the outcome is unknown and
     * gets the transaction identifier instead of a failure that invites booking twice.
     */
    suspend fun adminChange(
        initiator: UUID?,
        initiatorName: String,
        target: UUID,
        currency: Currency,
        amount: Double,
        add: Boolean,
        mayUseCurrency: Boolean,
        language: String
    ): CommandOutcome {
        if (!mayUseCurrency) {
            return fail(language, "transaction.admin.no-currency-permission", "currency" to currency.name)
        }
        invalidAmount(language, currency, amount.toBigDecimal())?.let { return it }

        val identifier = UUID.randomUUID()
        val account = SurfTransactionApi.defaultAccount(target)
        val booker = initiator ?: CONSOLE_INITIATOR
        // Kept as before: the admin's UUID, or the console's name.
        val adminData = initiator?.toString() ?: initiatorName
        val result = try {
            if (add) {
                SurfTransactionApi.deposit(
                    account = account,
                    initiator = booker,
                    amount = amount.toBigDecimal(),
                    currency = currency,
                    additionalData = arrayOf(TransactionData.of("admin.transaction.add", adminData)),
                    ignoreDisabled = true,
                    identifier = identifier
                )
            } else {
                SurfTransactionApi.withdraw(
                    account = account,
                    initiator = booker,
                    amount = amount.toBigDecimal(),
                    currency = currency,
                    ignoreMinimum = true,
                    additionalData = arrayOf(TransactionData.of("admin.transaction.remove", adminData)),
                    ignoreDisabled = true,
                    identifier = identifier
                )
            }
        } catch (cause: TransactionOutcomeUnknownException) {
            log.atWarning().withCause(cause).log(
                "Outcome of %s %s %s for %s by %s is unknown (transaction %s); do not repeat it blindly",
                if (add) "adding" else "removing", amount, currency.name, target, initiatorName, identifier
            )
            return fail(language, "transaction.admin.outcome-unknown", "id" to identifier.toString())
        }

        if (!result.success) {
            log.atSevere()
                .withCause((result as? TransactionResult.DatabaseError)?.cause?.buildFakeThrowable())
                .log("Could not %s %s %s for %s: %s", if (add) "add" else "remove", amount, currency.name, target, result)
            return fail(language, "transaction.admin.failure")
        }

        TransactionEvents.publish(
            AdminTransactionEvent(target, currency, amount, initiatorName, add),
            "the admin transaction notification for $target"
        )

        return answer(
            language,
            if (add) "transaction.admin.added" else "transaction.admin.removed",
            "admin-tag" to TransactionMessages.adminTag(language),
            "amount" to currency.format(amount),
            "player" to usernameOrUuid(target)
        )
    }

    /**
     * Credits an external purchase (e.g. a Tebex package) exactly once per [rawReference]; the
     * player is addressed by [rawUuid] and does not need to be online.
     */
    suspend fun deposit(
        senderName: String,
        rawUuid: String,
        currency: Currency,
        amount: Double,
        rawReference: String,
        mayUseCurrency: Boolean,
        language: String
    ): CommandOutcome {
        val playerUuid = PlayerUuidInput.parse(rawUuid)
            ?: return fail(language, "transaction.deposit.invalid-uuid", "input" to rawUuid)
        val reference = ExternalDeposits.normalizeReference(rawReference)
            ?: return fail(
                language,
                "transaction.deposit.invalid-reference",
                "input" to rawReference,
                "max" to ExternalDeposits.MAX_REFERENCE_LENGTH
            )
        if (!mayUseCurrency) {
            return fail(language, "transaction.admin.no-currency-permission", "currency" to currency.name)
        }

        val depositAmount = amount.toBigDecimal()
        val description =
            "external deposit '$reference' of $depositAmount ${currency.name} to $playerUuid by $senderName"
        invalidAmount(language, currency, depositAmount)?.let {
            // Tebex does not retry: the package was paid, so someone has to credit it by hand.
            log.atSevere().log("Rejected %s: the amount does not fit the currency", description)
            return it
        }

        // Tebex does not re-run a failed command: every failure has to name what to run again.
        val retryCommand =
            "surfcore transaction deposit $playerUuid ${currency.name} ${depositAmount.toPlainString()} $reference"
        val result = try {
            ClientTransactionService.depositExternal(playerUuid, currency, depositAmount, reference)
        } catch (cause: CancellationException) {
            log.atSevere().log("Interrupted %s; retry it with: %s", description, retryCommand)
            throw cause
        } catch (cause: Throwable) {
            log.atSevere().withCause(cause).log("Failed %s; retry it with: %s", description, retryCommand)
            throw cause
        }
        val adminTag = "admin-tag" to TransactionMessages.adminTag(language)

        return when (result) {
            is ExternalDepositResult.Credited -> {
                log.atInfo().log("Credited %s", description)
                val playerName = resolvePlayerName(playerUuid)
                if (playerName == null) {
                    // Booked anyway (the purchase is paid), but probably a wrong UUID in the shop.
                    log.atWarning().log("No player is known for %s; check the shop's player UUID", description)
                }
                answer(
                    language,
                    if (playerName == null) "transaction.deposit.credited-unknown-player" else "transaction.deposit.credited",
                    adminTag,
                    "amount" to currency.format(depositAmount),
                    "player" to (playerName ?: playerUuid.toString()),
                    "reference" to reference
                )
            }

            is ExternalDepositResult.AlreadyCredited -> {
                log.atInfo().log("Skipped already credited %s", description)
                answer(language, "transaction.deposit.already-credited", adminTag, "reference" to reference)
            }

            is ExternalDepositResult.ReferenceConflict -> {
                log.atWarning().log("Rejected %s: reference used for another deposit", description)
                fail(language, "transaction.deposit.reference-conflict", adminTag, "reference" to reference)
            }

            is ExternalDepositResult.InvalidRequest -> {
                log.atSevere().withCause(result.cause.buildFakeThrowable()).log("Rejected invalid %s", description)
                fail(language, "transaction.admin.failure")
            }

            is ExternalDepositResult.DatabaseError -> {
                log.atSevere()
                    .withCause(result.cause.buildFakeThrowable())
                    .log("Failed %s; retry it with: %s", description, retryCommand)
                fail(language, "transaction.admin.failure")
            }
        }
    }

    suspend fun reload(language: String): CommandOutcome {
        val millis = measureTimeMillis { ConfigStore.reloadFeature(TransactionClient.FEATURE) }
        return reply(CommandMessages.configReloaded(TransactionClient.FEATURE, millis, language))
    }

    // ---------------------------------------------------------------------------------------
    // /surfcore transaction currency …
    // ---------------------------------------------------------------------------------------

    suspend fun createCurrency(
        name: String,
        scale: CurrencyScale,
        symbol: String,
        minimumAmount: Double,
        displayName: Component,
        symbolDisplay: Component,
        language: String
    ): CommandOutcome {
        SurfTransactionApi.findCurrency(name)?.let { existing ->
            return fail(language, "transaction.currency.already-exists", "currency" to existing.asComponent())
        }

        val currency = CurrencyImpl(
            name = name,
            scale = scale,
            displayName = displayName,
            symbol = symbol,
            symbolDisplay = symbolDisplay,
            minimumAmount = minimumAmount.toBigDecimal()
        )
        val shown = "currency" to currency.asComponent()

        return when (ClientCurrencyService.createCurrency(currency)) {
            CurrencyCreateResult.SUCCESS -> answer(language, "transaction.currency.created", shown)
            CurrencyCreateResult.ALREADY_EXISTS -> fail(language, "transaction.currency.already-exists", shown)
            CurrencyCreateResult.INVALID_NAME -> fail(language, "transaction.currency.invalid-name", "name" to name)
            CurrencyCreateResult.INVALID_SYMBOL -> fail(language, "transaction.currency.invalid-symbol", "symbol" to symbol)
        }
    }

    fun listCurrencies(language: String): CommandOutcome {
        val pagination = translatedPagination<Currency>(language) {
            title { append(translate(language, "transaction.currency.list-title")) }
            rowRenderer { currency, _ ->
                listOf(
                    translate(
                        language,
                        "transaction.currency.list-entry",
                        "currency" to currency.asComponent(),
                        "default" to TransactionMessages.yesOrNo(language, currency.defaultCurrency),
                        "enabled" to TransactionMessages.yesOrNo(language, currency.enabled),
                        "transferable" to TransactionMessages.yesOrNo(language, currency.transferable)
                    )
                )
            }
        }

        return reply(pagination.renderComponent(SurfTransactionApi.currencies))
    }

    suspend fun makeDefault(currency: Currency, language: String): CommandOutcome {
        val shown = "currency" to currency.asComponent()
        if (currency.defaultCurrency) return fail(language, "transaction.currency.already-default", shown)

        return when (ClientCurrencyService.makeDefaultCurrency(currency as CurrencyImpl)) {
            CurrencyDefaultResult.SUCCESS -> answer(language, "transaction.currency.default-changed", shown)
            CurrencyDefaultResult.NOT_FOUND -> fail(language, "transaction.currency.not-found", shown)
            CurrencyDefaultResult.DISABLED -> fail(language, "transaction.currency.default-disabled", shown)
        }
    }

    suspend fun setEnabled(currency: Currency, enabled: Boolean, language: String): CommandOutcome {
        val shown = "currency" to currency.asComponent()

        return when (ClientCurrencyService.setCurrencyEnabled(currency as CurrencyImpl, enabled)) {
            CurrencyEnabledResult.SUCCESS -> answer(
                language,
                if (enabled) "transaction.currency.enabled" else "transaction.currency.disabled-now",
                shown
            )

            CurrencyEnabledResult.NOT_FOUND -> fail(language, "transaction.currency.not-found", shown)
            CurrencyEnabledResult.IS_DEFAULT -> fail(language, "transaction.currency.default-cannot-disable", shown)
        }
    }

    suspend fun setTransferable(currency: Currency, transferable: Boolean, language: String): CommandOutcome {
        val shown = "currency" to currency.asComponent()

        return when (ClientCurrencyService.setCurrencyTransferable(currency as CurrencyImpl, transferable)) {
            CurrencyTransferableResult.SUCCESS -> answer(
                language,
                if (transferable) "transaction.currency.transfers-unlocked" else "transaction.currency.transfers-locked-now",
                shown
            )

            CurrencyTransferableResult.NOT_FOUND -> fail(language, "transaction.currency.not-found", shown)
        }
    }

    /** The currencies a sender may name: disabled ones only for those who [seesDisabled]. */
    fun currencyNames(seesDisabled: Boolean): List<String> =
        SurfTransactionApi.currencies.filter { seesDisabled || it.enabled }.map { it.name }

    /**
     * Resolves the currency [input] for a sender: the currency, or the failure message (unknown, or
     * disabled for senders who do not [seesDisabled]).
     */
    fun resolveCurrency(input: String, seesDisabled: Boolean, language: String): Pair<Currency?, Component?> {
        val currency = SurfTransactionApi.findCurrency(input)
            ?: return null to translate(language, "transaction.currency.unknown", "currency" to input)
        if (!currency.enabled && !seesDisabled) return null to TransactionMessages.disabled(language, currency)

        return currency to null
    }
}
