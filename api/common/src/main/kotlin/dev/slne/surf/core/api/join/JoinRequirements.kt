package dev.slne.surf.core.api.join

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.feature.SurfFeatures
import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer

/**
 * The join gates of this server (each platform has its own: the proxy for network logins and
 * server connections, a backend for players joining it).
 *
 * A player joins only if **every** registered [JoinRequirement] allows it; otherwise they are
 * refused with the reason of the first one that refuses, in registration order. A requirement that
 * throws refuses the join (with a generic message), so a gate that cannot be checked stays closed.
 *
 * Where they are evaluated: the proxy checks its own requirements at login and before every
 * server connection, and asks the target backend to check the backend's requirements before
 * connecting the player there. A backend checks its requirements itself only for players the proxy
 * did not check (no proxy in front, or the proxy could not reach it).
 */
public object JoinRequirements {
    /**
     * The feature that evaluates the requirements. Where it is switched off nobody checks them, so
     * [register] and [check] throw [dev.slne.surf.core.api.feature.FeatureDisabledException]
     * (check [SurfFeatures.isEnabled] first when registering from an optional integration).
     */
    public const val FEATURE: String = "join"

    private val log = logger()

    /** Copy-on-write, so [check] reads without locking and keeps the registration order. */
    @Volatile
    private var requirements: Map<String, JoinRequirement> = emptyMap()

    /** The ids of the registered requirements, in registration order. */
    public val ids: List<String> get() = requirements.keys.toList()

    /**
     * Registers [requirement] as [id]. An existing requirement with the same id is replaced (it keeps
     * its position).
     */
    @Synchronized
    public fun register(id: String, requirement: JoinRequirement) {
        SurfFeatures.requireEnabled(FEATURE)
        require(id.isNotBlank()) { "Join requirement id must not be blank" }
        requirements = LinkedHashMap(requirements).apply { put(id, requirement) }
    }

    /** Removes the requirement [id]; does nothing if there is none. */
    @Synchronized
    public fun unregister(id: String) {
        if (id in requirements) {
            requirements = LinkedHashMap(requirements).apply { remove(id) }
        }
    }

    public fun isRegistered(id: String): Boolean = id in requirements.keys

    /** Checks [attempt] against every requirement; `null` when the player may join. */
    public suspend fun check(attempt: JoinAttempt): JoinDenial? {
        SurfFeatures.requireEnabled(FEATURE)
        for ((id, requirement) in requirements) {
            val reason = try {
                requirement.check(attempt)
            } catch (e: CancellationException) {
                // The check itself was cancelled: pass that on.
                if (!currentCoroutineContext().isActive) throw e
                // The requirement's own timeout (or cancellation) must not let the player through.
                log.atSevere().withCause(e).log(
                    "Join requirement '%s' was cancelled for %s (%s); refusing the join",
                    id, attempt.name, attempt.uuid
                )
                checkFailedMessage(attempt)
            } catch (e: Exception) {
                log.atSevere().withCause(e).log(
                    "Join requirement '%s' failed for %s (%s); refusing the join",
                    id, attempt.name, attempt.uuid
                )
                checkFailedMessage(attempt)
            }

            if (reason != null) {
                return JoinDenial(id, reason)
            }
        }

        return null
    }

    /**
     * The refusal when a requirement threw (`join.check-failed.*`), in the player's language. The
     * join must be refused even where the texts cannot be looked up (no translation service, as in
     * plain API tests, or a broken lookup): then the German default text is used.
     */
    private fun checkFailedMessage(attempt: JoinAttempt): Component = try {
        translatedCheckFailedMessage(attempt)
    } catch (e: VirtualMachineError) {
        throw e
    } catch (e: Throwable) {
        log.atWarning().withCause(e).log("Could not translate the join-check-failed message; using the German default")
        disconnectMessage(
            "BEITRITT NICHT MÖGLICH",
            buildText { variableValue("Dein Beitritt konnte gerade nicht geprüft werden.") },
            buildText { spacer("Bitte versuche es in einigen Sekunden erneut.") },
        )
    }

    private fun translatedCheckFailedMessage(attempt: JoinAttempt): Component {
        val language = try {
            SurfTranslationsApi.language(attempt.uuid)
        } catch (e: Exception) {
            FALLBACK_LANGUAGE
        }
        val title = PlainTextComponentSerializer.plainText()
            .serialize(SurfTranslationsApi.translate(language, "join.check-failed.title"))
        return disconnectMessage(
            title,
            SurfTranslationsApi.translate(language, "join.check-failed.reason"),
            SurfTranslationsApi.translate(language, "join.check-failed.footer"),
        )
    }

    private fun disconnectMessage(title: String, reason: Component, footer: Component) = buildText {
        appendDisconnectMessage(title, { append(reason) }, { append(footer) })
    }

    private const val FALLBACK_LANGUAGE = "de"
}
