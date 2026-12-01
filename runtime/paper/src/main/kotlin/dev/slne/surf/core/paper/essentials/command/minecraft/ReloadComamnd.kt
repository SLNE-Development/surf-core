package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import org.bukkit.Bukkit

fun reloadCommand() = commandTree("reload") {
    withPermission(CorePermissions.Essentials.RELOAD_COMMAND)
    anyExecutor { executor, _ ->
        executor.sendTranslated("essentials.reload.reloading")

        if (!Bukkit.getServer().isFolia()) {
            Bukkit.getServer().reloadData()
        } else {
            executor.sendTranslated("essentials.reload.folia")
        }

        Bukkit.getServer().reloadWhitelist()
        Bukkit.getServer().reloadCommandAliases()
        Bukkit.getServer().reloadPermissions()

        executor.sendTranslated("essentials.reload.done")
    }
}
