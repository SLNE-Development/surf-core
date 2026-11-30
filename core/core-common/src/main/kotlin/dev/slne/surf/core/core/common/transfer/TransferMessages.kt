package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.api.server.connection.SurfServerConnectResult
import net.kyori.adventure.text.Component

/** Texts for failed transfers, shared by every command that moves players. */
object TransferMessages {
    /** Shown when a network action needs a proxy but this server runs standalone. */
    val NO_PROXY: Component = buildText {
        error("Dieser Server läuft ohne Proxy (Standalone-Modus), daher ist das hier nicht möglich.")
    }

    /** Why [result] failed, `null` if it succeeded. */
    fun failure(result: SurfServerConnectResult): Component? = when {
        result.isSuccessful() -> null
        result.status == SurfServerConnectResult.Status.NO_PROXY -> NO_PROXY
        else -> result.velocityMessage ?: Component.text(result.status.toString())
    }

    /** Why [result] failed, `null` if it succeeded. */
    fun failure(result: SurfProxyServerConnectionResult): Component? = when {
        result.isSuccessful() -> null
        result.status == SurfProxyServerConnectionResult.Status.NO_PROXY -> NO_PROXY
        else -> Component.text(result.status.toString())
    }
}
