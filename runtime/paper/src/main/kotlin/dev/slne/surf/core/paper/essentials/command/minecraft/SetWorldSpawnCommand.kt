package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.arguments.LocationType
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import dev.jorel.commandapi.wrappers.Rotation
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.plugin
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World

/**
 * `/setworldspawn [<pos> [<rotation>]]` after the vanilla 26.3 tree, for any source. Without
 * `<rotation>` the spawn looks the way the source looks. Addition: `<pos> <world>`.
 */
fun setWorldSpawnCommand() = commandTree("setworldspawn") {
    withPermission(CorePermissions.Essentials.SET_WORLD_SPAWN_COMMAND)
    nativeExecutor { sender, _ ->
        setWorldSpawn(sender, sender.world, sender.location.toBlockLocation(), null)
    }

    locationArgument("pos", LocationType.BLOCK_POSITION) {
        nativeExecutor { sender, args ->
            setWorldSpawn(sender, sender.world, args["pos"] as Location, null)
        }

        rotationArgument("rotation") {
            nativeExecutor { sender, args ->
                setWorldSpawn(sender, sender.world, args["pos"] as Location, args["rotation"] as Rotation)
            }
        }

        worldArgument("world") {
            nativeExecutor { sender, args ->
                setWorldSpawn(sender, args["world"] as World, args["pos"] as Location, null)
            }
        }
    }
}

private fun setWorldSpawn(sender: NativeProxyCommandSender, world: World, pos: Location, rotation: Rotation?) {
    if (!isInVanillaSpawnableBounds(pos.x, pos.y, pos.z)) {
        failCommand(sender.translate("essentials.setworldspawn.invalid-position"))
    }

    val source = sender.location
    val yaw = wrapTeleportDegrees(rotation?.yaw ?: source.yaw)
    val pitch = (rotation?.pitch ?: source.pitch).coerceIn(-90.0f, 90.0f)
    val spawn = Location(world, pos.blockX.toDouble(), pos.blockY.toDouble(), pos.blockZ.toDouble(), yaw, pitch)

    Bukkit.getGlobalRegionScheduler().execute(plugin) {
        world.spawnLocation = spawn
    }

    sender.sendTranslated("essentials.setworldspawn.success", "world" to world.name)
}
