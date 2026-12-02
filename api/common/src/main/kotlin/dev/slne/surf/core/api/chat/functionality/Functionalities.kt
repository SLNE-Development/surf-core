package dev.slne.surf.core.api.chat.functionality

import kotlinx.serialization.Serializable

@Serializable
data class Functionalities(
    val localChatEnabled: Boolean = true
) {
    companion object {
        val EMPTY = Functionalities()
    }
}
