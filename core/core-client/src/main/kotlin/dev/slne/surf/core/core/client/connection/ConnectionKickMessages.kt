package dev.slne.surf.core.core.client.connection

import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.util.niceRed
import net.kyori.adventure.text.Component

/**
 * The disconnect screens shown when a player's connection fails (`i18n/connection`,
 * `connection.kick.*`), in the player's language. Each carries the error code that
 * `SurfErrorReporter.reportConnectionFailure` returned, so staff can find the report.
 */
object ConnectionKickMessages {
    /** Why the data of a player could not be loaded, shown below the error code. */
    enum class Reason(val key: String) {
        DATA_UNAVAILABLE("connection.kick.reason.data-unavailable"),
        LOGIN_TIMEOUT("connection.kick.reason.login-timeout"),
        INITIAL_SERVER("connection.kick.reason.initial-server"),
        TARGET_SERVER("connection.kick.reason.target-server"),
    }

    /** The screen for a player whose data could not be loaded. */
    fun dataLoadFailure(language: String, errorCode: String, reason: Reason = Reason.DATA_UNAVAILABLE): Component =
        screen(language, "connection.kick.data-title", "connection.kick.data-body", errorCode, reason)

    /** The screen for a player who could not be connected to a server. */
    fun connectFailure(language: String, errorCode: String, reason: Reason = Reason.TARGET_SERVER): Component =
        screen(language, "connection.kick.connect-title", "connection.kick.connect-body", errorCode, reason)

    /** The screen for a player who joined through a blocked domain. */
    fun unofficialDomain(language: String): Component = CommonComponents.renderDisconnectMessage(
        SurfComponentBuilder(),
        SurfTranslations.translator.raw("connection.domain.kick-title", language),
        { append(SurfTranslations.translate(language, "connection.domain.kick-body")) },
    )

    /** The screen for a connection replaced by a newer login of the same account on another proxy. */
    fun loggedInElsewhere(language: String): Component = CommonComponents.renderDisconnectMessage(
        SurfComponentBuilder(),
        SurfTranslations.translator.raw("connection.duplicate.kick-title", language),
        { append(SurfTranslations.translate(language, "connection.duplicate.kick-body")) },
    )

    /** The screen for a player whose transfer from another proxy could not be verified. */
    fun transferNotVerified(language: String): Component = CommonComponents.renderDisconnectMessage(
        SurfComponentBuilder(),
        SurfTranslations.translator.raw("connection.transfer.kick-title", language),
        { append(SurfTranslations.translate(language, "connection.transfer.kick-body")) },
    )

    private fun screen(language: String, titleKey: String, bodyKey: String, errorCode: String, reason: Reason) =
        CommonComponents.renderDisconnectMessage(
            SurfComponentBuilder(),
            SurfTranslations.translator.raw(titleKey, language),
            {
                append(
                    SurfTranslations.translate(
                        language, bodyKey,
                        "code" to SurfComponentBuilder().apply { niceRed(errorCode) }.build(),
                        "reason" to SurfTranslations.translator.raw(reason.key, language),
                    )
                )
            },
            issue = true,
        )
}
