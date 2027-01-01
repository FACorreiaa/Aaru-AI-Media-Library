package app.aaru.feature.discover

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.aaru.design.Segments
import app.aaru.rules.LibraryIndex
import java.util.UUID

/** What Music shows beside its albums. [concerts] is null where the server has none. */
internal class MusicViews(
    val selected: MusicView,
    val onSelect: (MusicView) -> Unit,
    val concerts: (@Composable () -> Unit)?,
    val listens: @Composable () -> Unit
)

internal enum class MusicView { Albums, Concerts, Listens }

/** [library] is what the user has, whose albums a listen opens with [onOpen]. */
@Composable
internal fun musicViews(toasts: SnackbarHostState, library: LibraryIndex, onOpen: (UUID) -> Unit): MusicViews {
    var view by rememberSaveable { mutableStateOf(MusicView.Albums) }
    val concerts = concertsView(toasts)
    return MusicViews(
        if (view == MusicView.Concerts && concerts == null) MusicView.Albums else view,
        { view = it },
        concerts
    ) { ListensRoute(library, onOpen) }
}

@Composable
internal fun MusicSwitch(views: MusicViews) = Segments(
    listOfNotNull(
        MusicView.Albums to stringResource(R.string.music_albums),
        (MusicView.Concerts to stringResource(R.string.music_concerts)).takeIf { views.concerts != null },
        MusicView.Listens to stringResource(R.string.music_listens)
    ),
    views.selected,
    views.onSelect,
    stringResource(R.string.music_view)
)
