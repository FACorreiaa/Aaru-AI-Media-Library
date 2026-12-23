package app.aaru.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Reads a value this app does not know as [unknown], so one new kind on the server does not lose
 * the whole reply. Sending [unknown] back is a mistake, and fails. `MendGeneratedApi` puts it on
 * the generated enums.
 */
internal abstract class LenientEnumSerializer<T : Enum<T>>(
    name: String,
    private val entries: List<T>,
    private val unknown: T,
    private val text: (T) -> String
) : KSerializer<T> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("app.aaru.api.$name", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): T {
        val read = decoder.decodeString()
        return entries.firstOrNull { text(it) == read } ?: unknown
    }

    override fun serialize(encoder: Encoder, value: T) {
        if (value == unknown) throw SerializationException("$value is not a value the server gave")
        encoder.encodeString(text(value))
    }
}
