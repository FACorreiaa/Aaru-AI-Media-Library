package app.aaru.feature.discover

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import app.aaru.api.generated.models.ConcertPerformer
import app.aaru.data.CallResult
import app.aaru.data.concerts.Concerts
import app.aaru.rules.ConcertArtist
import app.aaru.rules.searchable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The [performers] called [name], null while they are looked for. */
internal data class Picks(val name: String, val performers: List<ConcertPerformer>? = null)

/** Finds the one artist whose concerts to list (MUS-010), and tells [onArtist]: null is everybody's again. */
internal class ArtistSearch(
    private val concerts: Concerts,
    private val scope: CoroutineScope,
    private val onArtist: (ConcertArtist?) -> Unit
) {
    /** The artist's name. Only a submitted one is searched for: each search spends the provider's day. */
    val words = TextFieldState()

    private val held = MutableStateFlow<Picks?>(null)

    /** Who the submitted name may be, until one is picked. */
    val picks: StateFlow<Picks?> = held.asStateFlow()

    private var looking: Job? = null

    init {
        scope.launch {
            // The field starts empty, which is not somebody clearing it.
            snapshotFlow { words.text.isEmpty() }.drop(1).collect { if (it) choose(null) }
        }
    }

    /** Offers who the typed name may be. With nobody to offer, it lists every event with the name in it. */
    fun search() {
        val name = searchable(words.text.toString()) ?: return
        looking?.cancel()
        held.value = Picks(name)
        looking = scope.launch {
            val found = (concerts.performers(name) as? CallResult.Done)?.value.orEmpty()
            if (found.isEmpty()) pickAll(name) else held.value = Picks(name, found)
        }
    }

    fun pick(performer: ConcertPerformer) {
        words.setTextAndPlaceCursorAtEnd(performer.name)
        choose(ConcertArtist(performer.name, performer.id))
    }

    fun pickAll(name: String) = choose(ConcertArtist(name))

    private fun choose(artist: ConcertArtist?) {
        held.value = null
        onArtist(artist)
        looking?.cancel()
    }
}
