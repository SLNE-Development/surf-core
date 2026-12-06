package dev.slne.surf.core.core.client.transaction.notification

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.transaction.TransactionMessages
import dev.slne.surf.core.core.client.transaction.platform.transactionPlatform
import dev.slne.surf.core.core.client.transaction.redis.events.pay.PaymentReceivedEvent
import dev.slne.surf.core.core.client.transaction.redis.events.transaction.AdminTransactionEvent
import dev.slne.surf.redis.event.OnRedisEvent

/**
 * Notifies the players on this server whose balance another player (`/pay`) or an administrator
 * (`/surfcore transaction add|remove`) changed, in their language. Subscribed only on platforms
 * that [deliver notifications][dev.slne.surf.core.core.client.transaction.platform.TransactionPlatform.deliversNotifications],
 * so each player is told once.
 */
object TransactionNotificationListener {
    private val deduplicator = NotificationDeduplicator()

    @OnRedisEvent
    fun onPaymentReceived(event: PaymentReceivedEvent) {
        if (!deduplicator.firstDelivery(event, event.receiverUUID)) return

        transactionPlatform.withOnlinePlayer(event.receiverUUID) { receiver ->
            val language = SurfTranslations.language(event.receiverUUID)
            receiver.sendMessage(
                TransactionMessages.paymentReceived(language, event.currency, event.amount, event.senderName)
            )
            receiver.playTransactionNotificationSound()
        }
    }

    @OnRedisEvent
    fun onAdminTransaction(event: AdminTransactionEvent) {
        if (!deduplicator.firstDelivery(event, event.receiverUuid)) return

        transactionPlatform.withOnlinePlayer(event.receiverUuid) { receiver ->
            val language = SurfTranslations.language(event.receiverUuid)
            receiver.sendMessage(
                TransactionMessages.adminNotification(
                    language,
                    event.currency,
                    event.amount,
                    event.senderName,
                    event.added
                )
            )
            receiver.playTransactionNotificationSound()
        }
    }
}
