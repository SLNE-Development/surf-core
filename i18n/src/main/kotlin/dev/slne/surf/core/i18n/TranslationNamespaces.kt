package dev.slne.surf.core.i18n

/**
 * Namespaces of translation keys: the part of a key before the first `.` (`friends` of
 * `friends.request.self`). Every key of surf-core and of every plugin starts with its namespace,
 * and the namespace is the folder of its files (`i18n/<namespace>/<language>.yml`). Web interfaces
 * group the table `translations` by it, see `docs/translations.md`.
 */
object TranslationNamespaces {
    /** Lowercase letters and digits, words separated by `-`, e.g. `lobby` or `lobby-cosmetics`. */
    private val PATTERN = Regex("[a-z0-9]+(-[a-z0-9]+)*")

    /** The longest namespace, so `<namespace>.<area>.<name>` fits the key column. */
    const val MAX_LENGTH = 64

    /** Whether [namespace] is a valid namespace name. */
    fun isValid(namespace: String): Boolean = namespace.length <= MAX_LENGTH && PATTERN.matches(namespace)

    /** The namespace of [key]: everything before the first `.` (the key itself if it has none). */
    fun of(key: String): String = key.substringBefore('.')

    /** Whether [key] belongs to [namespace], i.e. starts with `<namespace>.`. */
    fun contains(namespace: String, key: String): Boolean = key.startsWith("$namespace.") && key.length > namespace.length + 1
}
