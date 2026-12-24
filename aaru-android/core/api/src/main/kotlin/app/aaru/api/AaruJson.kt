package app.aaru.api

import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.UUID
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual

/**
 * The one JSON reader for `/v1`. A field the app does not know is skipped, so
 * the server can add one without breaking an installed app.
 */
public val AaruJson: Json =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        serializersModule =
            SerializersModule {
                contextual(UuidSerializer)
                contextual(OffsetDateTimeSerializer)
                contextual(LocalDateSerializer)
                contextual(DecimalSerializer)
            }
    }

internal object UuidSerializer : KSerializer<UUID> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("UUID", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: UUID) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): UUID {
        val text = decoder.decodeString()
        return try {
            UUID.fromString(text)
        } catch (wrong: IllegalArgumentException) {
            throw SerializationException("not an id", wrong)
        }
    }
}

internal object OffsetDateTimeSerializer : KSerializer<OffsetDateTime> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("OffsetDateTime", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: OffsetDateTime) =
        encoder.encodeString(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(value))

    override fun deserialize(decoder: Decoder): OffsetDateTime {
        val text = decoder.decodeString()
        return try {
            OffsetDateTime.parse(text)
        } catch (wrong: DateTimeParseException) {
            // Unwrapped, it would pass by everything that handles an answer it cannot read.
            throw SerializationException("not a time", wrong)
        }
    }
}

/** A day with no time, "2026-12-24". */
internal object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalDate {
        val text = decoder.decodeString()
        return try {
            LocalDate.parse(text)
        } catch (wrong: DateTimeParseException) {
            throw SerializationException("not a day", wrong)
        }
    }
}

/** A rating or a percent: a JSON number, never text, and never through a Double that would round it. */
internal object DecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("BigDecimal", PrimitiveKind.DOUBLE)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: BigDecimal) =
        (encoder as JsonEncoder).encodeJsonElement(JsonUnquotedLiteral(value.toPlainString()))

    override fun deserialize(decoder: Decoder): BigDecimal {
        val number = (decoder as JsonDecoder).decodeJsonElement() as? JsonPrimitive
        return number?.takeUnless { it.isString }?.content?.toBigDecimalOrNull()
            ?: throw SerializationException("not a number")
    }
}
