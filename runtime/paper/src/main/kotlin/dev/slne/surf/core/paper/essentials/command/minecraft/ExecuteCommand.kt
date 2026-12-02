package dev.slne.surf.core.paper.essentials.command.minecraft

import com.mojang.brigadier.tree.CommandNode
import dev.jorel.commandapi.Brigadier
import dev.jorel.commandapi.arguments.LiteralArgument
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.Bukkit

private lateinit var executeNode: CommandNode<Any>
private lateinit var ifNode: CommandNode<Any>
private lateinit var unlessNode: CommandNode<Any>

fun executeCommandAdditions() {
    executeNode = Brigadier.getRootNode().getChild("execute")
    ifNode = executeNode.getChild("if")
    unlessNode = executeNode.getChild("unless")

    executesAsServer()
}

/** `execute as_server …`: runs the rest of the command as the console. */
private fun executesAsServer() {
    executeNode.addChild(
        Brigadier.fromLiteralArgument(
            LiteralArgument("as_server").apply { withPermission(CorePermissions.Essentials.EXECUTE_AS_SERVER) }
        ).fork(executeNode) { _ ->
            mutableListOf(
                Brigadier.getBrigadierSourceFromCommandSender(
                    Bukkit.getConsoleSender()
                )
            )
        }.build()
    )
}
