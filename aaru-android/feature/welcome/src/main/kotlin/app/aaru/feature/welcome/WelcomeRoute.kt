package app.aaru.feature.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Everything a signed-out device shows. [endedByServer]: the server refused the last session. */
@Composable
public fun WelcomeRoute(endedByServer: Boolean, modifier: Modifier = Modifier) {
    val model = hiltViewModel<EmailSignInViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    var showsEmail by rememberSaveable { mutableStateOf(false) }
    val browser = LocalUriHandler.current
    val close = {
        model.startOver()
        showsEmail = false
    }
    BackHandler(enabled = showsEmail, onBack = close)
    // Email comes up over Welcome and goes back down, as the iPhone's sheet does.
    AnimatedContent(
        targetState = showsEmail,
        modifier = modifier,
        transitionSpec = {
            if (targetState) {
                slideInVertically { it } togetherWith ExitTransition.KeepUntilTransitionsFinished
            } else {
                (EnterTransition.None togetherWith slideOutVertically { it }).apply { targetContentZIndex = -1f }
            }
        },
        label = "email"
    ) { email ->
        if (email) {
            EmailSignInScreen(
                state = state,
                onSendCode = model::sendCode,
                onSignIn = model::signIn,
                onStartOver = model::startOver,
                onCancel = close
            )
        } else {
            WelcomeScreen(
                endedByServer = endedByServer,
                onContinueWithEmail = { showsEmail = true },
                // A phone without a browser stays here.
                onOpenPage = { url -> runCatching { browser.openUri(url) } }
            )
        }
    }
}
