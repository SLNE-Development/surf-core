package dev.slne.surf.core.core.client.settings.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.settings.rpc.SettingsRpcService

val settingsRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<SettingsRpcService>().timed() }
