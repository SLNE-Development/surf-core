package dev.slne.surf.core.paper.essentials.util.util

import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.bridges.SurfPaperNmsPlayerBridge
import java.io.File
import java.io.IOException
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kyori.adventure.nbt.*
import net.kyori.adventure.nbt.BinaryTagIO.Compression.GZIP
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.OfflinePlayer

private const val PLAYER_DATA_FOLDER = "players/data"
private const val PLAYER_GAME_MODE_FILE = "playerGameType"

@OptIn(NmsUseWithCaution::class)
private fun getPlayerFile(uuid: UUID): File? {
    val playerFile = File(SurfPaperNmsPlayerBridge.getPlayerDataDir(), "$uuid.dat")
    if (playerFile.exists()) {
        return playerFile
    }
    return null
}

suspend fun OfflinePlayer.setOfflineLocation(location: Location) {
    this.uniqueId.setOfflineLocation(location)
}

suspend fun UUID.setOfflineLocation(location: Location) = withContext(Dispatchers.IO) {
    val dataFile: File = getPlayerFile(this@setOfflineLocation) ?: return@withContext
    val rawTag: CompoundBinaryTag
    try {
        rawTag = BinaryTagIO.unlimitedReader()
            .read(dataFile.toPath(), GZIP)
    } catch (e: IOException) {
        error("Failed to read player data file for UUID $this: ${e.message}")
    }

    val builder = CompoundBinaryTag.builder().put(rawTag)
    val posTag = ListBinaryTag.builder()
    val rotTag = ListBinaryTag.builder()

    posTag.add(DoubleBinaryTag.doubleBinaryTag(location.x))
    posTag.add(DoubleBinaryTag.doubleBinaryTag(location.y))
    posTag.add(DoubleBinaryTag.doubleBinaryTag(location.z))

    rotTag.add(FloatBinaryTag.floatBinaryTag(location.yaw))
    rotTag.add(FloatBinaryTag.floatBinaryTag(location.pitch))

    builder.put("Pos", posTag.build())
    builder.put("Rotation", rotTag.build())

    val worldUUIDLeast: Long = location.getWorld().uid.leastSignificantBits
    val worldUUIDMost: Long = location.getWorld().uid.mostSignificantBits

    builder.putLong("WorldUUIDLeast", worldUUIDLeast)
    builder.putLong("WorldUUIDMost", worldUUIDMost)

    BinaryTagIO.writer()
        .write(builder.build(), dataFile.toPath(), GZIP)
}

private suspend fun setGameModeInFile(gameMode: GameMode, dataFile: File) = withContext(
    Dispatchers.IO
) {
    val rawTag = BinaryTagIO.unlimitedReader().read(dataFile.toPath(), GZIP)
    val builder = CompoundBinaryTag.builder().put(rawTag)

    builder.put(PLAYER_GAME_MODE_FILE, IntBinaryTag.intBinaryTag(gameMode.value))

    BinaryTagIO.writer().write(builder.build(), dataFile.toPath(), GZIP)
}

suspend fun OfflinePlayer.setOfflineGameMode(gameMode: GameMode) {
    val playerFile = getPlayerFile(this.uniqueId) ?: return

    try {
        setGameModeInFile(gameMode, playerFile)
    } catch (e: IOException) {
        error("Failed to set game mode for offline player ${this.name}: ${e.message}")
    }
}

suspend fun OfflinePlayer.getLatestLocation() = withContext(Dispatchers.IO) {
    val dataFile = getPlayerFile(this@getLatestLocation.uniqueId) ?: return@withContext null
    val tag = BinaryTagIO.unlimitedReader().read(dataFile.toPath(), GZIP)

    val posTag = tag.getList("Pos")
    val rotTag = tag.getList("Rotation")

    val worldUUIDMost = tag.getLong("WorldUUIDMost")
    val worldUUIDLeast = tag.getLong("WorldUUIDLeast")

    val world = Bukkit.getWorld(UUID(worldUUIDMost, worldUUIDLeast)) ?: return@withContext null

    Location(
        world,
        posTag.getDouble(0),
        posTag.getDouble(1),
        posTag.getDouble(2),
        rotTag.getFloat(0),
        rotTag.getFloat(1)
    )
}