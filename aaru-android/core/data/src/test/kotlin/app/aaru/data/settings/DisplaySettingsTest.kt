package app.aaru.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DisplaySettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `each screen remembers its own layout, and says when none was chosen`() = runTest {
        val file = File(folder.root, "display.preferences_pb")
        val settings = StoredDisplaySettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        assertNull(settings.showsRows(RowsSetting.Library).first())
        settings.setShowsRows(RowsSetting.Library, true)
        assertEquals(true, settings.showsRows(RowsSetting.Library).first())
        assertNull(settings.showsRows(RowsSetting.Now).first())
        settings.setShowsRows(RowsSetting.Library, false)
        assertEquals("chosen, not unset", false, settings.showsRows(RowsSetting.Library).first())
    }

    @Test
    fun `the calendar opens as it was left, and what it does not know is not chosen`() = runTest {
        val file = File(folder.root, "display.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        val settings = StoredDisplaySettings(store)
        assertEquals(CalendarLook(), settings.calendar.first())
        val filter = CalendarFilter(true, CalendarFilter.Episodes.Finales, CalendarFilter.Kind.Anime)
        settings.setCalendar { it.copy(view = CalendarView.Month) }
        settings.setCalendar { it.copy(filter = filter, byChannel = true) }
        assertEquals(CalendarLook(CalendarView.Month, filter, byChannel = true), settings.calendar.first())
        store.edit { it[stringPreferencesKey("calendar.view")] = "Year" }
        assertEquals(CalendarLook(CalendarView.Week, filter, byChannel = true), settings.calendar.first())
    }

    @Test
    fun `answers are read aloud until muted, and the phone remembers`() = runTest {
        val file = File(folder.root, "display.preferences_pb")
        val settings = StoredDisplaySettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        assertEquals(false, settings.isMuted.first())
        settings.setMuted(true)
        assertEquals(true, settings.isMuted.first())
    }
}
