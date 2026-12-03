package dev.slne.surf.monitoring.metrics

import java.util.Locale

/**
 * Client brands (the `minecraft:brand` a client sends, free text) reduced to a fixed set of tag
 * values, so `surf_core_players_brand{brand}` cannot grow without bound.
 */
object ClientBrands {
    /** Known brands, matched in this order as substrings of the lower-cased brand. */
    private val KNOWN = listOf(
        "lunarclient" to "lunar",
        "lunar" to "lunar",
        "badlion" to "badlion",
        "labymod" to "labymod",
        "feather" to "feather",
        "neoforge" to "neoforge",
        "forge" to "forge",
        "fml" to "forge",
        "quilt" to "quilt",
        "fabric" to "fabric",
        "optifine" to "optifine",
        "vanilla" to "vanilla",
        "geyser" to "bedrock",
        "floodgate" to "bedrock",
    )

    /** `unknown` for no brand (yet), `other` for one not in the list. */
    fun normalize(brand: String?): String {
        val text = brand?.trim()?.lowercase(Locale.ROOT)
        if (text.isNullOrEmpty()) return "unknown"
        return KNOWN.firstOrNull { (marker, _) -> marker in text }?.second ?: "other"
    }
}
