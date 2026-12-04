package dev.slne.surf.core.microservice.connection.repository

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.asLoadingCache
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.connection.impl.DiscordConnection
import dev.slne.surf.core.api.connection.impl.TwitchConnection
import dev.slne.surf.core.core.common.connection.rpc.UnlinkResult
import dev.slne.surf.core.microservice.connection.config.SocialConfig
import dev.slne.surf.core.microservice.connection.table.AccountsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Op
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inSubQuery
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteReturning
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.future.await
import kotlinx.serialization.json.*

object AccountsRepository {
    private const val PROVIDER_MINECRAFT = "minecraft"
    private const val PROVIDER_DISCORD = "discord"
    private const val PROVIDER_TWITCH = "twitch"
    private val REQUEST_TIMEOUT = Duration.ofSeconds(5)

    private val log = logger()

    private val httpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(REQUEST_TIMEOUT)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Whether the website's [AccountsTable] exists, checked at startup by
     * [dev.slne.surf.core.microservice.connection.ConnectionMicroserviceModule]. Without it every
     * player counts as not linked.
     */
    @Volatile
    var tableAvailable = true

    private val discordNames = AccountNames { fetchDiscordName(it) }
    private val twitchNames = AccountNames { fetchTwitchName(it) }

    suspend fun findDiscordConnection(minecraftUuid: UUID): DiscordConnection? {
        val discordId = findLinkedProviderAccountId(PROVIDER_DISCORD, minecraftUuid) ?: return null
        return DiscordConnection(discordId = discordId, discordName = discordNames.nameOrId(discordId))
    }

    suspend fun findDiscordAccountId(minecraftUuid: UUID): Long? =
        findLinkedProviderAccountId(PROVIDER_DISCORD, minecraftUuid)

    suspend fun findTwitchConnection(minecraftUuid: UUID): TwitchConnection? {
        val twitchId = findLinkedProviderAccountId(PROVIDER_TWITCH, minecraftUuid) ?: return null
        return TwitchConnection(twitchId = twitchId, twitchName = twitchNames.nameOrId(twitchId))
    }

    /**
     * Removes the Minecraft account link of [minecraftUuid] and reports the Discord account that was
     * linked to the same user, so the caller can update it.
     */
    suspend fun unlinkMinecraftAccount(
        minecraftUuid: UUID
    ): UnlinkResult {
        if (!tableAvailable) return UnlinkResult.NotLinked
        return unlinkLinkedMinecraftAccount(minecraftUuid)
    }

    private suspend fun unlinkLinkedMinecraftAccount(
        minecraftUuid: UUID
    ): UnlinkResult = suspendTransaction {
        val deletedMinecraftAccount = AccountsTable
            .deleteReturning(listOf(AccountsTable.userId)) {
                minecraftAccountCondition(minecraftUuid)
            }
            .firstOrNull()
            ?: return@suspendTransaction UnlinkResult.NotLinked

        val linkedUserId = deletedMinecraftAccount[AccountsTable.userId]

        val discordId = AccountsTable
            .select(AccountsTable.providerAccountId)
            .where(
                (AccountsTable.provider eq PROVIDER_DISCORD) and
                        (AccountsTable.userId eq linkedUserId)
            )
            .limit(1)
            .firstOrNull()
            ?.getOrNull(AccountsTable.providerAccountId)
            ?.toLongOrNull()

        UnlinkResult.Unlinked(discordId)
    }

    /**
     * Resolves the account id that [provider] has linked to [minecraftUuid], in a single round trip.
     */
    private suspend fun findLinkedProviderAccountId(
        provider: String,
        minecraftUuid: UUID
    ): Long? = if (!tableAvailable) null else suspendTransaction {
        val accountId = AccountsTable
            .select(AccountsTable.providerAccountId)
            .where(linkedAccountCondition(provider, minecraftUuid))
            .limit(1)
            .firstOrNull()
            ?.getOrNull(AccountsTable.providerAccountId)
            ?: return@suspendTransaction null

        // A link whose account id is no number is not one the website writes; say so instead of
        // silently reporting the player as unlinked.
        accountId.toLongOrNull() ?: run {
            log.atWarning().log(
                "Ignoring the %s link of %s: providerAccountId '%s' is no numeric %s account id",
                provider, minecraftUuid, accountId, provider
            )
            null
        }
    }

    private fun linkedAccountCondition(provider: String, minecraftUuid: UUID): Op<Boolean> =
        (AccountsTable.provider eq provider) and
                AccountsTable.userId.inSubQuery(
                    AccountsTable
                        .select(AccountsTable.userId)
                        .where(minecraftAccountCondition(minecraftUuid))
                )

    private fun minecraftAccountCondition(minecraftUuid: UUID): Op<Boolean> =
        (AccountsTable.provider eq PROVIDER_MINECRAFT) and
                (AccountsTable.providerAccountId inList minecraftAccountIds(minecraftUuid))

    private suspend fun fetchDiscordName(discordId: Long): String =
        fetchDisplayName("Discord", discordId, "https://discord.com/api/users/$discordId", {
            header("Authorization", "Bot ${SocialConfig.discordBotToken}")
        }) { body ->
            val user = body.jsonObject
            user.stringOrNull("global_name") ?: user.stringOrNull("username")
        }

    /**
     * The Twitch **login** (lower-case channel name): clients look streams and channels up by it
     * (`TwitchConnection.twitchName`), which a localized display name would break.
     */
    private suspend fun fetchTwitchName(twitchId: Long): String =
        fetchDisplayName("Twitch", twitchId, "https://api.ivr.fi/v2/twitch/user?id=$twitchId") { body ->
            val user = (body as? JsonArray)?.firstOrNull()?.jsonObject
            user?.stringOrNull("login") ?: user?.stringOrNull("displayName")
        }

    private class NameNotFetched(message: String) : Exception(message, null, false, false)

    /**
     * Fetches the display name of account [id] on [platform] from [url]. Throws when the request
     * fails or the response carries no name, so the cache does not keep a failure.
     */
    private suspend fun fetchDisplayName(
        platform: String,
        id: Long,
        url: String,
        configureRequest: HttpRequest.Builder.() -> Unit = {},
        parseName: (JsonElement) -> String?
    ): String {
        return try {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .apply(configureRequest)
                .build()

            val response = httpClient
                .sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .await()

            if (response.statusCode() != 200) {
                throw NameNotFetched("status ${response.statusCode()}")
            }

            parseName(json.parseToJsonElement(response.body())) ?: throw NameNotFetched("no name in the response")
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (e: Exception) {
            log.atWarning().log("Failed to fetch %s name for id %s: %s", platform, id, e.message)
            throw e as? NameNotFetched ?: NameNotFetched(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
}

/**
 * The ways a Minecraft link can hold [uuid] as its `providerAccountId`: with or without dashes, in
 * lower or upper case. Matching all of them keeps a link found whichever way it was written, and the
 * lookup can still use the primary key index.
 */
internal fun minecraftAccountIds(uuid: UUID): List<String> {
    val dashed = uuid.toString().lowercase()
    val plain = dashed.replace("-", "")

    return listOf(dashed, plain, dashed.uppercase(), plain.uppercase())
}

/**
 * Names of the accounts of one platform by account id, cached for 30 minutes. [fetch] throws when
 * it cannot get a name; such a failure is not cached, so the next lookup tries again instead of
 * serving the id as a name for half an hour.
 */
internal class AccountNames(fetch: suspend (Long) -> String) {
    private val cache = Caffeine.newBuilder()
        .maximumSize(10_000)
        .expireAfterWrite(30, TimeUnit.MINUTES)
        .asLoadingCache<Long, String> { fetch(it) }

    /** The name of account [id], or the id itself when it cannot be fetched now. */
    suspend fun nameOrId(id: Long): String = try {
        cache.get(id)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        id.toString()
    }
}
