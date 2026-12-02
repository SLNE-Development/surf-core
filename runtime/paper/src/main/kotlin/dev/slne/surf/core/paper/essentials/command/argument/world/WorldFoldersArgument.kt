package dev.slne.surf.core.paper.essentials.command.argument.world

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.paper.essentials.command.argument.translatedArgumentError
import dev.slne.surf.core.paper.essentials.util.world.INVALID_WORLD_FOLDER_NAME_KEY
import dev.slne.surf.core.paper.essentials.util.world.invalidWorldFolderNamePlaceholder
import dev.slne.surf.core.paper.essentials.util.world.isValidWorldFolderName
import java.io.File
import org.bukkit.Bukkit


val worldPath: File
    get() = Bukkit.getServer().levelDirectory.resolve("dimensions")
        .resolve("minecraft").toFile()

class WorldFoldersArgument(nodeName: String) :
    CustomArgument<String, String>(StringArgument(nodeName), { info ->
        if (!isValidWorldFolderName(info.input)) {
            throw translatedArgumentError(info.sender, INVALID_WORLD_FOLDER_NAME_KEY, invalidWorldFolderNamePlaceholder)
        }

        if (File(worldPath, info.input).exists()) {
            info.input
        } else {
            throw translatedArgumentError(info.sender, "essentials.argument.world-folder-not-found")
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
