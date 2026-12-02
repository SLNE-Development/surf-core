package dev.slne.surf.core.core.client.transaction.notification

import dev.slne.surf.api.core.generated.SoundKeys
import dev.slne.surf.api.core.messages.adventure.playSound
import dev.slne.surf.core.core.client.transaction.TransactionClient
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.sound.Sound

/**
 * Plays the sound that accompanies a balance change notification, unless the config
 * (`notificationSound`) switched it off.
 */
fun Audience.playTransactionNotificationSound() {
    if (!TransactionClient.config.value.notificationSound) return

    playSound(true) {
        type(SoundKeys.ENTITY_CHICKEN_EGG)
        volume(0.5f)
        source(Sound.Source.PLAYER)
    }
}
