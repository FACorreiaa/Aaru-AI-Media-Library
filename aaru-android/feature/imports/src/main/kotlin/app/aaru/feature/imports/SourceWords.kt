package app.aaru.feature.imports

import androidx.annotation.StringRes
import app.aaru.rules.ImportGroup
import app.aaru.rules.ImportSource
import app.aaru.shelf.R as Shelf

@get:StringRes
internal val ImportGroup.title: Int
    get() = when (this) {
        ImportGroup.Screen -> R.string.import_group_screen
        ImportGroup.Books -> R.string.import_group_books
        ImportGroup.AnimeAndManga -> R.string.import_group_anime
        ImportGroup.AnythingElse -> R.string.import_group_anything
        ImportGroup.Music -> R.string.import_group_music
    }

private class SourceWords(@param:StringRes val title: Int, @param:StringRes val hint: Int)

private val ImportSource.words: SourceWords
    get() = when (this) {
        ImportSource.Stremio -> SourceWords(Shelf.string.import_source_stremio_history, R.string.import_hint_stremio)

        ImportSource.Imdb -> SourceWords(Shelf.string.import_source_imdb, R.string.import_hint_imdb)

        ImportSource.Letterboxd -> SourceWords(Shelf.string.import_source_letterboxd, R.string.import_hint_letterboxd)

        ImportSource.Cat -> SourceWords(Shelf.string.import_source_cat, R.string.import_hint_cat)

        ImportSource.Netflix -> SourceWords(Shelf.string.import_source_netflix, R.string.import_hint_netflix)

        ImportSource.TvTime -> SourceWords(Shelf.string.import_source_tvtime, R.string.import_hint_tvtime)

        ImportSource.Goodreads -> SourceWords(Shelf.string.import_source_goodreads, R.string.import_hint_goodreads)

        ImportSource.Kindle -> SourceWords(Shelf.string.import_source_kindle, R.string.import_hint_kindle)

        ImportSource.MyAnimeList -> SourceWords(Shelf.string.import_source_mal, R.string.import_hint_mal)

        ImportSource.AniList -> SourceWords(Shelf.string.import_source_anilist, R.string.import_hint_anilist)

        ImportSource.AnyCsv -> SourceWords(Shelf.string.import_source_any, R.string.import_hint_any)

        ImportSource.LastFm -> SourceWords(Shelf.string.import_source_lastfm, R.string.import_hint_lastfm)

        ImportSource.ListenBrainz ->
            SourceWords(Shelf.string.import_source_listenbrainz, R.string.import_hint_listenbrainz)

        ImportSource.Spotify -> SourceWords(Shelf.string.import_source_spotify, R.string.import_hint_spotify)

        ImportSource.YouTube -> SourceWords(Shelf.string.import_source_youtube, R.string.import_hint_youtube)
    }

@get:StringRes
internal val ImportSource.title: Int get() = words.title

/** Where the file is found, or what the account has to allow. */
@get:StringRes
internal val ImportSource.hint: Int get() = words.hint

/** What has to be so for a username to be enough. */
@get:StringRes
internal val ImportSource.usernameNote: Int
    get() = when (this) {
        ImportSource.LastFm -> R.string.import_username_lastfm
        ImportSource.ListenBrainz -> R.string.import_username_listenbrainz
        else -> R.string.import_username_anilist
    }
