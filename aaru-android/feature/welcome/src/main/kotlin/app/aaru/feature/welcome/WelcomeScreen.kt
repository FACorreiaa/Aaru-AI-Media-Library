package app.aaru.feature.welcome

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.OutlineButton
import app.aaru.design.Owl

/** The signed-out landing screen (DESIGN.md §0): the iPhone's `WelcomeView`. */
@Composable
internal fun WelcomeScreen(
    endedByServer: Boolean,
    onContinueWithEmail: () -> Unit,
    onOpenPage: (url: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val actions = @Composable { Actions(endedByServer, onContinueWithEmail, onOpenPage) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(AaruTheme.colors.paper)
            .safeDrawingPadding()
    ) {
        when {
            maxWidth < WideWindow -> Phone(actions)
            maxHeight < TallWindow -> PhoneOnItsSide(actions)
            else -> Wide(actions)
        }
    }
}

/** A tablet: the owl beside the copy and the buttons. */
@Composable
private fun Wide(actions: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Row(
            Modifier.padding(AaruSpace.page),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.page),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f, fill = false).widthIn(max = 380.dp)) { Owl() }
            Column(
                Modifier.weight(1f, fill = false).widthIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.section)
            ) {
                Copy(CopySize.Regular, centred = false)
                actions()
            }
        }
    }
}

/** The owl and the buttons always in view, the copy scrolling beside them. */
@Composable
private fun PhoneOnItsSide(actions: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxSize().padding(horizontal = AaruSpace.xxlarge),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.section)
    ) {
        Column(
            Modifier.weight(1f).padding(vertical = AaruSpace.small),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Owl(Modifier.weight(1f))
            actions()
        }
        Box(Modifier.weight(1f)) {
            Box(Modifier.verticalScroll(scroll).padding(vertical = AaruSpace.large)) {
                Copy(CopySize.Compact, centred = false)
            }
            MoreBelow(scroll.canScrollForward, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * A phone: the owl over the copy, the buttons pinned to the bottom. Where the copy still runs on, the
 * page scrolls and a fade with a chevron over the buttons says so. At the largest text sizes the
 * buttons follow the copy instead, so no text ever sits under them.
 */
@Composable
private fun Phone(actions: @Composable () -> Unit) {
    val pinned = LocalDensity.current.fontScale < LARGEST_PINNED_TEXT
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val visible = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = AaruSpace.xxlarge)
                    .padding(top = AaruSpace.small, bottom = AaruSpace.large),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.section)
            ) {
                HeroStack(
                    available = visible - AaruSpace.small - AaruSpace.large,
                    spacing = AaruSpace.large,
                    owl = { Owl() },
                    copy = { Copy(it, centred = true) }
                )
                if (!pinned) actions()
            }
            MoreBelow(scroll.canScrollForward, Modifier.align(Alignment.BottomCenter))
        }
        if (pinned) {
            Box(
                Modifier
                    .padding(horizontal = AaruSpace.xxlarge)
                    .padding(top = AaruSpace.medium, bottom = AaruSpace.small)
            ) { actions() }
        }
    }
}

@Composable
private fun MoreBelow(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        val paper = AaruTheme.colors.paper
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(Brush.verticalGradient(listOf(paper.copy(alpha = 0f), paper))),
            contentAlignment = Alignment.BottomCenter
        ) {
            Icon(painterResource(R.drawable.ic_more_below), contentDescription = null, tint = AaruTheme.colors.muted)
        }
    }
}

/** Google and Apple join the email button with AND-011 and AND-013. */
@Composable
private fun Actions(endedByServer: Boolean, onContinueWithEmail: () -> Unit, onOpenPage: (String) -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (endedByServer) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
                Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = AaruTheme.colors.ink)
                Text(
                    stringResource(R.string.welcome_signed_out),
                    style = MaterialTheme.typography.bodyLarge,
                    color = AaruTheme.colors.ink
                )
            }
        }
        OutlineButton(stringResource(R.string.welcome_email), onContinueWithEmail)
        Row(verticalAlignment = Alignment.CenterVertically) {
            PageLink(R.string.welcome_terms) { onOpenPage("https://aaruapp.com/terms") }
            Text("·", color = AaruTheme.colors.muted)
            PageLink(R.string.welcome_privacy_policy) { onOpenPage("https://aaruapp.com/privacy") }
        }
    }
}

@Composable
private fun PageLink(@StringRes text: Int, onClick: () -> Unit) {
    TextButton(onClick) {
        Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = AaruTheme.colors.muted)
    }
}

private val WideWindow = 600.dp
private val TallWindow = 480.dp

/** Past this the buttons would leave the copy too little of a phone's height. */
private const val LARGEST_PINNED_TEXT = 1.5f

@PreviewLightDark
@Composable
private fun WelcomePreview() = AaruTheme { WelcomeScreen(endedByServer = false, {}, {}) }

@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun WelcomeEndedPreview() = AaruTheme { WelcomeScreen(endedByServer = true, {}, {}) }
