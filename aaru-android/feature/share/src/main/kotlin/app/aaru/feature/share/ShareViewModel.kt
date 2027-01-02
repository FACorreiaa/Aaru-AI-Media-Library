package app.aaru.feature.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ShareKind
import app.aaru.api.generated.models.SharePreview
import app.aaru.api.generated.models.TitleDetail
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.links.LinkAnswer
import app.aaru.data.links.OpenedLinks
import app.aaru.data.sports.SportsHere
import app.aaru.rules.ShareAutoAdd
import app.aaru.rules.ShareLoadFailure
import app.aaru.rules.SiteLink
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What a share link shows.
 *
 * @property failed why there is nothing to show.
 * @property hasSports whether the match can be opened in Sports.
 * @property problem why the title was not added.
 */
internal data class ShareState(
    val signedIn: Boolean,
    val preview: SharePreview? = null,
    val failed: ShareLoadFailure? = null,
    val hasSports: Boolean = false,
    val adding: Boolean = false,
    val problem: CallResult.Failure? = null,
    val noBrowser: Boolean = false
)

@HiltViewModel(assistedFactory = ShareViewModel.Factory::class)
internal class ShareViewModel @AssistedInject constructor(
    @Assisted private val link: SiteLink.Share,
    @Assisted private val signedIn: Boolean,
    private val links: OpenedLinks,
    private val library: Library,
    private val sports: SportsHere
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(link: SiteLink.Share, signedIn: Boolean): ShareViewModel
    }

    private val held = MutableStateFlow(ShareState(signedIn))
    val state: StateFlow<ShareState> = held.asStateFlow()

    init {
        load()
    }

    fun load() {
        held.update { it.copy(failed = null) }
        viewModelScope.launch {
            when (val answer = links.share(link.code)) {
                is LinkAnswer.Found -> show(answer.value)

                is LinkAnswer.NotFound -> held.update {
                    it.copy(failed = ShareLoadFailure.after(answer.status, showingContent = it.preview != null))
                }
            }
        }
    }

    private suspend fun show(preview: SharePreview) {
        held.update { it.copy(preview = preview) }
        val adds = ShareAutoAdd.should(
            add = link.add,
            signedIn = signedIn,
            isTitle = preview.kind == ShareKind.title,
            unavailable = preview.unavailable,
            alreadyInLibrary = preview.libraryItemId != null
        )
        if (adds) add()
        if (signedIn && preview.sportEvent != null) {
            if (sports.setting.value == null) sports.look()
            held.update { it.copy(hasSports = sports.setting.value?.available == true) }
        }
    }

    /** To Plan to watch, as a tap anywhere else does. */
    fun add() {
        val title = held.value.preview?.title
        if (title == null || held.value.adding) return
        held.update { it.copy(adding = true, problem = null) }
        viewModelScope.launch {
            val answer = library.add(title.hit, LibraryStatus.wishlist)
            held.update {
                when (answer) {
                    is CallResult.Failure -> it.copy(adding = false, problem = answer)

                    is CallResult.Done -> it.copy(
                        adding = false,
                        preview = it.preview?.copy(libraryItemId = answer.value.id, status = answer.value.status)
                    )
                }
            }
        }
    }
}

private val TitleDetail.hit: CatalogHit get() = CatalogHit(type, title, isAnime, ids, year = year)
