package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import dev.slne.commandcontrol.bukkit.BukkitMain;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.bukkit.util.LightInjector;
import io.netty.channel.Channel;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class CommandSuggestionsS2CPacketListener extends LightInjector {
    /**
     * Initializes the injector and starts to listen to packets.
     * <p>
     * Note that, while it is possible to create more than one instance per plugin,
     * it's more efficient and recommended to just have only one.
     *
     * @throws NullPointerException     If the provided {@code plugin} is {@code null}.
     * @throws IllegalStateException    When <b>not</b> called from the main thread.
     * @throws IllegalArgumentException If the provided {@code plugin} is not enabled.
     */
    public CommandSuggestionsS2CPacketListener() {
        super(BukkitMain.getInstance());
    }

    @Override
    protected @Nullable Object onPacketReceiveAsync(@Nullable Player sender, @NotNull Channel channel, @NotNull Object packet) {
        if (packet instanceof ServerboundCommandSuggestionPacket suggestionPacket){
            final String command = suggestionPacket.getCommand();

            if (command.startsWith("/") && !command.contains(" ")){ // check if suggestion is for root commands
                if (!BukkitApi.getConfigUtils().getAllowedCommands(sender).contains(suggestionPacket.getCommand())){ // command isn´t allowed
                    return null;
                }
            }
        }

        return packet;
    }

    @Override
    protected @Nullable Object onPacketSendAsync(@Nullable Player receiver, @NotNull Channel channel, @NotNull Object packet) {
        return packet;
    }
}
