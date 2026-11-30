package dev.slne.surf.core.core.client.settings.rpc

import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.common.settings.rpc.SettingsRpcService

val settingsRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<SettingsRpcService>() }
