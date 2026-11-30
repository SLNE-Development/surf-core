package dev.slne.surf.core.paper.contentcreator.platform

import com.github.shynixn.mccoroutine.folia.scope
import com.google.auto.service.AutoService
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.core.client.contentcreator.platform.ContentCreatorPlatform
import dev.slne.surf.core.paper.contentcreator.PaperContentCreatorFeature
import dev.slne.surf.core.paper.plugin
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.nio.file.Path
import java.util.*
import kotlinx.coroutines.CoroutineScope
import org.bukkit.Bukkit

@AutoService(ContentCreatorPlatform::class)
class PaperContentCreatorPlatform : ContentCreatorPlatform {
    override val dataPath: Path
        get() = PaperContentCreatorFeature.dataPath

    override val pluginScope: CoroutineScope
        get() = plugin.scope

    override fun onlinePlayerUuids(): ObjectSet<UUID> =
        Bukkit.getOnlinePlayers().mapTo(mutableObjectSetOf()) { it.uniqueId }
}
