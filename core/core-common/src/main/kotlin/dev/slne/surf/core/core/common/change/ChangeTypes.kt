package dev.slne.surf.core.core.common.change

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The message types on [Changes.CHANNEL]. Each one is documented with its JSON schema in
 * `docs/change-events.md`; add new types there too.
 */
object ChangeTypes {
    /** A config entry of a feature changed: `feature`, `scope`, optional `keys`. */
    const val CONFIG = "config"

    /** A feature switch changed (takes effect on the next start): `scope`, optional `features`. */
    const val FEATURES = "features"

    /** Translations changed (owned by the translation feature): `language`, optional `keys`. */
    const val TRANSLATION = "translation"

    /** commandcontrol groups changed: `scope`, optional `groups`. */
    const val COMMANDCONTROL = "commandcontrol"

    /**
     * `{"type":"commandcontrol","scope":…,"groups":[…]}`; `groups` is left out when `null`, which
     * means any group of [scope] may have changed.
     */
    fun commandControl(scope: String, groups: Collection<String>? = null): JsonObject =
        Changes.change(COMMANDCONTROL) {
            put("scope", JsonPrimitive(scope))
            if (groups != null) put("groups", JsonArray(groups.map(::JsonPrimitive)))
        }

    /** `{"type":"config","feature":…,"scope":…,"keys":[…]}`; `keys` is left out when `null`. */
    fun config(feature: String, scope: String, keys: Collection<String>? = null): JsonObject =
        Changes.change(CONFIG) {
            put("feature", JsonPrimitive(feature))
            put("scope", JsonPrimitive(scope))
            if (keys != null) put("keys", JsonArray(keys.map(::JsonPrimitive)))
        }

    /** `{"type":"features","scope":…,"features":[…]}`; `features` is left out when `null`. */
    fun features(scope: String, features: Collection<String>? = null): JsonObject =
        Changes.change(FEATURES) {
            put("scope", JsonPrimitive(scope))
            if (features != null) put("features", JsonArray(features.map(::JsonPrimitive)))
        }

    /**
     * `{"type":"translation","language":…,"keys":[…]}`; `keys` is left out when `null`, which
     * (like an empty array) means every text of [language].
     */
    fun translation(language: String, keys: Collection<String>? = null): JsonObject =
        Changes.change(TRANSLATION) {
            put("language", JsonPrimitive(language))
            if (keys != null) put("keys", JsonArray(keys.map(::JsonPrimitive)))
        }
}
