package dev.slne.surf.core.minestom.chat

import dev.slne.surf.core.core.client.chat.processor.ChatProcessorRegistry
import dev.slne.surf.core.minestom.chat.processor.pre.CorrectViewersPreChatProcessor
import dev.slne.surf.core.minestom.chat.processor.pre.FormatPreChatProcessor

/**
 * Registers the chat processors that make up the chat pipeline of this platform.
 */
fun registerProcessors() {
    ChatProcessorRegistry.registerDefaults(CorrectViewersPreChatProcessor, FormatPreChatProcessor)
}
