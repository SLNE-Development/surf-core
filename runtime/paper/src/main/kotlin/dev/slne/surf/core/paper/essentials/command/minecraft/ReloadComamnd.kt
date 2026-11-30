package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import org.bukkit.Bukkit

fun reloadCommand() = commandTree("reload") {
    withPermission(EssentialsPermissionRegistry.RELOAD_COMMAND)
    anyExecutor { executor, _ ->
        executor.sendText {
            appendInfoPrefix()
            info("Der Server wird neugeladen...")
        }

        if (!Bukkit.getServer().isFolia()) {
            Bukkit.getServer().reloadData()
        } else {
            executor.sendText {
                appendErrorPrefix()
                error(
                    "Der Server konnte nicht komplett neu geladen werden, da Folia verwendet wird.".toSmallCaps()
                )
            }
        }


        Bukkit.getServer().reloadWhitelist()
        Bukkit.getServer().reloadCommandAliases()
        Bukkit.getServer().reloadPermissions()

        executor.sendText {
            appendSuccessPrefix()
            success("Der Server wurde neu geladen.")
            appendNewErrorPrefixedLine {
                error("Bitte beachte, das dies kein Plugin-Reload ist, da dieser nicht mehr unterstützt wird. Bei Plugin Änderungen, bitte starte den Server neu.".toSmallCaps())
            }
        }
    }
}