package app.aaru.widgets

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.design.AaruRadius
import app.aaru.design.AaruSpace
import app.aaru.design.R as DesignR
import app.aaru.rules.AppLink
import java.time.ZonedDateTime

/** The albums being listened to, the last one touched first (WID-006). */
internal class ListeningWidget : AaruWidget() {
    override fun pictures(snapshot: WidgetSnapshot): List<Picture> =
        snapshot.listening.take(SLOTS).mapNotNull { it.cover }

    @Composable
    override fun Content(snapshot: WidgetSnapshot, now: ZonedDateTime, art: Artwork) {
        val context = LocalContext.current
        val albums = snapshot.listening
        when {
            albums.isEmpty() -> Column(GlanceModifier.fillMaxSize()) {
                Words(context.getString(R.string.widget_listening), Type.title, strong = true)
                Words(context.getString(R.string.widget_listening_empty), color = Tint.muted, lines = 3)
            }

            LocalSize.current.width < WIDE -> OneAlbum(albums.first(), art[albums.first().cover])

            else -> Albums(albums, art)
        }
    }

    internal companion object {
        const val SLOTS = 4

        /** Kept at one size, whatever size it is drawn at. */
        val LARGEST = 120.dp
    }
}

private val LibraryEntry.cover: Picture?
    get() = title.posterUrl?.let {
        Picture(it, DpSize(ListeningWidget.LARGEST, ListeningWidget.LARGEST))
    }

@Composable
private fun OneAlbum(album: LibraryEntry, art: Bitmap?) {
    val context = LocalContext.current
    val words = context.textScale * 36.dp
    val side = (LocalSize.current.height - 2 * AaruSpace.medium - words).coerceIn(24.dp, 72.dp)
    Column(GlanceModifier.fillMaxSize().clickable(open(context, AppLink.Title(album.id)))) {
        Row(GlanceModifier.fillMaxWidth()) {
            Art(art, DpSize(side, side), AaruRadius.row)
            Spacer(GlanceModifier.defaultWeight())
            Image(
                ImageProvider(DesignR.drawable.ic_kind_music),
                contentDescription = null,
                modifier = GlanceModifier.size(16.dp),
                colorFilter = ColorFilter.tint(Tint.accent)
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        Words(album.title.title, Type.title, strong = true)
        album.title.byline?.let { Words(it, color = Tint.muted) }
    }
}

@Composable
private fun Albums(albums: List<LibraryEntry>, art: Artwork) {
    val context = LocalContext.current
    val size = LocalSize.current
    val across = (size.width - 2 * AaruSpace.medium - (ListeningWidget.SLOTS - 1) * gap) / ListeningWidget.SLOTS
    val down = size.height - 2 * AaruSpace.medium - context.textScale * 54.dp
    // With large text the artist gives way to the cover.
    val artists = down >= 40.dp
    // Four of one size, however many there are.
    val side = minOf(
        across,
        if (artists) down else down + context.textScale * 15.dp
    ).coerceIn(24.dp, ListeningWidget.LARGEST)
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth()) {
            Words(
                context.getString(R.string.widget_listening),
                color = Tint.accent,
                strong = true,
                modifier = GlanceModifier.defaultWeight()
            )
            if (albums.size > ListeningWidget.SLOTS) {
                val count = context.resources.getQuantityString(R.plurals.widget_albums, albums.size, albums.size)
                Words(count, Type.small, Tint.muted)
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            albums.take(ListeningWidget.SLOTS).forEachIndexed { index, album ->
                if (index > 0) Spacer(GlanceModifier.width(gap))
                Album(album, art[album.cover], side, across, artists)
            }
        }
    }
}

private val gap: Dp = 10.dp

@Composable
private fun Album(album: LibraryEntry, art: Bitmap?, side: Dp, width: Dp, artist: Boolean) = Column(
    GlanceModifier.width(width).clickable(open(LocalContext.current, AppLink.Title(album.id)))
) {
    Art(art, DpSize(side, side), AaruRadius.row)
    Words(album.title.title, Type.small, strong = true, modifier = GlanceModifier.padding(top = 2.dp))
    if (artist) album.title.byline?.let { Words(it, Type.small, Tint.muted) }
}
