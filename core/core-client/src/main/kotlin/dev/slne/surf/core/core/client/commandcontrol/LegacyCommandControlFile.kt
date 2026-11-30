package dev.slne.surf.core.core.client.commandcontrol

import dev.slne.surf.core.core.common.commandcontrol.rpc.LegacyCommandGroup
import java.nio.file.Path
import org.spongepowered.configurate.yaml.YamlConfigurationLoader

/**
 * The former `commandcontrol/config.yml` of a Paper server (surf-commandcontrol), read without
 * touching the file:
 *
 * ```yaml
 * bypass-permission: surf.commandcontrol.bypass
 * allow-slash-commands: false
 * allowed-commands:
 *   friend:
 *     permission: surf.core.command.friend
 *     commands: [friend]
 * ```
 */
data class LegacyCommandControlFile(
    val bypassPermission: String?,
    val allowSlashCommands: Boolean,
    val groups: List<LegacyCommandGroup>,
) {
    companion object {
        const val DEFAULT_BYPASS = "surf.commandcontrol.bypass"

        fun read(file: Path): LegacyCommandControlFile {
            val root = YamlConfigurationLoader.builder().path(file).build().load()
            val groups = root.node("allowed-commands").childrenMap().mapNotNull { (key, node) ->
                val permission = node.node("permission").string ?: return@mapNotNull null
                val commands = node.node("commands").childrenList().mapNotNull { it.string }
                LegacyCommandGroup(key.toString(), permission, commands)
            }
            return LegacyCommandControlFile(
                bypassPermission = root.node("bypass-permission").string,
                allowSlashCommands = root.node("allow-slash-commands").getBoolean(false),
                groups = groups,
            )
        }
    }
}
