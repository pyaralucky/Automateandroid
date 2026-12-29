package com.automateandroid.phone

import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocatingTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = shadowOf(app.getSystemService(LocationManager::class.java))

    private fun find(meanwhile: () -> Unit): Whereabouts? {
        var found: Result<Whereabouts?>? = null
        CoroutineScope(Dispatchers.Main).launch { found = runCatching { findWhereabouts(app) } }
        shadowOf(Looper.getMainLooper()).idle()
        meanwhile()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(40))
        return found!!.getOrThrow()
    }

    private fun place(way: String, latitude: Double) = Location(way).also {
        it.latitude = latitude
        it.longitude = 73.0
        it.accuracy = 20f
        it.time = System.currentTimeMillis()
    }

    @Test fun `the first way that knows is used, then the last known place, then none`() {
        val gps = LocationManager.GPS_PROVIDER
        manager.setProviderEnabled(gps, true)
        assertEquals(null, find {})
        assertEquals(18.5, find { manager.simulateLocation(place(gps, 18.5)) }!!.latitude, 0.0)
        assertTrue(find {} != null)
        manager.setProviderEnabled(gps, false)
        manager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)
        assertEquals(null, find {})
    }
}
