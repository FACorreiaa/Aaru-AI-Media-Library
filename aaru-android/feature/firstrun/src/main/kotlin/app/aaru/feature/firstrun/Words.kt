package app.aaru.feature.firstrun

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.design.label
import app.aaru.rules.Onboarding.Kind

@Composable
internal fun problemWords(problem: Problem): String = when (problem) {
    Problem.Full -> stringResource(R.string.first_full, FirstRunState.MOST_PICKS)
    is Problem.NotFound -> pluralStringResource(R.plurals.first_not_found, problem.count, problem.count)
    is Problem.PicksNotSaved -> reasonWords(stringResource(R.string.first_picks_not_saved), problem.why)
    is Problem.FavoritesNotSaved -> reasonWords(stringResource(R.string.first_favorites_not_saved), problem.why)
    is Problem.AnswerNotSaved -> reasonWords(stringResource(R.string.first_answer_not_saved), problem.why)
}

/** "Films", and "Albums" where the library says Music. */
@get:StringRes
internal val Kind.label: Int get() = if (this == Kind.Album) R.string.first_albums else media.label

@get:StringRes
internal val Kind.heading: Int
    get() = when (this) {
        Kind.Film -> R.string.first_pick_film
        Kind.Show -> R.string.first_pick_show
        Kind.Anime -> R.string.first_pick_anime
        Kind.Manga -> R.string.first_pick_manga
        Kind.Book -> R.string.first_pick_book
        Kind.Album -> R.string.first_pick_album
    }

/** What the button says with nothing picked. */
@get:StringRes
internal val Kind.skip: Int
    get() = when (this) {
        Kind.Film -> R.string.first_skip_film
        Kind.Show -> R.string.first_skip_show
        Kind.Anime -> R.string.first_skip_anime
        Kind.Manga -> R.string.first_skip_manga
        Kind.Book -> R.string.first_skip_book
        Kind.Album -> R.string.first_skip_album
    }

@get:StringRes
internal val Kind.searchHint: Int
    get() = when (this) {
        Kind.Film, Kind.Show, Kind.Anime -> R.string.first_search
        Kind.Manga -> R.string.first_search_manga
        Kind.Book -> R.string.first_search_book
        Kind.Album -> R.string.first_search_album
    }
