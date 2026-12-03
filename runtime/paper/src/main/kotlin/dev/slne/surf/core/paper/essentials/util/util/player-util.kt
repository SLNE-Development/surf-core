package dev.slne.surf.core.paper.essentials.util.util

import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.bridges.SurfPaperNmsPlayerBridge
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.*
import kotlin.io.path.exists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kyori.adventure.nbt.*
import net.kyori.adventure.nbt.BinaryTagIO.Compression.GZIP
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.OfflinePlayer

/*
 * The player data files (`<uuid>.dat`) of players who are not on this server. Only change them for
 * players who are offline here: the server writes the file of an online player when they leave.
 */

private const val PLAYER_GAME_MODE_TAG = "playerGameType"

@OptIn(NmsUseWithCaution::class)
private fun playerFile(uuid: UUID): Path =
    SurfPaperNmsPlayerBridge.getPlayerDataDir().toPath().resolve("$uuid.dat")

/**
 * Stores [location] as the position of the offline player; returns `false` when the player has
 * no data on this server (never joined it).
 */
suspend fun OfflinePlayer.setOfflineLocation(location: Location): Boolean = withContext(Dispatchers.IO) {
    writeOfflineLocation(playerFile(uniqueId), location.x, location.y, location.z, location.yaw, location.pitch, location.world.uid)
}

/** Stores [gameMode] for the offline player; returns `false` when the player has no data on this server. */
suspend fun OfflinePlayer.setOfflineGameMode(gameMode: GameMode): Boolean = withContext(Dispatchers.IO) {
    writeOfflineGameMode(playerFile(uniqueId), gameMode.value)
}

/** The last location of the offline player, `null` without data or when its world is not loaded. */
suspend fun OfflinePlayer.getLatestLocation(): Location? = withContext(Dispatchers.IO) {
    val stored = readOfflineLocation(playerFile(uniqueId)) ?: return@withContext null
    val world = Bukkit.getWorld(stored.world) ?: return@withContext null
    Location(world, stored.x, stored.y, stored.z, stored.yaw, stored.pitch)
}

/** A position read from a player data file. */
internal data class StoredLocation(
    val world: UUID,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
)

internal fun writeOfflineLocation(file: Path, x: Double, y: Double, z: Double, yaw: Float, pitch: Float, world: UUID) =
    updatePlayerData(file) { builder ->
        builder.put(
            "Pos",
            ListBinaryTag.builder()
                .add(DoubleBinaryTag.doubleBinaryTag(x))
                .add(DoubleBinaryTag.doubleBinaryTag(y))
                .add(DoubleBinaryTag.doubleBinaryTag(z))
                .build()
        )
        builder.put(
            "Rotation",
            ListBinaryTag.builder()
                .add(FloatBinaryTag.floatBinaryTag(yaw))
                .add(FloatBinaryTag.floatBinaryTag(pitch))
                .build()
        )
        builder.putLong("WorldUUIDLeast", world.leastSignificantBits)
        builder.putLong("WorldUUIDMost", world.mostSignificantBits)
    }

internal fun writeOfflineGameMode(file: Path, gameMode: Int) =
    updatePlayerData(file) { it.put(PLAYER_GAME_MODE_TAG, IntBinaryTag.intBinaryTag(gameMode)) }

internal fun readOfflineLocation(file: Path): StoredLocation? {
    if (!file.exists()) return null
    val tag = readPlayerData(file)
    val pos = tag.getList("Pos")
    val rotation = tag.getList("Rotation")
    return StoredLocation(
        UUID(tag.getLong("WorldUUIDMost"), tag.getLong("WorldUUIDLeast")),
        pos.getDouble(0),
        pos.getDouble(1),
        pos.getDouble(2),
        rotation.getFloat(0),
        rotation.getFloat(1),
    )
}

private fun readPlayerData(file: Path): CompoundBinaryTag = try {
    BinaryTagIO.unlimitedReader().read(file, GZIP)
} catch (e: IOException) {
    throw IOException("Failed to read the player data file $file: ${e.message}", e)
}

/**
 * Changes the player data [file] with [change]: the new data is written to a temporary file next
 * to it that then replaces the file, so a crash never leaves a cut-off file (it is the only copy
 * of the player's inventory). Returns `false` when the file does not exist.
 */
private fun updatePlayerData(file: Path, change: (CompoundBinaryTag.Builder) -> Unit): Boolean {
    if (!file.exists()) return false

    val builder = CompoundBinaryTag.builder().put(readPlayerData(file))
    change(builder)

    val temporary = file.resolveSibling("${file.fileName}.surf-core.tmp")
    try {
        BinaryTagIO.writer().write(builder.build(), temporary, GZIP)
        try {
            Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, file, REPLACE_EXISTING)
        }
    } finally {
        Files.deleteIfExists(temporary)
    }
    return true
}
