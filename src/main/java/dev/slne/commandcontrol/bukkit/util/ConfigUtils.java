package dev.slne.commandcontrol.bukkit.util;

import dev.slne.commandcontrol.bukkit.instance.BukkitInstance;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.permissions.Permission;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ConfigUtils {
    private String bypassPermission;
    private FileConfiguration config;
    public ConfigUtils(){
        config = BukkitInstance.getConfig();
        bypassPermission = Objects.requireNonNull(config.getString("bypass-permission"), "Bypass permission in config may not be null");
    }

    public void reload(){
        config = BukkitInstance.getConfig();
        bypassPermission = Objects.requireNonNull(config.getString("bypass-permission"), "Bypass permission in config may not be null");
    }

    public String getBypassPermission(){
        return bypassPermission;
    }

    public ConfigurationSection getSection(String section){
        return config.getConfigurationSection(section);
    }

    public ConfigurationSection getSection(@NotNull ConfigurationSection parent, String section){
        return parent.getConfigurationSection(section);
    }

    public Permission getSectionsPermission(@NotNull ConfigurationSection section){
        String permissionString = section.getString("permission");
        permissionString = permissionString == null ? "" : permissionString;

        return new Permission(permissionString);
    }

    public List<String> getSectionCommands(@NotNull ConfigurationSection section){
        return new ArrayList<>(section.getStringList("commands"));
    }

    public List<String> getAllowedCommands(CommandSender sender) {
        final var allowedCommands = new ArrayList<String>();
        final var parentSection = getSection("allowed-commands");

        if (allowSlashCommands()){
            for (String s : Bukkit.getCommandMap().getKnownCommands().keySet()) {
                if (s.startsWith("/")) allowedCommands.add(s);
            }
        }

        for (String key : parentSection.getKeys(false)) {
            final var section = getSection(parentSection, key);

            if (!testPermission(sender, getSectionsPermission(section))) continue;
            allowedCommands.addAll(getSectionCommands(section));
        }

        return allowedCommands.stream().map(String::toLowerCase).toList();
    }

    public boolean testPermission(CommandSender sender, Permission permission){
        return sender.hasPermission(permission);
    }

    public List<Permission> getAllPermissions(){
        final var allPermissions = new ArrayList<>(List.of(new Permission(getBypassPermission())));
        final var parentSection = getSection("allowed-commands");

        for (String key : parentSection.getKeys(false)) {
            allPermissions.add(getSectionsPermission(getSection(parentSection, key)));
        }

        return allPermissions;
    }

    public boolean allowSlashCommands(){
        return config.getBoolean("allow-slash-commands", false);
    }
}
