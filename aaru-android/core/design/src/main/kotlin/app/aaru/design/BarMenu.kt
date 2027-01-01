package app.aaru.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.aaru.rules.MediaKind

/** One line of a [BarMenu]. [count] is how many are there, where that is known. */
public data class BarChoice<T>(
    val value: T,
    val name: String,
    @param:DrawableRes val icon: Int,
    val count: Int? = null
)

/** A menu in a tab's [BarRow] that reads what is chosen. [label] says what the choice is of. */
@Composable
public fun <T> BarMenu(
    label: String,
    choices: List<BarChoice<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    val chosen = choices.firstOrNull { it.value == selected }?.name.orEmpty()
    Box(modifier) {
        CompactOutlineButton(
            { open = true },
            Modifier.semantics {
                contentDescription = label
                stateDescription = chosen
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AaruTheme.colors.ink),
            border = BorderStroke(1.dp, AaruTheme.colors.lineStrong),
            contentPadding = PaddingValues(start = AaruSpace.medium, end = AaruSpace.small)
        ) {
            Text(chosen, maxLines = 1)
            Icon(
                painterResource(R.drawable.ic_expand),
                contentDescription = null,
                Modifier
                    .padding(start = AaruSpace.xsmall)
                    .size(18.dp),
                tint = AaruTheme.colors.muted
            )
        }
        DropdownMenu(open, { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.name) },
                    onClick = {
                        open = false
                        onSelect(choice.value)
                    },
                    modifier = Modifier.semantics { this.selected = choice.value == selected },
                    leadingIcon = { Icon(painterResource(choice.icon), contentDescription = null) },
                    trailingIcon = when {
                        choice.value == selected -> {
                            { Icon(painterResource(R.drawable.ic_check), contentDescription = null) }
                        }

                        choice.count != null -> {
                            { Muted(numeral(choice.count)) }
                        }

                        else -> null
                    }
                )
            }
        }
    }
}

/**
 * What Library and Explore can be narrowed to, in one order everywhere. Sports is not a [MediaKind]: a match is
 * never a title.
 */
public enum class MediaChoice(public val kind: MediaKind?) {
    All(null),
    Show(MediaKind.Show),
    Film(MediaKind.Film),
    Anime(MediaKind.Anime),
    Sports(null),
    Book(MediaKind.Book),
    Manga(MediaKind.Manga),
    Music(MediaKind.Music);

    public companion object {
        public fun of(kind: MediaKind?): MediaChoice = entries.first { it != Sports && it.kind == kind }
    }
}

/** The one kind selector. Sports is there only with [hasSports]. */
@Composable
public fun KindMenu(
    selected: MediaChoice,
    onSelect: (MediaChoice) -> Unit,
    modifier: Modifier = Modifier,
    hasSports: Boolean = false
) {
    val choices = MediaChoice.entries
        .filter { it != MediaChoice.Sports || hasSports }
        .map { BarChoice(it, stringResource(it.words), it.kind?.icon ?: it.ownIcon) }
    BarMenu(stringResource(R.string.kind_menu), choices, selected, onSelect, modifier)
}

private val MediaChoice.words: Int
    get() = when (this) {
        MediaChoice.All -> R.string.kind_all_media
        MediaChoice.Show -> R.string.kind_tv
        MediaChoice.Sports -> R.string.kind_sports
        MediaChoice.Film -> R.string.kind_films
        MediaChoice.Anime -> R.string.kind_anime
        MediaChoice.Book -> R.string.kind_books
        MediaChoice.Manga -> R.string.kind_manga
        MediaChoice.Music -> R.string.kind_music
    }

private val MediaChoice.ownIcon: Int
    get() = if (this == MediaChoice.Sports) R.drawable.ic_sport else R.drawable.ic_grid
