package app.aaru.feature.title

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.TreeNode
import app.aaru.api.generated.models.TreePick
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.label
import app.aaru.rules.isLit
import app.aaru.rules.isRoot
import app.aaru.rules.kind
import app.aaru.rules.year
import app.aaru.shelf.CardName
import app.aaru.shelf.R as Shelf

/**
 * One title of the tree. The one on screen and a finished one are ringed in the accent, one in the library is in full
 * colour, and one that is not is dimmed and still opens. A star marks a person's best known.
 */
@Composable
internal fun TreeTile(node: TreeNode, onOpen: (TreeNode) -> Unit, modifier: Modifier = Modifier) {
    val kind = node.kind ?: return
    val colors = AaruTheme.colors
    val lit = node.isRoot || node.isLit
    val shape = MaterialTheme.shapes.small
    val says = spoken(node)
    val opens = stringResource(Shelf.string.library_open_title)
    Column(
        modifier
            .width(treeTileWidth())
            .clip(shape)
            // The title on screen has nowhere to lead.
            .then(if (node.isRoot) Modifier else Modifier.clickable(onClickLabel = opens) { onOpen(node) })
            .semantics(mergeDescendants = true) { contentDescription = says }
    ) {
        // A square cover stands at the foot of it, so every line meets its tile.
        Box(Modifier.aspectRatio(POSTER), contentAlignment = Alignment.BottomCenter) {
            val dimmed = !node.isRoot && node.status == null
            val ring = if (lit) {
                Modifier.border(
                    2.dp,
                    colors.accent,
                    shape
                )
            } else {
                Modifier.border(1.dp, colors.line, shape)
            }
            Poster(node.posterUrl, kind, ring.alpha(if (dimmed) AaruAlpha.half else 1f), shape)
            if (node.pick == TreePick.bestKnown) Star(Modifier.align(Alignment.TopStart))
        }
        Column(Modifier.clearAndSetSemantics { }.padding(top = AaruSpace.xsmall)) {
            CardName(
                node.ref.title.orEmpty(),
                lines = if (LocalDensity.current.fontScale >
                    LARGE_TEXT
                ) {
                    LARGE_LINES
                } else {
                    2
                }
            )
            val line = if (node.isRoot) node.status?.let { stringResource(it.label(kind)) } else node.year
            line?.let { Muted(it, small = true) }
        }
    }
}

@Composable
private fun Star(modifier: Modifier) = Icon(
    painterResource(Design.drawable.ic_star),
    contentDescription = null,
    modifier
        .padding(AaruSpace.xsmall)
        .background(AaruTheme.colors.ink, CircleShape)
        .padding(3.dp)
        .size(12.dp),
    tint = AaruTheme.colors.paper
)

/** "Dune, 2021, best known, Plan to watch". */
@Composable
private fun spoken(node: TreeNode): String = listOfNotNull(
    node.ref.title,
    node.year,
    if (node.pick == TreePick.bestKnown) stringResource(R.string.tree_best_known) else null,
    node.kind?.let { kind -> node.status?.let { stringResource(it.label(kind)) } }
        ?: stringResource(R.string.tree_not_yours),
    if (node.isRoot) stringResource(R.string.tree_this) else null
).joinToString()

/** It grows with the text, as far as a phone has room. */
@Composable
internal fun treeTileWidth(): Dp = TILE * LocalDensity.current.fontScale.coerceIn(1f, LARGE_TEXT)

private val TILE = 72.dp
private const val POSTER = 2f / 3f
private const val LARGE_TEXT = 1.5f
private const val LARGE_LINES = 4
