package dev.slne.surf.core.api.bitmap.head

import kotlinx.serialization.json.Json
import net.kyori.adventure.text.format.TextColor

public typealias HeadArray = Array<Array<TextColor?>>

public const val HEAD_OFFSET_X: Int = 8
public const val HEAD_OFFSET_Y: Int = 8
public const val SECOND_HEAD_OFFSET_X: Int = 40
public const val SECOND_HEAD_OFFSET_Y: Int = 8
public const val HEAD_SIZE: Int = 8

public data class HeadResponse(
    val firstLayer: HeadArray,
    val secondLayer: HeadArray
)

public val headJson: Json = Json {
    ignoreUnknownKeys = true
}