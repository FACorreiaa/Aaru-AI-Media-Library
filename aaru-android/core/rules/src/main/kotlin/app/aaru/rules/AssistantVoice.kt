package app.aaru.rules

import java.util.Locale

/**
 * Decides when a spoken question has ended, from the recorder's meter readings. Pure and
 * clock-free: the caller passes the time of each reading. Not safe to share between threads.
 */
public class SilenceDetector {
    public enum class Stop { Silence, NoSpeech, Cap }

    public var heardSpeech: Boolean = false
        private set
    private var floor: Float? = null
    private var peak: Float? = null

    /** When the current stretch of quiet began; null while someone is talking. */
    private var quietSince: Double? = null

    /** One meter reading in dBFS at [time] seconds since recording began. Null keeps recording. */
    public fun feed(power: Float, time: Double): Stop? {
        if (time >= CAP) return Stop.Cap
        listen(power, time)
        val quiet = quietSince
        return when {
            !heardSpeech -> Stop.NoSpeech.takeIf { time >= NO_SPEECH }
            quiet != null && time - quiet >= SILENCE -> Stop.Silence
            else -> null
        }
    }

    private fun listen(power: Float, time: Double) {
        if (isSpeech(power)) {
            heardSpeech = true
            quietSince = null
        } else if (heardSpeech && quietSince == null) {
            quietSince = time
        }
    }

    private fun isSpeech(power: Float): Boolean {
        if (power <= DIGITAL_SILENCE) return false
        val low = minOf(floor ?: power, power).also { floor = it }
        val high = maxOf(peak ?: power, power).also { peak = it }
        val varied = high - low >= MARGIN
        return power >= low + MARGIN || (!varied && power >= LOUD)
    }

    /** Every tunable in one place, the same values as the Apple app's. */
    private companion object {
        /** Quiet after speech that ends the recording, in seconds. */
        const val SILENCE = 1.5

        /** Recording that ends with no speech heard, nothing uploaded. */
        const val NO_SPEECH = 8.0

        /** Longest recording (the server refuses more than 60 s). */
        const val CAP = 60.0

        /** dB over the floor that counts as speech. */
        const val MARGIN = 10f

        /** Until the level has varied by [MARGIN], a reading this loud counts as speech. */
        const val LOUD = -30f

        /** Readings at or below this are digital silence and never set the floor. */
        const val DIGITAL_SILENCE = -90f
    }
}

/** Turns a Chat turn's markdown into text a voice can read. */
public object SpokenText {
    // Spelled out, not `\\w`: that is ASCII only on the JVM and all of Unicode on Android.
    private const val WORD = "\\p{L}\\p{N}_"

    private val steps = listOf(
        Regex("""\[([^\]\n]+)]\([^)\s]*\)""") to "$1",
        Regex("""https?://\S+""") to "",
        Regex("""(?m)^[ \t]*#{1,6}[ \t]+""") to "",
        Regex("""(?m)^[ \t]*[-*+][ \t]+""") to "",
        Regex("""\*\*(?=\S)(.+?)(?<=\S)\*\*""") to "$1",
        Regex("""(?<![$WORD*])\*(?=[^\s*])(.+?)(?<=[^\s*])\*(?![$WORD*])""") to "$1",
        Regex("""(?<![$WORD])_(?=[^\s_])(.+?)(?<=[^\s_])_(?![$WORD])""") to "$1",
        Regex("""`([^`\n]*)`""") to "$1",
        Regex("""[ \t]{2,}""") to " ",
        Regex("""(?m)[ \t]+$""") to ""
    )

    public fun plain(markdown: String): String =
        steps.fold(markdown) { text, (pattern, replacement) -> pattern.replace(text, replacement) }.trim()

    /** A voice takes [most] characters at a time: cut at the end of a line, a sentence or a word if there is one. */
    public fun parts(text: String, most: Int): List<String> = buildList {
        var left = text.trim()
        while (left.length > most) {
            val head = left.take(most)
            val end = ends.map { head.lastIndexOf(it) + 1 }.firstOrNull { it > most / 2 } ?: most
            add(left.take(end).trim())
            left = left.drop(end).trim()
        }
        if (left.isNotEmpty()) add(left)
    }

    private val ends = listOf("\n", ". ", "。", " ")
}

/** Reads the language Whisper reports (a code, or an English name) as a two or three letter code. */
public object SpeechLanguage {
    // The JDK lists two-letter codes only, and three of them twice: the retired spelling too.
    private val codes: Set<String> =
        Locale.getISOLanguages().toSet() - setOf("iw", "in", "ji") + setOf("haw", "yue")

    public fun code(whisper: String): String? {
        val value = whisper.trim().lowercase(Locale.ROOT)
        val head = value.takeWhile { it != '-' && it != '_' }
        return when {
            value.isEmpty() -> null

            head in codes -> head

            else -> codes.sorted().firstOrNull {
                Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT) == value
            }
        }
    }
}
