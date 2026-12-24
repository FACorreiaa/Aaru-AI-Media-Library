package app.aaru.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import app.aaru.data.session.attempt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A screen that shows its titles as posters or, when asked to, as rows. */
public enum class RowsSetting { Library, Now }

/** How this device likes to see things. It says nothing about the user, so signing out keeps it. */
public interface DisplaySettings {
    public fun showsRows(on: RowsSetting): Flow<Boolean>

    public suspend fun setShowsRows(on: RowsSetting, rows: Boolean)
}

internal class StoredDisplaySettings(private val store: DataStore<Preferences>) : DisplaySettings {
    override fun showsRows(on: RowsSetting): Flow<Boolean> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[on.key] ?: false }
        .distinctUntilChanged()

    override suspend fun setShowsRows(on: RowsSetting, rows: Boolean) {
        // Not remembered is not worth stopping for.
        attempt { store.edit { it[on.key] = rows } }
    }

    private val RowsSetting.key
        get() = when (this) {
            RowsSetting.Library -> booleanPreferencesKey("library.rows")
            RowsSetting.Now -> booleanPreferencesKey("now.rows")
        }
}
