package app.aaru.feature.title

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.relations.Relations
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

/** What a title is related to, for its page. [title] is the title's id, not its library item's. */
@HiltViewModel(assistedFactory = RelatedViewModel.Factory::class)
internal class RelatedViewModel @AssistedInject constructor(@Assisted title: UUID, relations: Relations) :
    ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(title: UUID): RelatedViewModel
    }

    private val reader = GraphReader(relations, viewModelScope, Asked(GraphOf.Title(title)))

    val state: StateFlow<GraphState> = reader.state

    /** Also after a title it leads to was changed on its own page: the statuses here are the server's. */
    fun refresh() = reader.read()
}
