package dev.slne.surf.core.api.server

import dev.slne.surf.core.api.SurfCoreApi
import org.jetbrains.annotations.ApiStatus

/**
 * A backend server (Paper or Minestom) running in the network. See [CommonSurfServer] for what is
 * a snapshot and what is live.
 */
@ApiStatus.NonExtendable
public interface SurfServer : CommonSurfServer {
    public companion object {
        @Deprecated("Use SurfCoreApi.currentServer()", ReplaceWith("SurfCoreApi.currentServer()", "dev.slne.surf.core.api.SurfCoreApi"))
        public fun current(): SurfServer = SurfCoreApi.currentServer()

        @Deprecated("Use SurfCoreApi.server(name)", ReplaceWith("SurfCoreApi.server(name)", "dev.slne.surf.core.api.SurfCoreApi"))
        public operator fun get(name: String): SurfServer? = SurfCoreApi.server(name)
    }
}
