package dev.slne.surf.core.paper.commandcontrol

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.api.core.messages.joinToComponentNewLine
import dev.slne.surf.core.core.client.commandcontrol.CommandControlStore
import dev.slne.surf.core.core.client.config.ConfigCommands
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.commandcontrol.CommandGroup
import dev.slne.surf.core.core.common.commandcontrol.CommandGroups
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender

private const val SCOPE_FLAGS = "[--server <s>|--category <c>|--global]"

/** The word written instead of a permission to open a group to everybody. */
private const val EVERYBODY = "everybody"

/**
 * `/surfcore commandcontrol list|set|add|remove|delete|reload` (docs/commandcontrol.md). Every
 * edit goes through the microservice, which announces it on the change bus so all servers reload.
 */
fun commandControlAdminActions() = listOf(
    action("list", CorePermissions.CommandControl.ADMIN_LIST, "[--server <s>|--category <c>|--global]") { sender, args ->
        if (args.words.isNotEmpty()) usage(sender, "list $SCOPE_FLAGS")
        sender.sendList(args.scopeGiven, args.scope)
    },
    action("set", CorePermissions.CommandControl.ADMIN_SET, "<group> <permission|$EVERYBODY> <commands...> $SCOPE_FLAGS") { sender, args ->
        if (args.words.size < 3) usage(sender, "set <group> <permission|$EVERYBODY> <commands...> $SCOPE_FLAGS")
        val name = sender.groupName(args.words[0])
        val permission = args.words[1].let { if (it.equals(EVERYBODY, ignoreCase = true)) "" else it }
        sender.write(args.scope, name, permission, args.words.drop(2))
    },
    action("add", CorePermissions.CommandControl.ADMIN_ADD, "<group> <commands...> $SCOPE_FLAGS") { sender, args ->
        if (args.words.size < 2) usage(sender, "add <group> <commands...> $SCOPE_FLAGS")
        val name = sender.groupName(args.words[0])
        // the group in that scope, else the one this server uses (to take its permission over)
        val base = sender.storedGroup(args.scope, name)
            ?: CommandControlStore.groups.firstOrNull { it.name == name }
            ?: failCommand(sender.translate("commandcontrol.admin.add.unknown-group", "name" to name))
        sender.write(args.scope, name, base.permission, base.commands + args.words.drop(1))
    },
    action("remove", CorePermissions.CommandControl.ADMIN_REMOVE, "<group> <commands...> $SCOPE_FLAGS") { sender, args ->
        if (args.words.size < 2) usage(sender, "remove <group> <commands...> $SCOPE_FLAGS")
        val name = sender.groupName(args.words[0])
        val group = sender.storedGroup(args.scope, name) ?: sender.notInScope(name, args.scope)
        val removed = args.words.drop(1).map(CommandGroups::normalize).toSet()
        sender.write(args.scope, name, group.permission, group.commands.filterNot { it in removed })
    },
    action("delete", CorePermissions.CommandControl.ADMIN_DELETE, "<group> $SCOPE_FLAGS") { sender, args ->
        if (args.words.size != 1) usage(sender, "delete <group> $SCOPE_FLAGS")
        val name = sender.groupName(args.words[0])
        if (!CommandControlStore.service.deleteGroup(args.scope.key, name, sender.name)) sender.notInScope(name, args.scope)
        sender.sendMessage(sender.translate("commandcontrol.admin.delete.done", "name" to name, "scope" to args.scope.key))
    },
    action("reload", CorePermissions.CommandControl.ADMIN_RELOAD, "") { sender, _ ->
        CommandControlStore.service.announceReload(sender.name)
        sender.sendMessage(sender.translate("commandcontrol.admin.reload.done"))
    },
)

private data class ActionArguments(val words: List<String>, val scope: ConfigScope, val scopeGiven: Boolean)

private fun action(
    name: String,
    permission: String,
    arguments: String,
    run: suspend (CommandSender, ActionArguments) -> Unit,
) = PaperAdminAction(name, permission, "commandcontrol.admin.help.$name", arguments) {
    if (arguments.isNotEmpty()) {
        greedyStringArgument("arguments", optional = true) {
            replaceSuggestions(ArgumentSuggestions.strings { CommandControlStore.groups.map { it.name }.toTypedArray() })
        }
    }
    anyExecutorSuspend { sender, args -> run(sender, sender.parse(args)) }
}

private fun CommandSender.parse(args: CommandArguments): ActionArguments {
    val raw = args.getOptional("arguments").orElse("") as String
    val parsed = try {
        ConfigCommands.parse(raw)
    } catch (_: IllegalArgumentException) {
        failCommand(translate("commandcontrol.admin.argument.invalid-scope"))
    }
    val scopeGiven = raw.split(' ').any { it == "--server" || it == "--category" || it == "--global" }
    return ActionArguments(parsed.words, parsed.scope, scopeGiven)
}

private fun usage(sender: CommandSender, usage: String): Nothing =
    failCommand(sender.translate("commandcontrol.admin.argument.usage", "usage" to "/surfcore commandcontrol $usage"))

private fun CommandSender.groupName(raw: String): String {
    val name = raw.lowercase()
    if (!CommandGroup.NAME_PATTERN.matches(name)) failCommand(translate("commandcontrol.admin.argument.invalid-name", "name" to raw))
    return name
}

private fun CommandSender.notInScope(name: String, scope: ConfigScope): Nothing =
    failCommand(translate("commandcontrol.admin.remove.not-in-scope", "name" to name, "scope" to scope.key))

private suspend fun CommandSender.storedGroup(scope: ConfigScope, name: String): CommandGroup? =
    CommandControlStore.service.allGroups().firstOrNull { it.scope == scope.key && it.name == name }

private suspend fun CommandSender.write(scope: ConfigScope, name: String, permission: String, commands: List<String>) {
    val group = try {
        CommandControlStore.service.setGroup(scope.key, name, permission, commands, this.name)
    } catch (e: IllegalArgumentException) {
        failCommand(translate("commandcontrol.admin.argument.invalid", "reason" to (e.message ?: "?")))
    }
    sendMessage(
        translate(
            "commandcontrol.admin.set.done",
            "name" to group.name,
            "scope" to group.scope,
            "commands" to commandList(group.commands),
        )
    )
}

private suspend fun CommandSender.sendList(scopeGiven: Boolean, scope: ConfigScope) {
    val groups: List<CommandGroup>
    val title: Component
    if (scopeGiven) {
        groups = CommandControlStore.service.allGroups().filter { it.scope == scope.key }.sortedBy { it.name }
        title = translate("commandcontrol.admin.list.title-scope", "scope" to scope.key)
    } else {
        CommandControlStore.reload()
        groups = CommandControlStore.groups
        title = translate("commandcontrol.admin.list.title-server", "server" to ConfigStore.identity.server)
    }

    if (!scopeGiven && !CommandControlStore.online) sendMessage(translate("commandcontrol.admin.list.offline"))
    if (groups.isEmpty()) {
        sendMessage(translate("commandcontrol.admin.list.empty"))
        return
    }
    val everybody = SurfTranslations.translator.raw("commandcontrol.admin.list.everybody", language())
    val lines = groups.joinToComponentNewLine(buildText { appendInfoPrefix() }) { group ->
        if (group.commands.isEmpty()) {
            translate("commandcontrol.admin.list.entry-disabled", "name" to group.name, "scope" to group.scope)
        } else {
            translate(
                "commandcontrol.admin.list.entry",
                "name" to group.name,
                "scope" to group.scope,
                "permission" to if (group.everybody) everybody else group.permission,
                "commands" to commandList(group.commands),
            )
        }
    }
    sendMessage(title.append(lines))
}

/** The commands as `/a, /b`, or `-` when there are none. */
private fun commandList(commands: List<String>): Component =
    if (commands.isEmpty()) Component.text("-", Colors.VARIABLE_VALUE)
    else commands.joinToComponent { Component.text("/$it", Colors.VARIABLE_VALUE) }
