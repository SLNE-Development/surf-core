package dev.slne.surf.core.api.bitmap.head.texture

import dev.slne.surf.api.shared.api.util.InternalSurfApi
import java.net.URI

/**
 * The host that answers profile requests: the network's auth server if there is one, else Mojang.
 *
 * Minecraft's authlib loads its endpoint URLs from the address in the system property
 * `minecraft.api.discovery.host`. An auth server serves Mojang's paths under the same origin as that
 * document, so the one property is enough. Addresses of Mojang itself do not name an auth server.
 */
@InternalSurfApi
fun mojangSessionHost(): String {
    val authServer = System.getProperty("minecraft.api.discovery.host")
        ?.let(URI::create)
        ?.takeUnless { url -> url.host.orEmpty().endsWith(".minecraftservices.com") }

    return if (authServer == null) {
        "https://sessionserver.mojang.com"
    } else {
        "${authServer.scheme}://${authServer.authority}"
    }
}
