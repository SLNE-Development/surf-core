package dev.slne.surf.core.api

/**
 * Marks declarations of the surf-core API modules that only surf-core itself may use: hooks the
 * platform plugins call while starting, serializers of the wire format and helpers the entry points
 * are built with. They are public only because Kotlin has no visibility between "module" and
 * "everyone"; they may change or disappear in any release, without a deprecation cycle and without
 * an entry in the migration notes.
 *
 * Using one is a compile error. surf-core's own modules opt in once for the whole module
 * (`-opt-in=dev.slne.surf.core.api.InternalSurfCoreApi` in the root build script); a plugin that
 * opts in with `@OptIn(InternalSurfCoreApi::class)` accepts that its code may break with any
 * surf-core update.
 */
@RequiresOptIn(
    message = "Internal surf-core API: only surf-core itself may use it, it may change in any release.",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY,
    AnnotationTarget.PROPERTY_SETTER,
    AnnotationTarget.CONSTRUCTOR,
    AnnotationTarget.TYPEALIAS,
)
@MustBeDocumented
public annotation class InternalSurfCoreApi
