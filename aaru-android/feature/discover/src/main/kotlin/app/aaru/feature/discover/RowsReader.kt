package app.aaru.feature.discover

import app.aaru.api.generated.models.DiscoverRow
import app.aaru.data.CallResult
import app.aaru.data.discover.Discover
import app.aaru.rules.MediaKind
import app.aaru.rules.discoverOf
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** Some of Discover's [rows], null when none ever came. [problem]: why the last load did not. */
internal data class RowsState(
    val rows: List<DiscoverRow>? = null,
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null
)

/** Only the rows of one [kind]; null leaves them all. */
internal fun RowsState.of(kind: MediaKind?): RowsState =
    if (kind == null) this else copy(rows = rows?.let { discoverOf(it, kind) })

/** Reads the rows for one screen, which are the app's: Home, Discover and the kind pages show the same. */
internal class RowsReader @Inject constructor(private val discover: Discover) {
    private data class Reading(
        val now: Boolean = true,
        val came: Boolean = false,
        val problem: CallResult.Failure? = null
    )

    private val reading = MutableStateFlow(Reading())

    /** The rows that [choose] leaves. */
    fun of(choose: (List<DiscoverRow>) -> List<DiscoverRow>): Flow<RowsState> =
        combine(discover.rows, reading) { rows, reading ->
            RowsState(rows?.let(choose), reading.now, reading.problem)
        }

    /** The screen comes into view: they are read once, and again only after a failure. */
    suspend fun open() {
        if (!reading.value.came) refresh()
    }

    suspend fun refresh() {
        reading.value = reading.value.copy(now = true)
        val problem = discover.refresh() as? CallResult.Failure
        reading.value = Reading(now = false, came = problem == null, problem)
    }
}
