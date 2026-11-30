package dev.slne.surf.core.minestom.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.ClientCoreInstance
import dev.slne.surf.core.core.client.ClientLoader
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin

@AutoService(CoreInstance::class)
class MinestomCoreInstance : ClientCoreInstance {
    // The plugin folder's root, where surf-core's connection settings always were.
    override val clientLoader = ClientLoader(SurfCoreMinestomPlugin.dataDirectory)
}
