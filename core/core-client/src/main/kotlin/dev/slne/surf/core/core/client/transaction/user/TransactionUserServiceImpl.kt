package dev.slne.surf.core.core.client.transaction.user

import com.google.auto.service.AutoService
import dev.slne.surf.core.api.transaction.user.TransactionUserService
import java.util.UUID

@AutoService(TransactionUserService::class)
class TransactionUserServiceImpl : TransactionUserService {
    override fun byUuid(uuid: UUID) = ClientTransactionUserImpl(uuid)
}
