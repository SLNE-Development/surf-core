package dev.slne.surf.core.api.bitmap.head.texture

import dev.slne.surf.core.api.bitmap.head.headJson
import dev.slne.surf.core.api.bitmap.head.session.PlayerSession
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

@Serializable
data class BaseTexturesProperty(
    val timestamp: Long,
    val profileId: String,
    val profileName: String,
    val textures: TexturesProperty
)

fun decodeTextureString(textures: String): BaseTexturesProperty {
    val decoded = String(Base64.getDecoder().decode(textures))

    return headJson.decodeFromString(BaseTexturesProperty.serializer(), decoded)
}

/**
 * The textures property of the profile of [uuid] on Mojang's session server, or `null` if the
 * account does not exist or has no textures.
 *
 * The system property `minecraft.api.session.host`, which Minecraft's authlib defines, replaces the
 * Mojang host. Blocks on the network, so call it off server threads.
 *
 * @throws IOException if the session server cannot be reached, answers with an error (such as a
 * rate limit) or does not answer within the timeouts
 */
fun getTextureStringByUuid(uuid: UUID): String? {
    val uuid = uuid.toString().replace("-", "")
    val url = "${sessionHost()}/session/minecraft/profile/$uuid?unsigned=false"

    val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
    connection.connectTimeout = HTTP_TIMEOUT_MILLIS
    connection.readTimeout = HTTP_TIMEOUT_MILLIS
    connection.addRequestProperty("User-Agent", "Mozilla/5.0")

    try {
        when (val status = connection.responseCode) {
            // Unknown accounts are answered without a body.
            HttpURLConnection.HTTP_NO_CONTENT, HttpURLConnection.HTTP_NOT_FOUND -> return null
            !in 200..299 -> throw IOException("Mojang's session server answered $status for $uuid")
        }

        val response = connection.inputStream.bufferedReader().use { it.readText() }
        if (response.isBlank()) return null

        val session = try {
            headJson.decodeFromString(PlayerSession.serializer(), response)
        } catch (exception: SerializationException) {
            throw IOException("Mojang's session server sent an unreadable profile for $uuid", exception)
        }

        return session.properties.firstOrNull { it.name == "textures" }?.value
    } finally {
        connection.disconnect()
    }
}

internal fun sessionHost(): String {
    return System.getProperty("minecraft.api.session.host", "https://sessionserver.mojang.com")
}

/** Connect and read timeout of the requests to Mojang. */
internal const val HTTP_TIMEOUT_MILLIS = 5_000