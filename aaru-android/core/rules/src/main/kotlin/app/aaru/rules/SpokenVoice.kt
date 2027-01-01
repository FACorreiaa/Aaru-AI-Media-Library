package app.aaru.rules

import java.util.Locale

/** One voice of the device's speech service. [isOnDevice]: it is installed, and the words never leave the phone. */
public data class SpokenVoice(
    val name: String,
    val language: String,
    val region: String,
    val isOnDevice: Boolean,
    val quality: Int
) {
    public companion object {
        /**
         * The voice to read with: in the first of [languages] the device has one for, from [region] if it can be.
         * Null rather than one that sends the words away, which docs/privacy.md rules out.
         */
        public fun pick(voices: List<SpokenVoice>, languages: List<String>, region: String): SpokenVoice? = languages
            .firstNotNullOfOrNull { language ->
                voices
                    .filter { it.isOnDevice && language(it.language) == language(language) }
                    .maxWithOrNull(compareBy({ region(it.region) == region(region) }, { it.quality }))
            }

        // Some speech services say `eng` and `USA` where others say `en` and `US`.
        private fun language(code: String): String =
            runCatching { Locale.forLanguageTag(code).isO3Language }.getOrNull()?.ifEmpty { null } ?: code

        private fun region(code: String): String =
            runCatching { Locale.Builder().setRegion(code).build().isO3Country }.getOrNull()?.ifEmpty { null } ?: code
    }
}
