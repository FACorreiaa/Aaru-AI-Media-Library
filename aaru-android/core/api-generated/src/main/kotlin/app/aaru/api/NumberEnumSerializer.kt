package app.aaru.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Writes a choice of numbers as the number: the generator's own would send "50" in quotes, which the server
 * refuses. `MendGeneratedApi` puts it on the generated enums.
 */
internal abstract class NumberEnumSerializer<T : Enum<T>>(
    name: String,
    private val entries: List<T>,
    private val number: (T) -> Int
) : KSerializer<T> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("app.aaru.api.$name", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): T {
        val read = decoder.decodeInt()
        return entries.firstOrNull { number(it) == read }
            ?: throw SerializationException("$read is not one of ${entries.map(number)}")
    }

    override fun serialize(encoder: Encoder, value: T): Unit = encoder.encodeInt(number(value))
}
