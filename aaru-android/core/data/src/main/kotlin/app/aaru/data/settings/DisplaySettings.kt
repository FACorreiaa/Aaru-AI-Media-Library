package app.aaru.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.aaru.data.session.attempt
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarLook
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A screen that shows its titles as posters or, when asked to, as rows. */
public enum class RowsSetting { Library, Now }

/** How this device likes to see things. It says nothing about the user, so signing out keeps it. */
public interface DisplaySettings {
    /** Null until the user has chosen, which leaves it to the screen. */
    public fun showsRows(on: RowsSetting): Flow<Boolean?>

    public suspend fun setShowsRows(on: RowsSetting, rows: Boolean)

    /** The calendar as it was left. */
    public val calendar: Flow<CalendarLook>

    /** Changes come one at a time, each to what the one before it left. */
    public suspend fun setCalendar(change: (CalendarLook) -> CalendarLook)

    /** Whether Aaru's answers to spoken questions stay silent. */
    public val isMuted: Flow<Boolean>

    public suspend fun setMuted(muted: Boolean)
}

internal class StoredDisplaySettings(private val store: DataStore<Preferences>) : DisplaySettings {
    private val stored = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override fun showsRows(on: RowsSetting): Flow<Boolean?> = stored
        .map { it[on.key] }
        .distinctUntilChanged()

    override suspend fun setShowsRows(on: RowsSetting, rows: Boolean) {
        // Not remembered is not worth stopping for.
        attempt { store.edit { it[on.key] = rows } }
    }

    override val calendar: Flow<CalendarLook> = stored.map { it.look() }.distinctUntilChanged()

    override suspend fun setCalendar(change: (CalendarLook) -> CalendarLook) {
        attempt {
            store.edit {
                val look = change(it.look())
                it[VIEW] = look.view.name
                it[BY_CHANNEL] = look.byChannel
                it[HIDES_WATCHED] = look.filter.hidesWatched
                it[EPISODES] = look.filter.episodes.name
                it[KIND] = look.filter.kind.name
            }
        }
    }

    override val isMuted: Flow<Boolean> = stored.map { it[MUTED] ?: false }.distinctUntilChanged()

    override suspend fun setMuted(muted: Boolean) {
        attempt { store.edit { it[MUTED] = muted } }
    }

    /** What another version of the app stored, and this one does not know, is not chosen. */
    private fun Preferences.look(): CalendarLook = CalendarLook(
        view = named(VIEW, CalendarLook().view),
        filter = CalendarFilter(
            hidesWatched = this[HIDES_WATCHED] ?: false,
            episodes = named(EPISODES, CalendarFilter.Episodes.All),
            kind = named(KIND, CalendarFilter.Kind.All)
        ),
        byChannel = this[BY_CHANNEL] ?: false
    )

    private inline fun <reified T : Enum<T>> Preferences.named(key: Preferences.Key<String>, unset: T): T =
        enumValues<T>().find { it.name == this[key] } ?: unset

    private val RowsSetting.key
        get() = when (this) {
            RowsSetting.Library -> booleanPreferencesKey("library.rows")
            RowsSetting.Now -> booleanPreferencesKey("now.rows")
        }

    private companion object {
        val VIEW = stringPreferencesKey("calendar.view")
        val BY_CHANNEL = booleanPreferencesKey("calendar.by_channel")
        val HIDES_WATCHED = booleanPreferencesKey("calendar.hides_watched")
        val EPISODES = stringPreferencesKey("calendar.episodes")
        val KIND = stringPreferencesKey("calendar.kind")
        val MUTED = booleanPreferencesKey("assistant.muted")
    }
}
