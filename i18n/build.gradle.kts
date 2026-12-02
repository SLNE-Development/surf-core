plugins {
    id("dev.slne.surf.api.gradle.core")
}

/*
 * The translation engine of surf-core (docs/translations.md): text format, parser, renderer,
 * bundle and the reader of `i18n/<namespace>/<language>.yml`. Self-contained (surf-api, ICU4J).
 *
 * Published so plugins can check their own text files in their tests (`TranslationFiles`); at
 * runtime they never need it, surf-core's plugins ship it.
 */
dependencies {
    // Plural rules and number formats of the translation texts.
    api(libs.icu4j)
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
}
