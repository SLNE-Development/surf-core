package dev.slne.surf.core.api.server.event

import dev.slne.surf.api.core.event.SurfSyncEvent

/**
 * Base of the lifecycle events of a server or proxy of the network: [SurfServerStartEvent],
 * [SurfServerOnlineEvent] and [SurfServerStoppingEvent]. A handler for this type receives all of
 * them.
 *
 * Ordinary surf-api events: register with `SurfEventBus.registerListeners(listener)` and
 * `@SurfEventHandler`, unregister with `SurfEventBus.unregisterListeners(listener)`. surf-core
 * fires them on every server and proxy (the announced one included); plugins cannot fire them.
 * They are called on a Redis listener thread, never on a main/tick thread.
 *
 * Breaking change in 3.1: moved from `dev.slne.surf.core.api.event`, see
 * `docs/api-migration-3.1.md`.
 */
public sealed class SurfServerLifecycleEvent : SurfSyncEvent() {
    /** The name of the server or proxy (`serverName` in its `config.yml`). */
    public abstract val serverName: String
}

/** [serverName] is starting (its process was launched, or surf-core started loading on it). */
public class SurfServerStartEvent(override val serverName: String) : SurfServerLifecycleEvent()

/** [serverName] finished starting and accepts players. */
public class SurfServerOnlineEvent(override val serverName: String) : SurfServerLifecycleEvent()

/** [serverName] is shutting down. Not fired if it crashes. */
public class SurfServerStoppingEvent(override val serverName: String) : SurfServerLifecycleEvent()
