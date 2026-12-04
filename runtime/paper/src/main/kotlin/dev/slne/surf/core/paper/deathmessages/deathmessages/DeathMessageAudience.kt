package dev.slne.surf.core.paper.deathmessages.deathmessages

/**
 * Which death message a receiver gets when the dead player or their killer may be vanished (the
 * network vanish rule, `maySee` on Paper): a vanished player must not show up in a death message for
 * anyone who may not see them.
 */
enum class DeathMessageVariant {
    /** The receiver may not see the dead player: no message at all. */
    NONE,

    /** The message naming the killer. */
    FULL,

    /** The message without the killer (by the cause of death), for a receiver who may not see the killer. */
    WITHOUT_KILLER,
    ;

    companion object {
        /**
         * The variant for a receiver who may ([seesVictim]) or may not see the dead player and may
         * ([seesKiller]) or may not see the killer (`true` without a player killer).
         */
        fun of(seesVictim: Boolean, seesKiller: Boolean): DeathMessageVariant = when {
            !seesVictim -> NONE
            !seesKiller -> WITHOUT_KILLER
            else -> FULL
        }
    }
}
