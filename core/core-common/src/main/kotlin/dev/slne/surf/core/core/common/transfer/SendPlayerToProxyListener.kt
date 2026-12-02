package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.redis.event.OnRedisEvent

object SendPlayerToProxyListener {

    @OnRedisEvent
    fun onSendPlayerToProxyResponse(response: SendPlayerToProxyRequest.Response) {
        PlayerProxyConnectionResultWatcher.complete(response.playerUuid, response.status)
    }
}