package dev.slne.commandcontrol.velocity.listener.commandcontrol;

import com.mojang.brigadier.tree.RootCommandNode;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.command.PlayerAvailableCommandsEvent;
import com.velocitypowered.api.proxy.Player;
import dev.slne.commandcontrol.core.instance.CoreApi;
import dev.slne.commandcontrol.velocity.util.TomlConfiguration;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CommandListener {
    private final TomlConfiguration config;
    private final String BYPASS_PERMISSION;
    private static final Map<UUID, RootCommandNode<?>> UNMODIFIED_COMMANDS = new HashMap<>();
    public CommandListener(@NotNull TomlConfiguration configuration){
        this.config = configuration;
        this.BYPASS_PERMISSION = configuration.getBypassPermission();
    }

    @SuppressWarnings("UnstableApiUsage")
    @Subscribe(order = PostOrder.LAST)
    public void onVelocityCommandSend(@NotNull PlayerAvailableCommandsEvent event) {
        UNMODIFIED_COMMANDS.putIfAbsent(event.getPlayer().getUniqueId(), event.getRootNode());
        if (event.getPlayer().hasPermission(BYPASS_PERMISSION)) return;
        event.getRootNode().getChildren().removeIf(commandNode -> !getAllowedCommand(event.getPlayer()).contains(commandNode.getName()));
    }

    @Subscribe(order = PostOrder.LAST)
    public void onCommandExecute(@NotNull CommandExecuteEvent event){
        if (event.getCommandSource().hasPermission(BYPASS_PERMISSION)) return;
        var command = event.getCommand().trim();
        var label = CoreApi.getCommandLabel(command);

        if (!getAllowedCommand(event.getCommandSource()).contains(label)){
            event.setResult(CommandExecuteEvent.CommandResult.forwardToServer());
        }
    }

    private List<String> getAllowedCommand(CommandSource source){
        return config.getAllowedCommands(source);
    }

    public static RootCommandNode<?> getRootCommandNode(@NotNull Player player){
        return UNMODIFIED_COMMANDS.getOrDefault(player.getUniqueId(), new RootCommandNode<>());
    }
    public static void clearRootCommands(){
        UNMODIFIED_COMMANDS.clear();
    }
}
