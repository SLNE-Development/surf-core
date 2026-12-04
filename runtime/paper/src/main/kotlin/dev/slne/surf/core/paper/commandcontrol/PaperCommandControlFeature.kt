package dev.slne.surf.core.paper.commandcontrol

import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.SurfPaperNmsBridge
import dev.slne.surf.core.core.client.commandcontrol.CommandControlStore
import dev.slne.surf.core.core.client.commandcontrol.LegacyCommandControlFile
import dev.slne.surf.core.core.client.config.ConfigCommands
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.core.common.commandcontrol.CommandGroup
import dev.slne.surf.core.core.common.commandcontrol.CommandGroups
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.commandcontrol.listeners.CommandListener
import dev.slne.surf.core.paper.commandcontrol.listeners.CommandSuggestionListener
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.i18n.Languages
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.moveTo
import kotlin.io.path.name
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The former surf-commandcontrol Paper plugin: players only see and run the commands of the
 * commandcontrol groups their permissions allow (docs/commandcontrol.md). The groups live in the
 * database ([CommandControlStore]) with global, category and server scopes and are edited with
 * `/surfcore commandcontrol …`.
 */
object PaperCommandControlFeature : PaperFeature {
    private val log = logger()

    override val name = "commandcontrol"
    override val switchable = true

    lateinit var settings: StoredConfig<CommandControlSettings>
        private set

    override suspend fun onLoad() {
        settings = ConfigStore.register(name)
        CommandControlStore.onChange(::applyGroups)
        CommandControlStore.start()
        migrateLegacyFile(dataPath.resolve("config.yml"))
        CommandControlStore.groups.forEach { declarePermission(it) }
    }

    @OptIn(NmsUseWithCaution::class)
    override suspend fun onEnable() {
        CommandListener.register()
        SurfPaperNmsBridge.registerServerboundPacketListener(CommandSuggestionListener)
    }

    override suspend fun onDisable() {
        CommandControlStore.stop()
    }

    override fun adminActions() = commandControlAdminActions()

    /** The labels [sender] may see and run on this server. */
    fun allowedCommands(sender: CommandSender): Set<String> {
        val allowed = CommandControlStore.allowedCommands(sender::hasPermission)
        if (!settings.value.allowSlashCommands) return allowed
        // WorldEdit-style `//wand`: the registered label is `/wand`, stored as such
        return allowed + CommandGroups.slashCommands(Bukkit.getCommandMap().knownCommands.keys)
    }

    fun bypasses(sender: CommandSender) = sender.hasPermission(CorePermissions.CommandControl.BYPASS)

    private fun applyGroups(groups: List<CommandGroup>) {
        groups.forEach(::declarePermission)
        if (!plugin.isEnabled) return
        // per player on its own scheduler: the Bukkit scheduler throws on Folia
        Bukkit.getOnlinePlayers().forEach { player ->
            player.scheduler.run(plugin, { player.updateCommands() }, null)
        }
    }

    private fun declarePermission(group: CommandGroup) {
        if (!group.everybody) CorePermissions.create(group.permission)
    }

    /**
     * Takes over the former `commandcontrol/config.yml` once (then renamed `config.yml.migrated`).
     * While the microservice is unreachable its groups are only used on this server and the file
     * is migrated on a later start.
     */
    private suspend fun migrateLegacyFile(file: Path) {
        if (!file.exists()) return
        val legacy = try {
            LegacyCommandControlFile.read(file)
        } catch (e: Exception) {
            log.atSevere().withCause(e).log("Could not read the legacy commandcontrol config %s, not migrating it", file)
            return
        }
        if (legacy.bypassPermission != null && legacy.bypassPermission != LegacyCommandControlFile.DEFAULT_BYPASS) {
            log.atWarning().log(
                "The legacy bypass permission %s is no longer used; grant %s instead",
                legacy.bypassPermission, CorePermissions.CommandControl.BYPASS
            )
        }

        val server = ConfigStore.identity.server
        if (!CommandControlStore.online) {
            CommandControlStore.useLocally(legacy.groups.map {
                CommandGroup(ConfigScope.Server(server).key, it.name, it.permission, it.commands.map(CommandGroups::normalize))
            })
            log.atWarning().log("Using %s locally until the microservice is reachable", file)
            return
        }

        try {
            val result = withTimeout(10.seconds) { CommandControlStore.service.migrateLegacy(server, legacy.groups) }
            if (legacy.allowSlashCommands) {
                ConfigCommands.set(Languages.FALLBACK, name, "allowSlashCommands true --server $server", "migration:$server")
            }
            file.moveTo(file.resolveSibling("${file.name}.migrated"), overwrite = true)
            CommandControlStore.reload()
            log.atInfo().log(
                "Migrated %s: global %s, server %s, unchanged %s",
                file, result.global, result.server, result.unchanged
            )
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atSevere().withCause(e).log("Migrating %s failed; it is tried again on the next start", file)
        }
    }
}

/** The settings of commandcontrol in the config store (feature `commandcontrol`). */
@ConfigSerializable
data class CommandControlSettings(
    @param:Comment("Lets everybody see and run the commands starting with '/' (WorldEdit's //wand …); the plugins check their own permissions.")
    val allowSlashCommands: Boolean = false,
)
