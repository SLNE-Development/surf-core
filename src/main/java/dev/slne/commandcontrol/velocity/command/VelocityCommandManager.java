package dev.slne.commandcontrol.velocity.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.command.PlayerAvailableCommandsEvent;
import dev.slne.commandcontrol.core.instance.CoreApi;
import dev.slne.commandcontrol.velocity.VelocityMain;
import dev.slne.commandcontrol.velocity.listener.commandcontrol.CommandListener;
import dev.slne.commandcontrol.velocity.util.TomlConfiguration;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public class VelocityCommandManager {

    /**
     * Register a command
     *
     * @param commandName the command name
     * @param subCommand the main command
     * @param aliases the command aliases
     */
    public void registerCommand(String commandName, @NotNull Consumer<LiteralArgumentBuilder<CommandSource>> subCommand, String @NotNull ... aliases) {
        CommandManager commandManager = VelocityMain.getInstance().getProxyServer().getCommandManager();
        var fullCommand = LiteralArgumentBuilder.<CommandSource>literal(commandName);

        subCommand.accept(fullCommand);

        for (String alias : aliases) {
            var literalAlias = LiteralArgumentBuilder.<CommandSource>literal(alias);
            literalAlias.redirect(fullCommand.build());
        }

        commandManager.register(new BrigadierCommand(fullCommand));
    }

    /**
     * Register all commands
     */
    @SuppressWarnings("UnstableApiUsage")
    public void registerCommands() {
        registerCommand("commandhide", builder -> {
            builder.requires(source -> source.hasPermission(CoreApi.getReloadPermission()));
            builder.then(LiteralArgumentBuilder.<CommandSource>literal("reload")
                    .executes(context -> {
                        var instance = VelocityMain.getInstance();
                        var proxy = instance.getProxyServer();
                        var listeners = VelocityMain.getVelocityInstance().getListenerManager();

                        instance.setConfiguration(TomlConfiguration.load(instance.getDataDirectory()));

                        synchronized (context.getSource()){
                            listeners.unregisterListeners();
                            listeners.registerListeners();

                            proxy.getAllPlayers().forEach(player -> {
                                var commands = CommandListener.getRootCommandNode(player);
                                var update = new PlayerAvailableCommandsEvent(player, commands);

                                proxy.getEventManager().fireAndForget(update);
                            });
                        }

                        CommandListener.clearRootCommands();
                        return 1;
                    }));
        }, "hidecommand");
    }
}
