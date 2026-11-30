package dev.slne.surf.core.velocity.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.ClientCoreInstance
import dev.slne.surf.core.core.client.ClientLoader
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.velocity.plugin

@AutoService(CoreInstance::class)
class VelocityCoreInstance : ClientCoreInstance {
    override val clientLoader: ClientLoader = ClientLoader(plugin.dataPath)
}