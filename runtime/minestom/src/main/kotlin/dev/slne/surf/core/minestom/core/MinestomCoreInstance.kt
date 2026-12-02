package dev.slne.surf.core.minestom.core

import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.ClientCoreInstance
import dev.slne.surf.core.core.common.CoreInstance

/** surf-core on Minestom: the connections of [dev.slne.surf.core.core.client.SurfCoreClient]. */
@AutoService(CoreInstance::class)
class MinestomCoreInstance : ClientCoreInstance
