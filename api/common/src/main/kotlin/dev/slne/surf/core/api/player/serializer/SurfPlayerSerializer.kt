package dev.slne.surf.core.api.player.serializer

import dev.slne.surf.core.api.player.SurfPlayer
import java.util.*
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.descriptors.SerialDescriptor

/** A [SurfPlayer] is sent as its uuid string; everything else about the player is looked up. */
public object SurfPlayerSerializer : KSerializer<SurfPlayer> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("dev.slne.surf.core.SurfPlayer", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: SurfPlayer) {
        encoder.encodeString(value.uuid.toString())
    }

    override fun deserialize(decoder: Decoder): SurfPlayer = SurfPlayer(UUID.fromString(decoder.decodeString()))
}
