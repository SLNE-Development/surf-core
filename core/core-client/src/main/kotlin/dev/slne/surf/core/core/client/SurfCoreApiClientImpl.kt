package dev.slne.surf.core.core.client

import dev.slne.surf.core.core.common.SurfCoreApiImpl
import dev.slne.surf.core.core.common.player.rabbit.load.LoadOfflinePlayerNameEntriesRequestPacket

abstract class SurfCoreApiClientImpl : SurfCoreApiImpl() {
    override suspend fun loadOfflinePlayerNameEntries() =
        ClientCoreInstance.rabbitApi.sendRequest(LoadOfflinePlayerNameEntriesRequestPacket()).entries
}