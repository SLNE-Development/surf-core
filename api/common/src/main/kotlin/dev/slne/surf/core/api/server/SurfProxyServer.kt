package dev.slne.surf.core.api.server

import dev.slne.surf.core.api.SurfCoreApi
import java.net.InetSocketAddress
import org.jetbrains.annotations.ApiStatus

/**
 * A proxy (Velocity) running in the network. See [CommonSurfServer] for what is a snapshot and
 * what is live; [players] are the players connected through this proxy.
 */
@ApiStatus.NonExtendable
public interface SurfProxyServer : CommonSurfServer {
    /** The address players connect to (used for transfers between proxies). */
    public val address: InetSocketAddress

    public companion object {
        @Deprecated("Use SurfCoreApi.currentProxy()", ReplaceWith("SurfCoreApi.currentProxy()", "dev.slne.surf.core.api.SurfCoreApi"))
        public fun current(): SurfProxyServer = SurfCoreApi.currentProxy()
    }
}
