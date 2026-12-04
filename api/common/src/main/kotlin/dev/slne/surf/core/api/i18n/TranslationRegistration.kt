package dev.slne.surf.core.api.i18n

/**
 * The answer to [SurfTranslationsApi.registerTranslations]. Only [Registered] makes texts
 * available; every other variant registers nothing.
 */
public sealed interface TranslationRegistration {
    /** The namespace that was to be registered. */
    public val namespace: String

    /**
     * The texts are available on this server and are being seeded into the network's table.
     *
     * @property keys how many keys the namespace has
     * @property warnings problems that do not stop the registration (a missing language, a key
     *           in only one language, a malformed text, different placeholders); the same lines
     *           `TranslationFiles.problems` reports in tests
     */
    public data class Registered(override val namespace: String, val keys: Int, val warnings: List<String>) : TranslationRegistration

    /** The namespace is no valid name: lowercase letters, digits and `-`, at most 64 characters. */
    public data class InvalidNamespace(override val namespace: String) : TranslationRegistration

    /** The namespace belongs to surf-core (`common`, `friends`, …). */
    public data class ReservedNamespace(override val namespace: String) : TranslationRegistration

    /** The class loader has no `i18n/<namespace>/<language>.yml` for any supported language. */
    public data class NoTexts(override val namespace: String) : TranslationRegistration

    /**
     * A file is no YAML map of keys to texts, or keys do not start with `<namespace>.`.
     *
     * @property problems one readable line per problem
     */
    public data class InvalidFiles(override val namespace: String, val problems: List<String>) : TranslationRegistration
}
