package app.aaru.data.concerts

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import app.aaru.rules.ConcertPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Where the user is, when they say to look from there. */
public interface Whereabouts {
    /** Asks the device once, roughly, and then not again. Nothing is kept. */
    public suspend fun once(): Whereabout
}

public sealed interface Whereabout {
    public data class Around(val point: ConcertPoint) : Whereabout

    /** The user has not allowed it. */
    public data object NotAllowed : Whereabout

    /** Location is off, or no answer came in time. */
    public data object Unknown : Whereabout
}

internal class DeviceWhereabouts @Inject constructor(@ApplicationContext private val context: Context) : Whereabouts {
    private val locations = context.getSystemService(LocationManager::class.java)

    override suspend fun once(): Whereabout {
        val allowed = ContextCompat.checkSelfPermission(context, ACCESS_COARSE_LOCATION)
        if (allowed != PackageManager.PERMISSION_GRANTED) return Whereabout.NotAllowed
        return try {
            withTimeoutOrNull(PATIENCE) { fix() }?.let(Whereabout::Around) ?: Whereabout.Unknown
        } catch (_: SecurityException) {
            // A yes for this time only can end between the question and the answer.
            Whereabout.NotAllowed
        }
    }

    /** Null where the device has no way to tell, which is some phones without Google's services. */
    @RequiresPermission(ACCESS_COARSE_LOCATION)
    private suspend fun fix(): ConcertPoint? {
        // Asking a provider that is not there throws.
        val provider = providers().firstOrNull { LocationManagerCompat.hasProvider(locations, it) } ?: return null
        return suspendCancellableCoroutine { waits ->
            val stop = CancellationSignal()
            waits.invokeOnCancellation { stop.cancel() }
            LocationManagerCompat.getCurrentLocation(locations, provider, stop, Executor(Runnable::run)) { found ->
                if (waits.isActive) waits.resume(found?.let { ConcertPoint.of(it.latitude, it.longitude) })
            }
        }
    }

    /** GPS is not for an app that may only know roughly where the user is, and before Android 12 it refuses one. */
    private fun providers(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
    } else {
        listOf(LocationManager.NETWORK_PROVIDER)
    }

    private companion object {
        val PATIENCE = 20.seconds
    }
}
