package dev.slne.surf.core.api.player.serializer

import dev.slne.surf.core.api.player.SurfPlayer
import java.util.*
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** A [SurfPlayer] is sent as its uuid string; everything else about the player is looked up. */
object SurfPlayerSerializer : KSerializer<SurfPlayer> {
    override val descriptor = PrimitiveSerialDescriptor("dev.slne.surf.core.SurfPlayer", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: SurfPlayer) {
        encoder.encodeString(value.uuid.toString())
    }

    override fun deserialize(decoder: Decoder): SurfPlayer = SurfPlayer(UUID.fromString(decoder.decodeString()))
}
