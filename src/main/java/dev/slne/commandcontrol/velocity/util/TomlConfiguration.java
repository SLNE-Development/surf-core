package dev.slne.commandcontrol.velocity.util;

import com.moandjiezana.toml.Toml;
import com.velocitypowered.api.command.CommandSource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

public class TomlConfiguration {
    private final Toml config;
    private final String bypassPermission;

    public TomlConfiguration(@NotNull Toml config){
        this.config = config;
        this.bypassPermission = config.getString("bypass-permission", "surf.commandhide.bypass");
    }

    public static @Nullable TomlConfiguration load(Path dataDirectory) {
        var path = createConfig(dataDirectory);
        if (path != null) {
            File file = path.toFile();
            var config = new Toml().read(file);
            return new TomlConfiguration(config);
        }
        return null;
    }

    private static @Nullable Path createConfig(Path dataDirectory){
        try {
            if (Files.notExists(dataDirectory)){
                Files.createDirectory(dataDirectory);
            }
            var path = dataDirectory.resolve("config.toml");
            if (Files.notExists(path)){
                try (var stream = TomlConfiguration.class.getResourceAsStream("/config.toml")) {
                    Files.copy(Objects.requireNonNull(stream), path);
                }
            }
            return path;
        } catch(Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public synchronized List<String> getAllowedCommands(@NotNull CommandSource source){
        List<String> allowedCommands = new ArrayList<>();

        for (String key : config.entrySet().stream().map(Map.Entry::getKey).toList()) {
            if (key.equalsIgnoreCase("bypass-permission")) continue;
            Toml table = config.getTable(key);

            if (testPermission(source).negate().test(table.getString("permission", ""))) continue;
            allowedCommands.addAll(table.getList("commands", new ArrayList<>()));
        }

        return allowedCommands;
    }


    public Predicate<String> testPermission(@NotNull CommandSource source){
        return permission -> source.hasPermission(permission) || source.hasPermission(bypassPermission);
    }

    public String getBypassPermission(){
        return bypassPermission;
    }
}
