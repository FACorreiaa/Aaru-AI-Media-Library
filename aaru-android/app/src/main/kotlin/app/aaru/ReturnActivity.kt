package app.aaru

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import app.aaru.data.imports.TraktAccount
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Where the browser returns to after Trakt's sign-in. It shows nothing: it passes on how that went, and
 * brings the app forward as it was, which closes the browser's page over it. Any app can open this address,
 * so what it says is only ever a hint: whether Trakt is connected is read from the server.
 */
@AndroidEntryPoint
class ReturnActivity : ComponentActivity() {
    @Inject lateinit var trakt: TraktAccount

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trakt.returned(intent.data?.getQueryParameter("trakt"))
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }
}
