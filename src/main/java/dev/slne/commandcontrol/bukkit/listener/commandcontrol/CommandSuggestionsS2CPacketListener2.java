package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import dev.slne.commandcontrol.bukkit.lightinjector.LightInjector;
import io.netty.channel.Channel;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class CommandSuggestionsS2CPacketListener2 extends LightInjector {
    /**
     * Initializes the injector and starts to listen to packets.
     * <p>
     * Note that, while it is possible to create more than one instance per plugin,
     * it's more efficient and recommended to just have only one.
     *
     * @param plugin The {@link Plugin} which is instantiating this injector.
     * @throws NullPointerException     If the provided {@code plugin} is {@code null}.
     * @throws IllegalStateException    When <b>not</b> called from the main thread.
     * @throws IllegalArgumentException If the provided {@code plugin} is not enabled.
     */
    public CommandSuggestionsS2CPacketListener2(@NotNull Plugin plugin) {
        super(plugin);
    }

    /**
     * Called asynchronously (i.e. not from main thread) when a packet is received from a {@link Player}.
     *
     * @param sender  The {@link Player} which sent the packet. May be {@code null} for early login packets.
     * @param channel The {@link Channel} of the player's connection.
     * @param packet  The packet received from player.
     * @return The packet to receive instead, or {@code null} if the packet should be cancelled.
     */
    @Override
    protected @Nullable Object onPacketReceiveAsync(@Nullable Player sender, @NotNull Channel channel, @NotNull Object packet) {
        if (packet instanceof ServerboundCommandSuggestionPacket suggestionPacket) {
            if (sender == null){
                return packet;
            }

            if (sender.hasPermission(BukkitApi.getConfigUtils().getBypassPermission())) return packet;
            String command = suggestionPacket.getCommand();
            if (command.startsWith("/") && !command.contains(" ")) { // check if suggestion is for root commands
                if (!BukkitApi.getConfigUtils().getAllowedCommands(sender).contains(command)) { // command isn´t allowed
                    return null;
                }
            }
        }
        return packet;
    }

    /**
     * Called asynchronously (i.e. not from main thread) when a packet is sent to a {@link Player}.
     *
     * @param receiver The {@link Player} which will receive the packet. May be {@code null} for early login packets.
     * @param channel  The {@link Channel} of the player's connection.
     * @param packet   The packet to send to the player.
     * @return The packet to send instead, or {@code null} if the packet should be cancelled.
     */
    @Override
    protected @Nullable Object onPacketSendAsync(@Nullable Player receiver, @NotNull Channel channel, @NotNull Object packet) {
        return packet;
    }
}
