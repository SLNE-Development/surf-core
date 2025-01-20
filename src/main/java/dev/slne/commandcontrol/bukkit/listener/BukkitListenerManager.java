package dev.slne.commandcontrol.bukkit.listener;

import dev.slne.commandcontrol.bukkit.BukkitMain;
import dev.slne.commandcontrol.bukkit.listener.commandcontrol.CommandListener;
import dev.slne.commandcontrol.bukkit.listener.commandcontrol.CommandSuggestionListener;
import dev.slne.surf.surfapi.bukkit.api.nms.SurfBukkitNmsBridge;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

public class BukkitListenerManager {

  /**
   * Registers all plugin {@link org.bukkit.event.Listener}s
   */
  public void registerListeners() {
    register(new CommandListener());

    final SurfBukkitNmsBridge nmsBridge = SurfBukkitNmsBridge.Companion.getInstance();
    nmsBridge.registerServerboundPacketListener(CommandSuggestionListener.INSTANCE);
  }

  /**
   * Unregisters all {@link org.bukkit.event.Listener}s
   */
  public void unregisterListeners() {
    HandlerList.unregisterAll(BukkitMain.getInstance());

    final SurfBukkitNmsBridge nmsBridge = SurfBukkitNmsBridge.Companion.getInstance();
    nmsBridge.unregisterServerboundPacketListener(CommandSuggestionListener.INSTANCE);
  }

  private void register(Listener listener) {
    Bukkit.getPluginManager().registerEvents(listener, BukkitMain.getInstance());
  }

}
