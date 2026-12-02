package dev.slne.surf.core.core.client.contentcreator.config

/**
 * The Twitch API credentials. They are secrets and therefore not part of the config store: they
 * are read from the environment variables `SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_ID` and
 * `SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_SECRET` (empty when unset, as the former config
 * defaults were). Read once when the Twitch client is built, so a change needs a restart.
 */
object TwitchConfig {
    const val CLIENT_ID_ENV = "SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_ID"
    const val CLIENT_SECRET_ENV = "SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_SECRET"

    val clientId: String get() = System.getenv(CLIENT_ID_ENV).orEmpty()
    val clientSecret: String get() = System.getenv(CLIENT_SECRET_ENV).orEmpty()
}
