package dev.slne.surf.core.core.common.config

/**
 * Where a config entry applies: the whole network, every server of a category, or one server.
 * The most specific scope wins ([Server] over [Category] over [Global]).
 *
 * Stored and sent as text: `global`, `category:<name>`, `server:<name>` ([key]).
 */
sealed interface ConfigScope {
    /** The textual form stored in `config_entries.scope` and sent in change messages. */
    val key: String

    /** Higher wins when resolving. */
    val precedence: Int

    data object Global : ConfigScope {
        override val key = "global"
        override val precedence = 0
        override fun toString() = key
    }

    data class Category(val name: String) : ConfigScope {
        init {
            require(name.isNotBlank()) { "A category name must not be blank" }
        }

        override val key get() = "$CATEGORY_PREFIX$name"
        override val precedence get() = 1
        override fun toString() = key
    }

    data class Server(val name: String) : ConfigScope {
        init {
            require(name.isNotBlank()) { "A server name must not be blank" }
        }

        override val key get() = "$SERVER_PREFIX$name"
        override val precedence get() = 2
        override fun toString() = key
    }

    companion object {
        const val CATEGORY_PREFIX = "category:"
        const val SERVER_PREFIX = "server:"

        /** Parses [key]; `null` when it is none of the three forms. */
        fun parse(key: String): ConfigScope? = when {
            key == Global.key -> Global
            key.startsWith(CATEGORY_PREFIX) && key.length > CATEGORY_PREFIX.length ->
                Category(key.removePrefix(CATEGORY_PREFIX))

            key.startsWith(SERVER_PREFIX) && key.length > SERVER_PREFIX.length ->
                Server(key.removePrefix(SERVER_PREFIX))

            else -> null
        }
    }
}

/**
 * Who a server is, as far as the config store cares: its name and category from `config.yml`.
 */
data class ConfigIdentity(val server: String, val category: String) {
    /** The scopes that apply to this server, least specific first. */
    val scopes: List<ConfigScope> = listOf(ConfigScope.Global, ConfigScope.Category(category), ConfigScope.Server(server))

    /** Whether an entry or change of [scope] (textual form) concerns this server. */
    fun applies(scope: String): Boolean = scopes.any { it.key == scope }
}
