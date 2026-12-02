package dev.slne.surf.core.paper.essentials.util.world

/** The longest world folder name `/surfcore essentials world` accepts. */
const val MAX_WORLD_FOLDER_NAME_LENGTH = 64

/**
 * The key of the message shown when [isValidWorldFolderName] rejects a name; it takes the
 * placeholder `max` ([MAX_WORLD_FOLDER_NAME_LENGTH]), see [invalidWorldFolderNamePlaceholder].
 */
const val INVALID_WORLD_FOLDER_NAME_KEY = "essentials.world-folder-name.invalid"

/** The placeholder of [INVALID_WORLD_FOLDER_NAME_KEY]. */
val invalidWorldFolderNamePlaceholder: Pair<String, Any?> = "max" to MAX_WORLD_FOLDER_NAME_LENGTH

private val WORLD_FOLDER_NAME = Regex("[a-zA-Z0-9_-]+")

/** Device names Windows refuses as file names, whatever the extension. */
private val RESERVED_NAMES = setOf("con", "prn", "aux", "nul") +
    (1..9).flatMap { listOf("com$it", "lpt$it") }

/**
 * Whether [name] is safe as the folder name of a world: one path segment (no separators, no `.`
 * or `..`, not absolute), only `[a-zA-Z0-9_-]`, at most [MAX_WORLD_FOLDER_NAME_LENGTH] characters
 * and no reserved device name.
 */
fun isValidWorldFolderName(name: String): Boolean =
    name.length in 1..MAX_WORLD_FOLDER_NAME_LENGTH &&
        WORLD_FOLDER_NAME.matches(name) &&
        name.lowercase() !in RESERVED_NAMES
