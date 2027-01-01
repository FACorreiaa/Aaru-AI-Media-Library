package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.aaru.api.generated.models.TitleTree
import app.aaru.api.generated.models.TreeBranchKind
import app.aaru.api.generated.models.TreeNode
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.design.isPhoneWindow
import app.aaru.rules.hit
import app.aaru.rules.people
import app.aaru.rules.person
import app.aaru.rules.showing
import java.util.UUID

/** The model of [title]'s tree, read again each time the page is come back to. */
@Composable
internal fun rememberTree(title: UUID?): TreeViewModel? {
    if (title == null) return null
    val model = hiltViewModel<TreeViewModel, TreeViewModel.Factory>(key = "tree $title") { it.create(title) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    return model
}

/** Its page in the library, or the catalog's. */
internal fun TitlePlaces.open(node: TreeNode) = node.libraryItemId?.let(onOpen) ?: onHit(node.hit)

/** "From here" (GRAPH-005): where the title leads, under Related. */
@Composable
internal fun TreePanel(tree: TitleTree, onOpen: (TreeNode) -> Unit, modifier: Modifier = Modifier) = Panel(modifier) {
    PanelTitle(stringResource(R.string.tree_title))
    Tree(tree, onOpen)
}

/** The same tree, once, over the page of a title a tap has just finished. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TreeSheet(name: String, tree: TitleTree, onOpen: (TreeNode) -> Unit, onClose: () -> Unit) =
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = AaruTheme.colors.paper
    ) {
        TreeSheetContent(name, tree, onOpen)
    }

@Composable
internal fun TreeSheetContent(
    name: String,
    tree: TitleTree,
    onOpen: (TreeNode) -> Unit,
    modifier: Modifier = Modifier
) = Column(
    modifier
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AaruSpace.xlarge)
        .padding(bottom = AaruSpace.large),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
) {
    SectionTitle(stringResource(R.string.tree_title))
    Muted(stringResource(R.string.tree_body, name))
    Tree(tree, onOpen, arrives = true)
}

/** The tree under the choice of whose titles to show (GRAPH-006), which only hides rows and reads nothing. */
@Composable
private fun Tree(tree: TitleTree, onOpen: (TreeNode) -> Unit, arrives: Boolean = false) {
    var chosen by rememberSaveable { mutableStateOf<TreeBranchKind?>(null) }
    val phone = isPhoneWindow()
    val people = tree.people(phone)
    val person = tree.person(chosen, phone)
    if (people.isNotEmpty()) {
        ChoiceStrip(
            people.map { Choice(it, stringResource(it?.let(::personWords) ?: R.string.tree_all)) },
            person,
            { chosen = it },
            stringResource(R.string.tree_whose),
            inset = 0.dp
        )
    }
    TreeCanvas(tree.showing(person), onOpen, arrives = arrives)
}
