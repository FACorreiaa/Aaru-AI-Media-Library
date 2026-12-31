package app.aaru.data.concerts

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import app.aaru.rules.ConcertPoint
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DeviceWhereaboutsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val locations = shadowOf(app.getSystemService(LocationManager::class.java))
    private val whereabouts = DeviceWhereabouts(app)

    @Before
    fun allow() = shadowOf(app).grantPermissions(ACCESS_COARSE_LOCATION)

    /** Asks, and lets [provider] answer after. */
    private suspend fun TestScope.askedOf(provider: String): Whereabout {
        locations.setProviderEnabled(provider, true)
        val asked = async(start = CoroutineStart.UNDISPATCHED) { whereabouts.once() }
        locations.simulateLocation(
            provider,
            Location(provider).apply {
                latitude = 38.72345
                longitude = -9.13987
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            }
        )
        shadowOf(Looper.getMainLooper()).idle()
        return asked.await()
    }

    @Test
    @Config(sdk = [34])
    fun `one rough fix is taken, and rounded`() = runTest {
        assertEquals(Whereabout.Around(ConcertPoint.of(38.72, -9.14)), askedOf(LocationManager.FUSED_PROVIDER))
    }

    @Test
    @Config(sdk = [29])
    fun `before Android 12 it asks the network, not GPS`() = runTest {
        assertEquals(Whereabout.Around(ConcertPoint.of(38.72, -9.14)), askedOf(LocationManager.NETWORK_PROVIDER))
    }

    @Test
    @Config(sdk = [29])
    fun `a phone with GPS alone cannot tell, and is not asked`() = runTest {
        locations.removeProvider(LocationManager.NETWORK_PROVIDER)
        locations.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        assertEquals(Whereabout.Unknown, whereabouts.once())
        assertEquals(0L, currentTime)
    }

    @Test
    @Config(sdk = [34])
    fun `without the user's yes it never asks the phone`() = runTest {
        shadowOf(app).denyPermissions(ACCESS_COARSE_LOCATION)
        assertEquals(Whereabout.NotAllowed, askedOf(LocationManager.FUSED_PROVIDER))
    }

    @Test
    @Config(sdk = [34])
    fun `with no answer it stops waiting after twenty seconds`() = runTest {
        locations.setProviderEnabled(LocationManager.FUSED_PROVIDER, true)
        assertEquals(Whereabout.Unknown, whereabouts.once())
        assertEquals(20_000L, currentTime)
    }

    @Test
    @Config(sdk = [34])
    fun `with location off it is not known, at once`() = runTest {
        locations.setProviderEnabled(LocationManager.FUSED_PROVIDER, false)
        assertEquals(Whereabout.Unknown, whereabouts.once())
        assertEquals(0L, currentTime)
    }
}
