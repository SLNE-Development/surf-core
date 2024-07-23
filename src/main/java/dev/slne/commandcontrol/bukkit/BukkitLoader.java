package dev.slne.commandcontrol.bukkit;

import com.google.gson.Gson;
import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.jetbrains.annotations.NotNull;

@SuppressWarnings({"UnstableApiUsage", "unused"})
public class BukkitLoader implements PluginLoader {

  /**
   * The resolver variable is an instance of the MavenLibraryResolver class. It is used to resolve
   * dependencies and add them to the classpath for the BukkitLoader class. The resolver is
   * initialized with the default constructor.
   */
  private final MavenLibraryResolver resolver = new MavenLibraryResolver();

  private ComponentLogger logger;

  @Override
  public void classloader(@NotNull PluginClasspathBuilder pluginClasspathBuilder) {
    this.logger = pluginClasspathBuilder.getContext().getLogger();

    final PluginLibraries libraries = loadFromFile();
    libraries.asRepositories().forEach(resolver::addRepository);
    libraries.asDependencies().forEach(resolver::addDependency);

    pluginClasspathBuilder.addLibrary(resolver);
  }

  /**
   * Adds a repository URL to the MavenLibraryResolver.
   *
   * @param id  The ID of the repository.
   * @param url The URL of the repository.
   */
  private void addRepo(@NotNull String id, @NotNull String url) {
    resolver.addRepository(new RemoteRepository.Builder(id, "default", url).build());
  }

  /**
   * Adds a dependency to the resolver.
   *
   * @param group    The group ID of the dependency.
   * @param artifact The artifact ID of the dependency.
   * @param version  The version of the dependency.
   */
  private void addDependency(@NotNull String group, @NotNull String artifact,
      @NotNull String version) {
    resolver.addDependency(
        new Dependency(new DefaultArtifact("%s:%s:%s".formatted(group, artifact, version)), null));
  }

  /**
   * Loads the plugin libraries from the paper-libraries.json file.
   *
   * @return The plugin libraries.
   */
  private PluginLibraries loadFromFile() {
    try (final InputStream inputStream = getClass().getResourceAsStream("/paper-libraries.json")) {
      if (inputStream != null) {
        return new Gson().fromJson(new InputStreamReader(inputStream, StandardCharsets.UTF_8),
            PluginLibraries.class);
      } else {
        logger.warn(Component.text("Failed to load paper-libraries.json", NamedTextColor.YELLOW));
        return new PluginLibraries(Map.of(), List.of());
      }
    } catch (IOException exception) {
      throw new RuntimeException("Failed to load paper-libraries.json", exception);
    }
  }

  /**
   * The PluginLibraries class is a private record class. It is used to store the plugin libraries
   * loaded from the paper-libraries.json file.
   */
  private record PluginLibraries(Map<String, String> repositories, List<String> dependencies) {

    /**
     * Converts the plugin libraries to a stream of dependencies.
     *
     * @return The stream of dependencies.
     */
    private Stream<Dependency> asDependencies() {
      return dependencies.stream()
          .map(dependency -> new Dependency(new DefaultArtifact(dependency), null));
    }

    /**
     * Converts the plugin libraries to a stream of repositories.
     *
     * @return The stream of repositories.
     */
    private Stream<RemoteRepository> asRepositories() {
      return repositories.entrySet().stream()
          .map(entry -> new RemoteRepository.Builder(entry.getKey(), "default",
              entry.getValue()).build());
    }
  }


}
