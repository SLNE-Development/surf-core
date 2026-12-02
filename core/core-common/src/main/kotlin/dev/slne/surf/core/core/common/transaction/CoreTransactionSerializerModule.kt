package dev.slne.surf.core.core.common.transaction

import dev.slne.surf.core.api.transaction.Transaction
import kotlinx.serialization.modules.SerializersModule

/** The transaction feature's part of [dev.slne.surf.core.core.common.CoreSerializerModule]. */
object CoreTransactionSerializerModule {
    val module = SerializersModule {
        polymorphic(Transaction::class, TransactionImpl::class, TransactionImpl.serializer())
    }
}
