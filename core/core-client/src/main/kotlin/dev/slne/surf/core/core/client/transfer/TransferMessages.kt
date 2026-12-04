package dev.slne.surf.core.core.client.transfer

import dev.slne.surf.core.core.common.transfer.SurfProxyServerConnectionResult
import dev.slne.surf.core.core.common.transfer.SurfServerConnectResult
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.server.connection.SurfConnectResult

/** Texts for failed transfers, shared by every command that moves players. */
object TransferMessages {
    /** The reason (without prefix) why a network action is impossible on a standalone server. */
    const val NO_PROXY_KEY = "network.transfer.no-proxy"

    /** The complete error message for [NO_PROXY_KEY]. */
    const val NO_PROXY_MESSAGE_KEY = "network.transfer.no-proxy-message"

    /** Why [result] failed in [language], `null` if it succeeded. */
    fun failure(result: SurfConnectResult, language: String): Component? = when (result) {
        SurfConnectResult.Connected -> null
        SurfConnectResult.NoProxy -> SurfTranslations.translate(language, NO_PROXY_KEY)
        is SurfConnectResult.Denied -> result.reason ?: Component.text("CONNECTION_CANCELLED")
        is SurfConnectResult.Kicked -> result.reason ?: Component.text("SERVER_DISCONNECTED")
        is SurfConnectResult.Failed -> result.reason ?: Component.text("UNKNOWN_ERROR")
        else -> Component.text(result.toString())
    }

    /** Why [result] failed in [language], `null` if it succeeded. */
    fun failure(result: SurfServerConnectResult, language: String): Component? = when {
        result.isSuccessful() -> null
        result.status == SurfServerConnectResult.Status.NO_PROXY -> SurfTranslations.translate(language, NO_PROXY_KEY)
        else -> result.velocityMessage ?: Component.text(result.status.toString())
    }

    /** Why [result] failed in [language], `null` if it succeeded. */
    fun failure(result: SurfProxyServerConnectionResult, language: String): Component? = when {
        result.isSuccessful() -> null
        result.status == SurfProxyServerConnectionResult.Status.NO_PROXY -> SurfTranslations.translate(language, NO_PROXY_KEY)
        else -> Component.text(result.status.toString())
    }
}
