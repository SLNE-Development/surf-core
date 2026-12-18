package dev.slne.surf.core.core.client.command

import java.time.Duration

/**
 * How long the confirmation buttons of destructive commands stay valid, on every platform (clan
 * disband and leave, friend removal, the proxy's server shutdown). After that Adventure no longer
 * runs the button's action and the command has to be run again.
 */
val CONFIRMATION_LIFETIME: Duration = Duration.ofMinutes(1)
