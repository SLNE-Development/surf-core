package dev.slne.surf.core.core.client.chat.processor

/**
 * The order of the pre processors; processors with the same order run in the order they were
 * registered, see [ChatProcessorRegistry.registerDefaults].
 */
object ProcessorOrder {
    const val FORMAT = 0
    const val CORRECT_VIEWERS = 5
    const val VALIDATE = 10
    const val IGNORE = 20
    const val SLOW_CHAT = 30
}
