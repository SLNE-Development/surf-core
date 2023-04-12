package dev.slne.commandcontrol.bukkit.listener.commandcontrol;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import dev.slne.commandcontrol.bukkit.instance.BukkitApi;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.TabCompleteEvent;

public class TabCompleteListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAsyncTabComplete(AsyncTabCompleteEvent event) {
        if (!event.isCommand()) return;
        var completions = event.completions();
        var allowed = BukkitApi.getConfigUtils().getAllowedCommands(event.getSender());

        for (AsyncTabCompleteEvent.Completion completion : completions) {
            if (allowed.contains(completion.suggestion())) continue;
            completions.remove(completion);
        }

        event.completions(completions);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTabComplete(TabCompleteEvent event){
        if (!event.isCommand()) return;
        var completions = event.getCompletions();
        var allowed = BukkitApi.getConfigUtils().getAllowedCommands(event.getSender());

        for (String completion : completions) {
            if (allowed.contains(completion)) continue;
            completions.remove(completion);
        }

        event.setCompletions(completions);
    }

}
