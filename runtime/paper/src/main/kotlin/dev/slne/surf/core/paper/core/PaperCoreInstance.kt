package dev.slne.surf.core.paper.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.ClientCoreInstance
import dev.slne.surf.core.core.client.ClientLoader
import dev.slne.surf.core.core.common.CoreInstance

@AutoService(CoreInstance::class)
class PaperCoreInstance : ClientCoreInstance {
    override val clientLoader: ClientLoader = ClientLoader(PaperCoreBootstrap.context.dataDirectory)
}