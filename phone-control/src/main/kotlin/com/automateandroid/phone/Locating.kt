package com.automateandroid.phone

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlin.coroutines.resume
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private const val MOST_MILLIS = 15_000L

/** The first answer of any way the phone has to find itself, or the last place it knew. */
@SuppressLint("MissingPermission") // The caller has asked for it, and a refusal is caught.
internal suspend fun findWhereabouts(context: Context): Whereabouts? {
    val manager = context.getSystemService(LocationManager::class.java)
    return try {
        val ways = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        val now = withTimeoutOrNull(MOST_MILLIS) {
            coroutineScope {
                val answers = Channel<Location?>(ways.size)
                ways.forEach { way -> launch { answers.send(manager.current(context, way)) } }
                var found: Location? = null
                repeat(ways.size) { if (found == null) found = answers.receive() }
                coroutineContext.cancelChildren()
                found
            }
        }
        (now ?: ways.mapNotNull(manager::getLastKnownLocation).maxByOrNull { it.time })
            ?.let { Whereabouts(it.latitude, it.longitude, it.accuracy, it.time) }
    } catch (_: SecurityException) {
        null
    }
}

@SuppressLint("MissingPermission")
private suspend fun LocationManager.current(context: Context, way: String): Location? = suspendCancellableCoroutine { waiting ->
    val stop = CancellationSignal()
    waiting.invokeOnCancellation { stop.cancel() }
    try {
        getCurrentLocation(way, stop, context.mainExecutor) { if (waiting.isActive) waiting.resume(it) }
    } catch (_: SecurityException) {
        // GPS alone needs the exact location, and the user may have allowed only the rough one.
        waiting.resume(null)
    }
}
