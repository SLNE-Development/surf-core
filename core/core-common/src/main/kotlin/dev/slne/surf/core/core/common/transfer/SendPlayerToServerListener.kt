package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.redis.event.OnRedisEvent

object SendPlayerToServerListener {

    @OnRedisEvent
    fun onSendPlayerToServerResponse(response: SendPlayerToServerRequest.Response) {
        PlayerServerConnectionResultWatcher.complete(response.requestId, response.status)
    }
}