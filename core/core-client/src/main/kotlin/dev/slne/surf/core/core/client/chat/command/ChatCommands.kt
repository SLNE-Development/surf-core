package dev.slne.surf.core.core.client.chat.command

import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.service.PlayerLookupService
import dev.slne.surf.api.core.util.mapAsync
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.chat.entry.HistoryEntry
import dev.slne.surf.core.api.chat.entry.HistoryFilter
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.chat.config.CHAT_CONFIG_FEATURE
import dev.slne.surf.core.core.client.chat.lookup.LOOKUP_RESULTS_PER_PAGE
import dev.slne.surf.core.core.client.chat.lookup.LookupQuerySuggestions
import dev.slne.surf.core.core.client.chat.lookup.ParsedLookupFilters
import dev.slne.surf.core.core.client.chat.lookup.RenderData
import dev.slne.surf.core.core.client.chat.lookup.lookupPagination
import dev.slne.surf.core.core.client.chat.lookup.parseFilters
import dev.slne.surf.core.core.client.chat.lookup.resolveSenderNames
import dev.slne.surf.core.core.client.chat.message.format.appendStatusIcon
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.redis.event.TeamChatRedisEvent
import dev.slne.surf.core.core.client.chat.service.FunctionalityService
import dev.slne.surf.core.core.client.chat.service.HistoryService
import dev.slne.surf.core.core.client.chat.service.IgnoreRules
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import dev.slne.surf.core.core.client.chat.service.SlowChatService
import dev.slne.surf.core.core.client.chat.service.SpyService
import dev.slne.surf.core.core.client.chat.util.formatTime
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.i18n.unknownPageMessage
import dev.slne.surf.core.core.client.player.rpc.playerRpcService
import dev.slne.surf.core.core.client.util.hasJoinedNetwork
import dev.slne.surf.core.core.client.util.hasNetworkPermission
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import java.time.OffsetDateTime
import java.util.*
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.TimeoutCancellationException
import net.kyori.adventure.text.Component

/**
 * The chat commands every platform runs: the platforms only parse the arguments and hand the
 * outcome back to the sender. Every message is rendered in [language], the sender's.
 */
object ChatCommands {
    const val CANNOT_MESSAGE_YOURSELF_KEY = "chat.msg.self"
    const val NO_REPLY_TARGET_KEY = "chat.msg.no-reply-target"
    const val NOT_ONLINE_KEY = "chat.msg.not-online"
    const val NOT_IGNORED_KEY = "chat.ignore.not-ignored"

    private fun text(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        SurfTranslations.translate(language, key, *placeholders)

    private fun fail(language: String, key: String, vararg placeholders: Pair<String, Any?>): CommandOutcome =
        failure(text(language, key, *placeholders))

    private fun answer(language: String, key: String, vararg placeholders: Pair<String, Any?>): CommandOutcome =
        reply(text(language, key, *placeholders))

    /** `aktiviert` / `deaktiviert` in [language], inserted into other texts as `{state}`. */
    private fun stateText(enabled: Boolean, language: String): String =
        SurfTranslations.translator.raw(if (enabled) "chat.state.enabled" else "chat.state.disabled", language)

    // region ignore

    /** A [target] who never joined the network ([hasJoined]) is reported like an unknown name. */
    suspend fun ignoreAdd(
        player: UUID,
        target: UUID,
        targetName: String,
        language: String,
        hasJoined: suspend (UUID) -> Boolean = ::hasJoinedNetwork,
    ): CommandOutcome {
        if (!hasJoined(target)) return fail(language, "common.command.player-not-found")

        IgnoreRules.ignoreRefusal(player, target, IgnoreService.isIgnored(player, target)) {
            hasNetworkPermission(target, CorePermissions.Chat.IGNORE_EXEMPT)
        }?.let { return fail(language, it, "player" to targetName) }

        if (!IgnoreService.ignore(player, target)) {
            return fail(language, "chat.ignore.failed", "player" to targetName)
        }

        return answer(language, "chat.ignore.added", "player" to targetName)
    }

    suspend fun ignoreRemove(player: UUID, target: UUID, targetName: String, language: String): CommandOutcome {
        if (!IgnoreService.unignore(player, target)) return fail(language, NOT_IGNORED_KEY, "player" to targetName)

        return answer(language, "chat.ignore.removed", "player" to targetName)
    }

    /** The names of the players [player] ignores, for suggestions. */
    suspend fun ignoredNames(player: UUID): List<String> =
        IgnoreService.getCachedIgnoreList(player).mapAsync { nameOf(it.target) }

    /** The uuid of the player [player] ignores whose name is [input], ignoring case. */
    suspend fun findIgnored(player: UUID, input: String): UUID? =
        IgnoreService.getCachedIgnoreList(player)
            .mapAsync { it.target to nameOf(it.target) }
            .firstOrNull { (_, name) -> name.equals(input, ignoreCase = true) }
            ?.first

    suspend fun ignoreList(player: UUID, page: Int, language: String): CommandOutcome {
        val entries = IgnoreService.getCachedIgnoreList(player).mapAsync {
            IgnoreListEntry(nameOf(it.target), it.createdAt)
        }

        if (entries.isEmpty()) return answer(language, "chat.ignore.list-empty")
        unknownPageMessage(language, page, entries.size)?.let { return failure(it) }

        return reply(ignoreListPagination(language).renderComponent(entries, page))
    }

    private data class IgnoreListEntry(val targetName: String, val createdAt: OffsetDateTime)

    private fun ignoreListPagination(language: String) = translatedPagination<IgnoreListEntry>(language) {
        title { append(text(language, "chat.ignore.list-title")) }

        rowRenderer { entry, _ ->
            listOf(buildText {
                append(CommonComponents.EM_DASH)
                appendSpace()
                variableKey(entry.targetName)
                appendSpace()
                spacer("(${entry.createdAt.formatTime()})")
            })
        }
    }

    private suspend fun nameOf(uuid: UUID): String = SurfPlayer(uuid).lastKnownNameOrUuid()

    // endregion

    // region team chat

    /**
     * Sends [message] of [sender] (called [senderName], on this server) to every team member in
     * the network and logs it; every server renders it for its team members, see
     * [TeamChatRedisEvent].
     */
    suspend fun teamchat(sender: UUID, senderName: String, message: String) {
        val messageData = MessageData(
            Component.text(message),
            UUID.randomUUID(),
            sender,
            null,
            OffsetDateTime.now(),
            SurfCoreApi.getCurrentServerName(),
            null,
            MessageType.TEAM
        )

        SurfCoreClient.redisApi.publishEvent(
            TeamChatRedisEvent(messageData, senderName, luckPermsPrefix(sender))
        ).await()

        HistoryService.logMessage(messageData)
    }

    // endregion

    // region spy

    /**
     * [spy] starts reading the private messages of [target], who may be on any server of the
     * network; team members ([CorePermissions.Chat.BYPASS_SPY]) cannot be spied on.
     */
    suspend fun spyAdd(spy: UUID, target: UUID, targetName: String, language: String): CommandOutcome {
        if (spy == target) return fail(language, "chat.spy.self")
        if (hasNetworkPermission(target, CorePermissions.Chat.BYPASS_SPY)) {
            return fail(language, "chat.spy.team-member")
        }
        if (SpyService.isSpying(spy, target)) {
            return fail(language, "chat.spy.already", "player" to targetName)
        }

        SpyService.addPrivateMessageSpy(spy, target)

        return answer(language, "chat.spy.added", "player" to targetName)
    }

    fun spyRemove(spy: UUID, target: UUID, targetName: String, language: String): CommandOutcome {
        if (!SpyService.isSpying(spy, target)) {
            return fail(language, "chat.spy.not-spying", "player" to targetName)
        }

        SpyService.removePrivateMessageSpy(spy, target)

        return answer(language, "chat.spy.removed", "player" to targetName)
    }

    fun spyClear(spy: UUID, language: String): CommandOutcome {
        if (!SpyService.isSpyingAnyone(spy)) return fail(language, "chat.spy.none")

        SpyService.clearPrivateMessageSpies(spy)

        return answer(language, "chat.spy.cleared")
    }

    // endregion

    // region slowchat

    fun slowChatInfo(language: String): Component =
        text(language, "chat.slowchat.info", "state" to stateText(SlowChatService.isSlowChat(), language))

    /**
     * Switches the slow chat to [enabled] (or toggles it when `null`) and tells the team on this
     * server ([CorePermissions.Chat.SLOW_CHAT_NOTIFY]) that [senderName] did it.
     */
    fun slowChatToggle(enabled: Boolean?, senderName: String, language: String): CommandOutcome {
        val target = enabled ?: !SlowChatService.isSlowChat()

        if (target == SlowChatService.isSlowChat()) {
            return fail(language, "chat.slowchat.already", "state" to stateText(target, language))
        }

        SlowChatService.setSlowChat(target)

        ChatPlatform.broadcast(CorePermissions.Chat.SLOW_CHAT_NOTIFY) { receiverLanguage ->
            text(
                receiverLanguage, "chat.slowchat.notify",
                "player" to senderName, "state" to stateText(target, receiverLanguage),
            )
        }

        return answer(language, "chat.slowchat.toggled", "state" to stateText(target, language))
    }

    // endregion

    // region admin

    /** Applies the chat config from the config store again (both sections). */
    suspend fun reload(language: String): Component {
        val millis = measureTimeMillis {
            ConfigStore.reloadFeature(CHAT_CONFIG_FEATURE)
        }

        return CommandMessages.configReloaded("chat", millis, language)
    }

    fun chatStatus(language: String): Component =
        text(
            language, "chat.admin.status",
            "state" to stateText(FunctionalityService.getFunctionalities().localChatEnabled, language),
        )

    /**
     * Switches the chat on this server to [enabled] and tells the team on this server
     * ([CorePermissions.Chat.TEAM_NOTIFY_FUNCTIONALITY]) that [senderName] did it.
     */
    suspend fun chatToggle(enabled: Boolean, senderName: String, language: String): CommandOutcome {
        if (FunctionalityService.getFunctionalities().localChatEnabled == enabled) {
            return fail(language, "chat.admin.toggle-already", "state" to stateText(enabled, language))
        }

        FunctionalityService.updateLocalFunctionalities { it.copy(localChatEnabled = enabled) }

        val server = SurfCoreApi.getCurrentServerName()
        ChatPlatform.broadcast(CorePermissions.Chat.TEAM_NOTIFY_FUNCTIONALITY) { receiverLanguage ->
            text(
                receiverLanguage, "chat.admin.toggle-notify",
                "player" to senderName, "server" to server, "state" to stateText(enabled, receiverLanguage),
            )
        }

        return answer(language, "chat.admin.toggled", "state" to stateText(enabled, language))
    }

    suspend fun chatServers(page: Int, language: String): Component {
        val entries = FunctionalityService.getFunctionalitiesForAllServers()
            .map { (server, functionalities) -> server to functionalities.localChatEnabled }

        unknownPageMessage(language, page, entries.size)?.let { return it }

        return serverPagination(language).renderComponent(entries, page)
    }

    private fun serverPagination(language: String) = translatedPagination<Pair<String, Boolean>>(language) {
        title { append(text(language, "chat.admin.servers-title")) }
        rowRenderer { (server, enabled), _ ->
            listOf(buildText {
                append(CommonComponents.EM_DASH)
                appendSpace()
                variableKey(server)
                spacer(":")
                appendSpace()
                appendStatusIcon(enabled)
            })
        }
    }

    fun lookupSearching(language: String): Component = text(language, "chat.lookup.searching")

    /**
     * Looks the chat history up with the filters in [query] (`--sender Name --range 1d ...`).
     */
    suspend fun lookup(query: Map<String, String>?, language: String): CommandOutcome =
        lookup(query, language, { resolveLookupPlayer(it) }, HistoryService::findHistoryEntry)

    /**
     * The UUID of the player named [name], as the chat history stores it: the UUID the network
     * knows them by ([network], surf-core) first, Mojang's ([mojang]) only for names the network
     * has never seen. Asking Mojang first gave a different player's UUID for accounts whose
     * network UUID is not their Mojang UUID (e.g. offline-mode accounts), so the lookup found
     * nothing.
     */
    internal suspend fun resolveLookupPlayer(
        name: String,
        network: suspend (String) -> UUID? = {
            PlayerSessionService.findByName(it)?.uuid ?: playerRpcService.findByName(it)?.uuid
        },
        mojang: suspend (String) -> UUID? = { PlayerLookupService.getUuid(it) },
    ): UUID? = network(name) ?: mojang(name)

    /**
     * [lookup] with the player resolution and the history query passed in: an unknown player in a
     * player filter fails with `common.command.player-not-found` before [findHistory] runs.
     */
    internal suspend fun lookup(
        query: Map<String, String>?,
        language: String,
        resolvePlayer: suspend (String) -> UUID?,
        findHistory: suspend (HistoryFilter) -> List<HistoryEntry>,
    ): CommandOutcome {
        val filter = when (val parsed = query?.parseFilters(resolvePlayer)) {
            null -> HistoryFilter.empty()
            is ParsedLookupFilters.UnknownPlayer -> return fail(language, "common.command.player-not-found")
            is ParsedLookupFilters.Invalid -> return fail(
                language, "chat.lookup.invalid-filter", "filter" to parsed.key, "value" to parsed.value,
            )
            is ParsedLookupFilters.Valid -> parsed.filter
        }
        val page = query?.get("--page")?.toIntOrNull() ?: 1

        val history = try {
            findHistory(filter)
        } catch (_: TimeoutCancellationException) {
            return fail(language, "chat.lookup.timeout")
        }

        if (history.isEmpty()) return answer(language, "chat.lookup.empty")
        unknownPageMessage(language, page, history.size, LOOKUP_RESULTS_PER_PAGE)?.let { return failure(it) }

        val senderNames = resolveSenderNames(history)
        val renderData = history.map { RenderData(senderNames, it) }

        return reply(lookupPagination(language).renderComponent(renderData, page))
    }

    private val queryPairRegex = Regex("""\s+(?=--)""")

    /**
     * Splits a lookup query typed as one string (`--sender Name --message "Hallo Welt"`) into its
     * filters, for platforms without a map argument.
     */
    fun parseLookupQuery(query: String): Map<String, String> = query.trim()
        .split(queryPairRegex)
        .filter { it.startsWith("--") }
        .associate { pair -> pair.substringBefore(' ') to pair.substringAfter(' ', "").trim() }

    /** The filters `/surfcore chat lookup` understands. */
    val lookupFilterKeys = LookupQuerySuggestions.filterKeys

    /**
     * The tab completions of the lookup query typed so far ([input]): filter names, and after a
     * filter name its values; player names come from [playerNames] (the platform's visible
     * players), server names from surf-core.
     */
    fun lookupSuggestions(input: String, playerNames: (prefix: String) -> Collection<String>): List<String> =
        LookupQuerySuggestions.suggest(input, playerNames) {
            SurfCoreApi.getServers().map { it.name }.sorted()
        }

    /** A filter of the lookup: its name, the key of its description and an example. */
    private data class FilterHelp(val key: String, val descriptionKey: String, val example: String)

    private val filterHelp = listOf(
        FilterHelp("type", "chat.filters.type", "--type team"),
        FilterHelp("range", "chat.filters.range", "--range 1d"),
        FilterHelp("message", "chat.filters.message", "--message \"Hallo Welt\""),
        FilterHelp("sender", "chat.filters.sender", "--sender TheBjoRedCraft"),
        FilterHelp("receiver", "chat.filters.receiver", "--receiver Keviro"),
        FilterHelp("server", "chat.filters.server", "--server survival01"),
        FilterHelp("deleted", "chat.filters.deleted", "--deleted true"),
        FilterHelp("deletedBy", "chat.filters.deleted-by", "--deletedBy Jo_field"),
        FilterHelp("messageUuid", "chat.filters.message-uuid", "--messageUuid 1c779cb1-3860-4e23-9cac-7f160b2acc61"),
        FilterHelp("limit", "chat.filters.limit", "--limit 10"),
        FilterHelp("page", "chat.filters.page", "--page 2"),
    )

    private fun filterPagination(language: String) = translatedPagination<FilterHelp>(language) {
        title { append(text(language, "chat.filters.title")) }
        rowRenderer { help, _ ->
            listOf(buildText {
                append(CommonComponents.EM_DASH)
                appendSpace()
                variableKey("--${help.key}")
                spacer(":")
                appendSpace()
                variableValue(SurfTranslations.translator.raw(help.descriptionKey, language))
                appendNewline()
                repeat(5) { appendSpace() }
                append(text(language, "chat.filters.example", "example" to help.example))
            })
        }
    }

    fun lookupFilters(page: Int, language: String): Component =
        unknownPageMessage(language, page, filterHelp.size)
            ?: filterPagination(language).renderComponent(filterHelp, page)

    // endregion
}
