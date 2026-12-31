package app.aaru.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.data.widgets.Widgets
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** What the system starts by name, and Hilt cannot give anything to, asks for here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetEntry {
    fun widgets(): Widgets
    fun updates(): WidgetUpdates
    fun clock(): Clock
}

internal val Context.widgetEntry: WidgetEntry
    get() = EntryPointAccessors.fromApplication(applicationContext, WidgetEntry::class.java)

/**
 * A widget drawn from the snapshot, as of now. It stays as it is until something in the snapshot changes
 * or [WidgetUpdates] says that the time has.
 */
internal abstract class AaruWidget : GlanceAppWidget() {
    // The size it has, not one of a few: how many rows fit also depends on the size of the text.
    override val sizeMode: SizeMode = SizeMode.Exact

    /** The pictures it could show, by where they are. */
    internal open fun pictures(snapshot: WidgetSnapshot): List<Picture> = emptyList()

    @Composable
    protected abstract fun Content(snapshot: WidgetSnapshot, now: ZonedDateTime, art: Artwork)

    @Composable
    internal fun Drawn(snapshot: WidgetSnapshot?, now: ZonedDateTime, art: Artwork = Artwork.None) = Paper {
        if (snapshot == null) SetUp() else Content(snapshot, now, art)
    }

    final override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry = context.widgetEntry
        val snapshots = entry.widgets().snapshots
        val first = snapshots.first()
        val pictures = Pictures(context)
        val kept = pictures.load(first?.let(::pictures).orEmpty())
        provideContent {
            val snapshot by snapshots.collectAsState(first)
            val turn by entry.updates().turns.collectAsState()
            val now = remember(snapshot, turn) { ZonedDateTime.now(entry.clock()) }
            val wanted = snapshot?.let(::pictures).orEmpty()
            val art by produceState(kept, wanted) { value = pictures.load(wanted) }
            Drawn(snapshot, now, art)
        }
    }
}
