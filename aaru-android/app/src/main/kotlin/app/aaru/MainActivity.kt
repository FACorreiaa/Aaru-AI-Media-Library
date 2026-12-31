package app.aaru

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.session.SessionManager
import app.aaru.design.AaruTheme
import app.aaru.navigation.LinkInbox
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var session: SessionManager

    @Inject lateinit var firstRun: FirstRun

    @Inject lateinit var links: LinkInbox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Turning the device, or coming back from Recents, is not a second tap.
        if (savedInstanceState == null && !intent.isFromRecents) links.take(intent.dataString)
        setContent {
            AaruTheme {
                val state by session.state.collectAsStateWithLifecycle()
                AaruRoot(state, firstRun, links)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        links.take(intent.dataString)
    }

    private val Intent.isFromRecents get() = flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
}
