package dev.slne.surf.core.api.join

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.feature.SurfFeatures
import kotlinx.coroutines.CancellationException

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
object JoinRequirements {
    /**
     * The feature that evaluates the requirements. Where it is switched off nobody checks them, so
     * [register] and [check] throw [dev.slne.surf.core.api.feature.FeatureDisabledException]
     * (check [SurfFeatures.isEnabled] first when registering from an optional integration).
     */
    const val FEATURE = "join"

    private val log = logger()

    /** Copy-on-write, so [check] reads without locking and keeps the registration order. */
    @Volatile
    private var requirements: Map<String, JoinRequirement> = emptyMap()

    /** The ids of the registered requirements, in registration order. */
    val ids: List<String> get() = requirements.keys.toList()

    /**
     * Registers [requirement] as [id]. An existing requirement with the same id is replaced (it keeps
     * its position).
     */
    @Synchronized
    fun register(id: String, requirement: JoinRequirement) {
        SurfFeatures.requireEnabled(FEATURE)
        require(id.isNotBlank()) { "Join requirement id must not be blank" }
        requirements = LinkedHashMap(requirements).apply { put(id, requirement) }
    }

    /** Removes the requirement [id]; does nothing if there is none. */
    @Synchronized
    fun unregister(id: String) {
        if (id in requirements) {
            requirements = LinkedHashMap(requirements).apply { remove(id) }
        }
    }

    fun isRegistered(id: String) = id in requirements.keys

    /** Checks [attempt] against every requirement; `null` when the player may join. */
    suspend fun check(attempt: JoinAttempt): JoinDenial? {
        SurfFeatures.requireEnabled(FEATURE)
        for ((id, requirement) in requirements) {
            val reason = try {
                requirement.check(attempt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atSevere().withCause(e).log(
                    "Join requirement '%s' failed for %s (%s); refusing the join",
                    id, attempt.name, attempt.uuid
                )
                checkFailedMessage
            }

            if (reason != null) {
                return JoinDenial(id, reason)
            }
        }

        return null
    }

    private val checkFailedMessage = buildText {
        appendDisconnectMessage("BEITRITT NICHT MÖGLICH", {
            variableValue("Dein Beitritt konnte gerade nicht geprüft werden.")
        }, {
            spacer("Bitte versuche es in einigen Sekunden erneut.")
        })
    }
}
