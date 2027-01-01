package app.aaru.feature.sports

import app.aaru.data.CallResult

/**
 * @property saved the country whose channels come first, by its code.
 * @property saving the one being saved, an empty one while [saved] is removed.
 */
internal data class CountryState(
    val saved: String? = null,
    val saving: String? = null,
    val problem: CallResult.Failure? = null
)
