package app.phonelimit.data

import app.phonelimit.core.Persisted
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual

/** 저장값과 JSON 문자열 사이의 변환. */
object PersistedJson {
    private val json = Json {
        serializersModule = SerializersModule {
            contextual(IsoSerializer("Instant", Instant::parse))
            contextual(IsoSerializer("Duration", Duration::parse))
            contextual(IsoSerializer("LocalDate", LocalDate::parse))
        }
    }

    fun encode(p: Persisted): String = json.encodeToString(Persisted.serializer(), p)

    /** 저장된 적이 없거나 해석할 수 없으면 초기 상태를 돌려준다. */
    fun decode(s: String?): Persisted {
        if (s == null) return Persisted()
        return try {
            json.decodeFromString(Persisted.serializer(), s)
        } catch (_: SerializationException) {
            Persisted()
        }
    }

    /** `java.time` 값을 ISO-8601 문자열로 옮긴다. */
    private class IsoSerializer<T : Any>(name: String, private val parse: (String) -> T) : KSerializer<T> {
        override val descriptor = PrimitiveSerialDescriptor("app.phonelimit.$name", PrimitiveKind.STRING)

        override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.toString())

        override fun deserialize(decoder: Decoder): T {
            val text = decoder.decodeString()
            return try {
                parse(text)
            } catch (e: DateTimeException) {
                throw SerializationException("해석할 수 없는 값: $text", e)
            }
        }
    }
}
