package dev.slne.surf.core.core.client.transaction.currency

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.core.util.toObjectSet
import dev.slne.surf.core.api.transaction.currency.Currency
import dev.slne.surf.core.api.transaction.currency.CurrencyService
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.transaction.redis.events.currency.ChangedDefaultCurrencyEvent
import dev.slne.surf.core.core.client.transaction.redis.events.currency.CurrencyCreatedEvent
import dev.slne.surf.core.core.client.transaction.redis.events.currency.CurrencyEnabledChangedEvent
import dev.slne.surf.core.core.client.transaction.redis.events.currency.CurrencyTransferableChangedEvent
import dev.slne.surf.core.core.client.transaction.rpc.currencyRpcService
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.transaction.currency.CoreCurrencyService
import dev.slne.surf.core.core.common.transaction.currency.CurrencyCreateResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyDefaultResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyEnabledResult
import dev.slne.surf.core.core.common.transaction.currency.CurrencyImpl
import dev.slne.surf.core.core.common.transaction.currency.CurrencyTransferableResult
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException

/**
 * The [CurrencyService] of the clients, registered for the service loader; the state lives in
 * [ClientCurrencyService].
 */
@AutoService(CurrencyService::class)
class CurrencyServiceImpl : CoreCurrencyService by ClientCurrencyService

/**
 * The currencies as seen by a client: loaded from the microservice when the feature starts and
 * kept current through the currency events on the shared Redis connection.
 */
object ClientCurrencyService : CoreCurrencyService {
    private val log = logger()
    private val registry = AtomicReference<CurrencyRegistry>()

    override val defaultCurrency: CurrencyImpl get() = loadedRegistry().defaultCurrency
    override val currencies: Set<CurrencyImpl> get() = loadedRegistry().currencies

    override fun getCurrencyByName(name: String) = loadedRegistry().byName(name)

    /**
     * Loads every currency from the microservice (creating the default currency if none exists)
     * and declares the per-currency permission nodes.
     */
    suspend fun loadCurrencies() {
        try {
            val currencies = currencyRpcService.findAllAndCreateDefault()

            registry.set(CurrencyRegistry(currencies, currencies.single { it.defaultCurrency }))
            currencies.forEach { CorePermissions.Transaction.currency(it.name) }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Throwable) {
            log.atSevere().withCause(cause).log("Failed to load the currency cache")
        }
    }

    fun cacheCurrency(currency: CurrencyImpl) {
        loadedRegistry()
        registry.updateAndGet { current -> current.plus(currency) }
        CorePermissions.Transaction.currency(currency.name)
    }

    fun updateDefaultCurrency(newDefaultName: String) {
        loadedRegistry()
        registry.updateAndGet { current -> current.withDefault(newDefaultName) ?: current }
    }

    fun updateCurrencyEnabled(name: String, enabled: Boolean) {
        loadedRegistry()
        registry.updateAndGet { current -> current.withEnabled(name, enabled) ?: current }
    }

    fun updateCurrencyTransferable(name: String, transferable: Boolean) {
        loadedRegistry()
        registry.updateAndGet { current ->
            current.withTransferable(name, transferable) ?: current
        }
    }

    override suspend fun createCurrency(currency: CurrencyImpl): CurrencyCreateResult {
        require(!currency.defaultCurrency) { "Cannot create default currency. Use makeDefaultCurrency() instead." }
        validateCurrency(currency)?.let { return it }

        val result = currencyRpcService.create(currency)
        if (result == CurrencyCreateResult.SUCCESS) {
            SurfCoreClient.redisApi.publishEvent(CurrencyCreatedEvent(currency)).await()
        }

        return result
    }

    private fun validateCurrency(c: CurrencyImpl): CurrencyCreateResult? {
        fun invalidName() = c.name.isBlank() || c.name.length > Currency.CURRENCY_NAME_MAX_LENGTH
        fun invalidSymbol() =
            c.symbol.isBlank() || c.symbol.length > Currency.CURRENCY_SYMBOL_MAX_LENGTH

        if (invalidName()) return CurrencyCreateResult.INVALID_NAME
        if (invalidSymbol()) return CurrencyCreateResult.INVALID_SYMBOL

        val plainName = c.displayName.plain()
        val plainSymbol = c.symbolDisplay.plain()

        if (plainName.isBlank() || plainName.length > Currency.CURRENCY_NAME_MAX_LENGTH) return CurrencyCreateResult.INVALID_NAME
        if (plainSymbol.isBlank() || plainSymbol.length > Currency.CURRENCY_SYMBOL_MAX_LENGTH) return CurrencyCreateResult.INVALID_SYMBOL

        return null
    }

    override suspend fun makeDefaultCurrency(currency: CurrencyImpl): CurrencyDefaultResult {
        require(!currency.defaultCurrency) { "Currency '${currency.name}' is already the default currency." }
        if (!currency.enabled) return CurrencyDefaultResult.DISABLED

        val result = currencyRpcService.makeDefault(currency.name)
        if (result == CurrencyDefaultResult.SUCCESS) {
            SurfCoreClient.redisApi.publishEvent(ChangedDefaultCurrencyEvent(currency.name)).await()
        }

        return result
    }

    override suspend fun setCurrencyEnabled(
        currency: CurrencyImpl,
        enabled: Boolean
    ): CurrencyEnabledResult {
        if (!enabled && currency.defaultCurrency) return CurrencyEnabledResult.IS_DEFAULT

        val result = currencyRpcService.setEnabled(currency.name, enabled)
        if (result == CurrencyEnabledResult.SUCCESS) {
            SurfCoreClient.redisApi.publishEvent(CurrencyEnabledChangedEvent(currency.name, enabled)).await()
        }

        return result
    }

    override suspend fun setCurrencyTransferable(
        currency: CurrencyImpl,
        transferable: Boolean
    ): CurrencyTransferableResult {
        val result = currencyRpcService.setTransferable(currency.name, transferable)
        if (result == CurrencyTransferableResult.SUCCESS) {
            SurfCoreClient.redisApi
                .publishEvent(CurrencyTransferableChangedEvent(currency.name, transferable))
                .await()
        }

        return result
    }

    private fun loadedRegistry(): CurrencyRegistry = registry.get()
        ?: error("Currencies have not been cached yet")
}

internal class CurrencyRegistry(
    currencies: List<CurrencyImpl>,
    val defaultCurrency: CurrencyImpl
) {
    private val ordered: List<CurrencyImpl> = currencies.toList()
    val currencies: Set<CurrencyImpl> = ordered.toObjectSet()

    fun byName(name: String): CurrencyImpl? {
        val index = indexOfName(name)
        return if (index >= 0) ordered[index] else null
    }

    fun plus(currency: CurrencyImpl): CurrencyRegistry {
        if (currency in currencies) return this

        return CurrencyRegistry(ordered + currency, defaultCurrency)
    }

    fun withDefault(name: String): CurrencyRegistry? {
        val targetIndex = indexOfName(name)
        if (targetIndex < 0) return null
        if (ordered[targetIndex] === defaultCurrency) return this

        val updated = ObjectArrayList<CurrencyImpl>(ordered.size)
        for (index in ordered.indices) {
            val currency = ordered[index]
            updated += when {
                index == targetIndex -> currency.copy(defaultCurrency = true)
                currency.defaultCurrency -> currency.copy(defaultCurrency = false)
                else -> currency
            }
        }

        return CurrencyRegistry(updated, updated[targetIndex])
    }

    /**
     * Returns a registry in which the currency [name] has the given [enabled] state, this
     * registry if nothing changes, or `null` if no such currency exists.
     */
    fun withEnabled(name: String, enabled: Boolean): CurrencyRegistry? {
        val targetIndex = indexOfName(name)
        if (targetIndex < 0) return null

        val target = ordered[targetIndex]
        if (target.enabled == enabled) return this

        val updatedTarget = target.copy(enabled = enabled)
        val updated = ObjectArrayList(ordered)
        updated[targetIndex] = updatedTarget

        val newDefault = if (target === defaultCurrency) updatedTarget else defaultCurrency
        return CurrencyRegistry(updated, newDefault)
    }

    /**
     * Returns a registry in which the currency [name] has the given [transferable] state, this
     * registry if nothing changes, or `null` if no such currency exists.
     */
    fun withTransferable(name: String, transferable: Boolean): CurrencyRegistry? {
        val targetIndex = indexOfName(name)
        if (targetIndex < 0) return null

        val target = ordered[targetIndex]
        if (target.transferable == transferable) return this

        val updatedTarget = target.copy(transferable = transferable)
        val updated = ObjectArrayList(ordered)
        updated[targetIndex] = updatedTarget

        val newDefault = if (target === defaultCurrency) updatedTarget else defaultCurrency
        return CurrencyRegistry(updated, newDefault)
    }

    private fun indexOfName(name: String): Int {
        for (index in ordered.indices) {
            if (ordered[index].name.equals(name, ignoreCase = true)) return index
        }

        return -1
    }
}
