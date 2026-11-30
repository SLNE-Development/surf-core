package dev.slne.surf.errordummy;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/**
 * Knows nothing about surf-core. {@code /errordummy listener} fires an event whose listener throws,
 * {@code /errordummy task} schedules a task that throws, {@code /errordummy thread} lets a thread
 * die of an uncaught exception. Each message carries a marker the test looks for.
 */
public final class ErrorDummyPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(new DummyListener(), this);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String what = args.length == 0 ? "" : args[0];
        String marker = args.length > 1 ? args[1] : "none";
        switch (what) {
            case "listener" -> getServer().getPluginManager().callEvent(new DummyEvent(marker));
            case "task" -> getServer().getScheduler().runTask(this, () -> DummyTask.explode(marker));
            case "thread" -> new Thread(() -> DummyTask.explode(marker), "errordummy-thread").start();
            default -> {
                sender.sendMessage("/errordummy listener|task|thread <marker>");
                return true;
            }
        }
        sender.sendMessage("errordummy: triggered " + what + " " + marker);
        return true;
    }

    public static final class DummyEvent extends Event {
        private static final HandlerList HANDLERS = new HandlerList();
        private final String marker;

        DummyEvent(String marker) {
            this.marker = marker;
        }

        public String marker() {
            return marker;
        }

        @Override
        public @NotNull HandlerList getHandlers() {
            return HANDLERS;
        }

        public static HandlerList getHandlerList() {
            return HANDLERS;
        }
    }

    public static final class DummyListener implements Listener {
        @EventHandler
        public void onDummy(DummyEvent event) {
            throw new IllegalStateException("errordummy listener failure " + event.marker());
        }
    }

    static final class DummyTask {
        static void explode(String marker) {
            throw new IllegalArgumentException("errordummy task failure " + marker);
        }
    }
}
