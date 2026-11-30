package dev.slne.surf.core.paper.essentials.command.argument.world

import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.paper.command.argumentError
import dev.slne.surf.core.paper.essentials.util.world.INVALID_WORLD_FOLDER_NAME
import dev.slne.surf.core.paper.essentials.util.world.isValidWorldFolderName
import java.io.File
import org.bukkit.Bukkit


val worldPath: File
    get() = Bukkit.getServer().levelDirectory.resolve("dimensions")
        .resolve("minecraft").toFile()

class WorldFoldersArgument(nodeName: String) :
    CustomArgument<String, String>(StringArgument(nodeName), { info ->
        if (!isValidWorldFolderName(info.input)) {
            throw argumentError(INVALID_WORLD_FOLDER_NAME)
        }

        if (File(worldPath, info.input).exists()) {
            info.input
        } else {
            throw CustomArgumentException.fromAdventureComponent {
                buildText {
                    appendErrorPrefix()
                    error("Der Welten-Ordner wurde nicht gefunden.")
                }
            }
        }
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection {
                worldPath.listFiles()
                    ?.filter { isMinecraftWorldFolder(it) && isValidWorldFolderName(it.name) }
                    ?.map(File::getName)
                    ?: emptyList()
            }
        )
    }
}

private fun isMinecraftWorldFolder(folder: File): Boolean {
    if (!folder.isDirectory) return false

    val dataFolder = File(folder, "data")

    return dataFolder.exists() && dataFolder.isDirectory
}


inline fun CommandTree.worldFoldersArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    WorldFoldersArgument(nodeName).setOptional(optional).apply(block)
)

inline fun Argument<*>.worldFoldersArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    WorldFoldersArgument(nodeName).setOptional(optional).apply(block)
)