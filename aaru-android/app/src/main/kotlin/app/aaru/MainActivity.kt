package app.aaru

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.session.SessionManager
import app.aaru.design.AaruTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var session: SessionManager

    @Inject lateinit var firstRun: FirstRun

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AaruTheme {
                val state by session.state.collectAsStateWithLifecycle()
                AaruRoot(state, firstRun)
            }
        }
    }
}
