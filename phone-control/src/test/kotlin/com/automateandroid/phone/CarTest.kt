package com.automateandroid.phone

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class CarTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = AndroidPhoneControl(app)
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val adapter = app.getSystemService(BluetoothManager::class.java).adapter
    private val car = PairedDevice("My car", "00:11:22:33:AA:BB")
    private val headphones = "00:11:22:33:AA:CC"

    private fun send(action: String, address: String) =
        CarReceiver().onReceive(app, Intent(action).putExtra(BluetoothDevice.EXTRA_DEVICE, adapter.getRemoteDevice(address)))

    @Test fun `only the chosen car brings the offer, which goes when the car does`() {
        send(BluetoothDevice.ACTION_ACL_CONNECTED, car.address)
        assertNull(phone.car())
        phone.chooseCar(car)
        assertEquals(Car(car, connected = false, noticed = 0), phone.car())
        send(BluetoothDevice.ACTION_ACL_CONNECTED, headphones)
        assertEquals(0, notifications.allNotifications.size)

        send(BluetoothDevice.ACTION_ACL_CONNECTED, car.address)
        assertTrue(phone.car()!!.connected)
        assertTrue(phone.car()!!.noticed > 0)
        assertEquals(1, notifications.allNotifications.size)

        send(BluetoothDevice.ACTION_ACL_DISCONNECTED, headphones)
        assertTrue(phone.car()!!.connected)
        send(BluetoothDevice.ACTION_ACL_DISCONNECTED, car.address)
        assertFalse(phone.car()!!.connected)
        assertEquals(0, notifications.allNotifications.size)
    }

    @Test fun `no car means nothing is noticed`() {
        phone.chooseCar(car)
        phone.chooseCar(null)
        send(BluetoothDevice.ACTION_ACL_CONNECTED, car.address)
        assertNull(phone.car())
        assertEquals(0, notifications.allNotifications.size)
    }

    @Test fun `the phone finds the receiver for both messages`() {
        listOf(BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED).forEach { action ->
            assertTrue(app.packageManager.queryBroadcastReceivers(Intent(action), 0).any { it.activityInfo.name == CarReceiver::class.java.name })
        }
    }

    @Test fun `paired devices need the permission`() {
        shadowOf(adapter).setBondedDevices(setOf(adapter.getRemoteDevice(car.address)))
        shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        assertFalse(phone.canSeePairedDevices())
        assertEquals(emptyList<PairedDevice>(), phone.pairedDevices())
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        assertEquals(listOf(car.address), phone.pairedDevices().map { it.address })
    }
}
