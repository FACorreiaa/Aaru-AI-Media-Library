package app.aaru.design

import androidx.compose.foundation.layout.height
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.UUID

/** Opens the assistant's card over the screen; null while the server has the assistant off. */
public val LocalAskAaru: ProvidableCompositionLocal<((AskedFrom) -> Unit)?> = compositionLocalOf { null }

/** The owl in a screen's top bar (ASK-009), beside Search. Not there while there is nobody to ask. */
@Composable
public fun AskAaruButton(screen: String, title: UUID? = null) {
    val ask = LocalAskAaru.current ?: return
    val name = stringResource(R.string.ask_aaru)
    IconButton({ ask(AskedFrom(screen, title)) }, Modifier.semantics { contentDescription = name }) {
        Owl(
            Modifier
                .height(32.dp)
                .clearAndSetSemantics { }
        )
    }
}
