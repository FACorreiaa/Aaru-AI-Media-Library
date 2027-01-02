package app.aaru

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Where a link from outside comes in. It shows nothing: it hands the address to the app that is open already,
 * so that a link tapped in another app does not start a second one inside that app. The address is all it takes.
 */
class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java)
                .setData(intent.data)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }
}
