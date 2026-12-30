package com.automateandroid.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

private const val CHANNEL = "car"
private const val NOTIFICATION = "car"

/** Opens the app in car mode. */
const val OPEN_CAR_MODE = "com.automateandroid.OPEN_CAR_MODE"

/** A Bluetooth device the user has paired with the phone. */
data class PairedDevice(val name: String, val address: String)

/** The car the user picked. [noticed] is when the phone last told this app that it had connected, or 0 for never. */
data class Car(val device: PairedDevice, val connected: Boolean, val noticed: Long)

/** Remembers which Bluetooth device is the car, and offers car mode when it connects. */
internal class CarWatch(private val context: Context) {
    private val store = context.getSharedPreferences("car", Context.MODE_PRIVATE)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    fun canSeeDevices(): Boolean = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun paired(): List<PairedDevice> {
        if (!canSeeDevices()) return emptyList()
        // Empty while Bluetooth is off.
        val devices = context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
        return devices.map { PairedDevice(it.alias ?: it.name ?: it.address, it.address) }.sortedBy { it.name.lowercase() }
    }

    fun car(): Car? {
        val address = store.getString("address", null) ?: return null
        return Car(
            PairedDevice(store.getString("name", null) ?: address, address),
            store.getBoolean("connected", false),
            store.getLong("noticed", 0),
        )
    }

    fun choose(device: PairedDevice?) {
        // What was noticed belongs to the car chosen before.
        store.edit().clear().apply { if (device != null) putString("name", device.name).putString("address", device.address) }.apply()
        notifications.cancel(NOTIFICATION, 0)
    }

    fun connected(address: String) {
        if (address != car()?.device?.address) return
        store.edit().putBoolean("connected", true).putLong("noticed", System.currentTimeMillis()).apply()
        if (notifications.areNotificationsEnabled()) notifications.notify(NOTIFICATION, 0, offer())
    }

    fun disconnected(address: String) {
        if (address != car()?.device?.address) return
        store.edit().putBoolean("connected", false).apply()
        notifications.cancel(NOTIFICATION, 0)
    }

    /** Android does not let an app open a screen by itself, so the user taps this. */
    private fun offer(): Notification {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.car_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it.setAction(OPEN_CAR_MODE), PendingIntent.FLAG_IMMUTABLE)
        }
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(context.getString(R.string.car_connected))
            .setContentText(context.getString(R.string.car_offer))
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
    }
}

/** The phone wakes the app for this, also when it is not running, unless its battery settings forbid it. */
class CarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        } ?: return
        val watch = CarWatch(context.applicationContext)
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> watch.connected(device.address)
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> watch.disconnected(device.address)
        }
    }
}
