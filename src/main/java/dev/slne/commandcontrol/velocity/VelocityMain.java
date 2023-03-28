package dev.slne.commandcontrol.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import dev.slne.commandcontrol.velocity.instance.VelocityApi;
import dev.slne.commandcontrol.velocity.instance.VelocityInstance;
import dev.slne.commandcontrol.velocity.util.TomlConfiguration;
import org.slf4j.Logger;

import java.nio.file.Path;

public class VelocityMain {

    private static VelocityMain instance;
    private static VelocityInstance velocityInstance;

    private final ProxyServer proxyServer;
    private final Logger logger;
    private final Path dataDirectory;
    private TomlConfiguration config;

    @Inject
    public VelocityMain(ProxyServer proxyServer, Logger logger, @DataDirectory Path dataDirectory) {
        VelocityMain.instance = this;

        this.proxyServer = proxyServer;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
        this.config = TomlConfiguration.load(dataDirectory);

        VelocityMain.velocityInstance = new VelocityInstance();
        VelocityApi.setInstance(velocityInstance);
        velocityInstance.onLoad();
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        velocityInstance.onEnable();
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        velocityInstance.onDisable();
    }

    /**
     * Returns the instance of the plugin
     * 
     * @return the instance of the plugin
     */
    public static VelocityMain getInstance() {
        return instance;
    }

    /**
     * Returns the core instance
     * 
     * @return the core instance
     */
    public static VelocityInstance getVelocityInstance() {
        return velocityInstance;
    }

    /**
     * Returns the data directory
     * 
     * @return the data directory
     */
    public Path getDataDirectory() {
        return dataDirectory;
    }

    /**
     * Returns the logger
     * 
     * @return the logger
     */
    @SuppressWarnings("unused")
    public Logger getLogger() {
        return logger;
    }

    /**
     * Returns the proxy server
     * 
     * @return the proxy server
     */
    public ProxyServer getProxyServer() {
        return proxyServer;
    }

    public TomlConfiguration getConfiguration() {
        return config;
    }

    public void setConfiguration(TomlConfiguration newConfig){
        this.config = newConfig;
    }

}
