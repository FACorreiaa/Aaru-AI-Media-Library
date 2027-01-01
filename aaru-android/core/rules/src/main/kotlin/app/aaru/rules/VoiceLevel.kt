package app.aaru.rules

import kotlin.math.log10

/** How loud the microphone hears, from Android's loudest sample (0 to 32767) since the last look. */
public object VoiceLevel {
    private const val LOUDEST = 32_767f
    private const val DB_PER_TENFOLD = 20f

    /** [SilenceDetector] counts in the average, as the iPhone measures it, and a peak is about this much over it. */
    private const val PEAK_OVER_AVERAGE = 11f

    /** What [SilenceDetector] takes for no sound at all. Only a true zero is that, not a very quiet room. */
    private const val NOTHING = -160f
    private const val QUIETEST = -89f

    /** What the meter shows as nothing. */
    private const val METER_FLOOR = -50f

    /** In dBFS. */
    public fun power(amplitude: Int): Float = if (amplitude <= 0) {
        NOTHING
    } else {
        (DB_PER_TENFOLD * log10(amplitude / LOUDEST) - PEAK_OVER_AVERAGE).coerceAtLeast(QUIETEST)
    }

    /** From 0 to 1, for the meter. */
    public fun meter(power: Float): Float = ((power - METER_FLOOR) / -METER_FLOOR).coerceIn(0f, 1f)
}
