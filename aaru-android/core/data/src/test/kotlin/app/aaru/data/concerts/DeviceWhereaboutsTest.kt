package app.aaru.data.concerts

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.app.Application
import android.location.Location
import android.location.LocationManager
import app.aaru.rules.ConcertPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DeviceWhereaboutsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val locations = app.getSystemService(LocationManager::class.java)
    private val whereabouts = DeviceWhereabouts(app)

    private fun at(provider: String) = Location(provider).apply {
        latitude = 38.72345
        longitude = -9.13987
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
    }

    @Test
    @Config(sdk = [34])
    fun `one rough fix is taken, and rounded`() = runTest {
        shadowOf(app).grantPermissions(ACCESS_COARSE_LOCATION)
        shadowOf(locations).setProviderEnabled(LocationManager.FUSED_PROVIDER, true)
        shadowOf(locations).setLastKnownLocation(LocationManager.FUSED_PROVIDER, at(LocationManager.FUSED_PROVIDER))
        assertEquals(Whereabout.Around(ConcertPoint.of(38.72, -9.14)), whereabouts.once())
        assertEquals("it stops looking", emptyList<Any>(), shadowOf(locations).getLegacyLocationRequests(FUSED))
    }

    @Test
    @Config(sdk = [29])
    fun `before Android 12 it asks the network, not GPS`() = runTest {
        shadowOf(app).grantPermissions(ACCESS_COARSE_LOCATION)
        shadowOf(locations).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(locations).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, at(LocationManager.NETWORK_PROVIDER))
        assertEquals(Whereabout.Around(ConcertPoint.of(38.72, -9.14)), whereabouts.once())
    }

    @Test
    @Config(sdk = [34])
    fun `with location off it is not known, also when no answer ever comes`() = runTest {
        shadowOf(app).grantPermissions(ACCESS_COARSE_LOCATION)
        shadowOf(locations).setProviderEnabled(LocationManager.FUSED_PROVIDER, false)
        assertEquals(Whereabout.Unknown, whereabouts.once())
    }

    private companion object {
        const val FUSED = LocationManager.FUSED_PROVIDER
    }
}
