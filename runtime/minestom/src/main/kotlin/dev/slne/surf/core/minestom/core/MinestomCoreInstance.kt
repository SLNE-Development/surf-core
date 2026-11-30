package dev.slne.surf.core.minestom.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.ClientCoreInstance
import dev.slne.surf.core.core.client.ClientLoader
import dev.slne.surf.core.core.common.CoreInstance

@AutoService(CoreInstance::class)
class MinestomCoreInstance : ClientCoreInstance {
    override val clientLoader = ClientLoader(SurfCoreMinestomPlugin.dataDirectory)
}
