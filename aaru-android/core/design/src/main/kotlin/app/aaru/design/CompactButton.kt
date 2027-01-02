package app.aaru.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A button as wide as its words. Material draws these as capsules whatever the theme's shapes say. */
@Composable
public fun CompactButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
): Unit = Button(
    onClick,
    modifier,
    enabled,
    shape = MaterialTheme.shapes.medium,
    colors = colors,
    contentPadding = contentPadding,
    content = content
)

/** The same, outlined: the other thing to do. */
@Composable
public fun CompactOutlineButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
): Unit = OutlinedButton(
    onClick,
    modifier,
    enabled,
    shape = MaterialTheme.shapes.medium,
    colors = colors,
    border = border,
    contentPadding = contentPadding,
    content = content
)
