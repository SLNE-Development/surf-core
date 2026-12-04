package dev.slne.surf.core.velocity.connection.command

import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Limits how many `/link <code>` attempts a player may make per [window], so nobody can guess the
 * code of someone else's running link on this proxy (the auth service limits too, out of our view).
 */
class LinkAttempts(
    private val maxAttempts: Int = 5,
    private val window: Duration = 1.minutes,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val attempts = ConcurrentHashMap<UUID, ArrayDeque<Long>>()

    /** Counts an attempt of [uuid]; `false` when the player has used up the attempts of the window. */
    fun tryAcquire(uuid: UUID): Boolean {
        var allowed = false
        attempts.compute(uuid) { _, previous ->
            val now = clock()
            val recent = previous ?: ArrayDeque()
            while (recent.isNotEmpty() && now - recent.first() >= window.inWholeMilliseconds) {
                recent.removeFirst()
            }
            allowed = recent.size < maxAttempts
            if (allowed) recent.addLast(now)
            recent
        }
        return allowed
    }
}
