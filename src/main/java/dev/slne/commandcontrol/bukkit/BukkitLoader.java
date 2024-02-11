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

        mavenResolver.addRepository(new RemoteRepository.Builder("papermc", "default", "https://repo.papermc.io/repository/maven-public/").build());
        mavenResolver.addRepository(new RemoteRepository.Builder("jitpack", "default", "https://jitpack.io").build());

        mavenResolver.addDependency(new Dependency(new DefaultArtifact("com.github.retrooper.packetevents:spigot:2.2.0"), null));

        classpathBuilder.addLibrary(mavenResolver);
    }

}
