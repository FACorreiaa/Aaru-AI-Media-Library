package app.aaru.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DisplaySettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `each screen remembers its own layout, posters first`() = runTest {
        val file = File(folder.root, "display.preferences_pb")
        val settings = StoredDisplaySettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        assertFalse(settings.showsRows(RowsSetting.Library).first())
        settings.setShowsRows(RowsSetting.Library, true)
        assertTrue(settings.showsRows(RowsSetting.Library).first())
        assertFalse(settings.showsRows(RowsSetting.Now).first())
    }
}
