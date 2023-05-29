package dev.slne.commandcontrol.bukkit;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;

@SuppressWarnings({"UnstableApiUsage", "unused"})
public class BukkitLoader implements PluginLoader {

    @Override
    public void classloader(PluginClasspathBuilder classpathBuilder) {
        MavenLibraryResolver mavenResolver = new MavenLibraryResolver();

        mavenResolver.addRepository(new RemoteRepository.Builder("central", "default", "https://repo1.maven.org/maven2/").build());
        mavenResolver.addRepository(new RemoteRepository.Builder("codemc-snapshots", "default", "https://repo.codemc.io/repository/maven-snapshots/").build());

        mavenResolver.addDependency(new Dependency(new DefaultArtifact("com.github.retrooper.packetevents:spigot:2.0.0-SNAPSHOT"), null));
        mavenResolver.addDependency(new Dependency(new DefaultArtifact("dev.jorel:commandapi-shade:8.8.0"), null));

        classpathBuilder.addLibrary(mavenResolver);
    }

}
