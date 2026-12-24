package app.aaru.feature.welcome

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Wordmark

/** The web landing's hero copy, then the pillars. [CopySize.Compact] is the same a step smaller. */
@Composable
internal fun Copy(size: CopySize, centred: Boolean) {
    val compact = size == CopySize.Compact
    val type = MaterialTheme.typography
    val align = if (centred) TextAlign.Center else TextAlign.Start
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) AaruSpace.medium else AaruSpace.xlarge),
        horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Wordmark(Modifier.height(if (compact) 28.dp else 34.dp))
        PrivacyPill()
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.welcome_headline))
                append("\n")
                withStyle(SpanStyle(AaruTheme.colors.accent)) { append(stringResource(R.string.welcome_headline_end)) }
            },
            modifier = Modifier.semantics { heading() },
            style = if (compact) type.headlineMedium else type.headlineLarge,
            fontWeight = FontWeight.Medium,
            color = AaruTheme.colors.ink,
            textAlign = align
        )
        Text(
            stringResource(R.string.welcome_body),
            style = if (compact) type.bodyLarge else type.titleLarge,
            fontWeight = FontWeight.Normal,
            color = AaruTheme.colors.muted,
            textAlign = align
        )
        Column(
            Modifier.fillMaxWidth().padding(top = AaruSpace.xsmall),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else AaruSpace.large)
        ) {
            Pillar(R.drawable.ic_layers, R.string.welcome_pillar_library)
            Pillar(R.drawable.ic_lock, R.string.welcome_pillar_private)
            Pillar(R.drawable.ic_import, R.string.welcome_pillar_import)
        }
    }
}

@Composable
private fun PrivacyPill() {
    val colors = AaruTheme.colors
    Row(
        Modifier
            .background(colors.surface.copy(alpha = 0.7f), CircleShape)
            .border(1.dp, colors.line, CircleShape)
            .padding(horizontal = AaruSpace.large, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).background(colors.accent, CircleShape))
        Text(
            stringResource(R.string.welcome_privacy),
            style = MaterialTheme.typography.labelLarge,
            color = colors.muted
        )
    }
}

@Composable
private fun Pillar(@DrawableRes icon: Int, @StringRes text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        Icon(painterResource(icon), contentDescription = null, tint = AaruTheme.colors.accent)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = AaruTheme.colors.ink)
    }
}
