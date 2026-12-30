package com.automateandroid.phone

import android.content.Context
import android.provider.CallLog.Calls

private const val MOST_CALLS = 10

/** [time] is when they called, in milliseconds since 1970. [name] is empty if the phone does not know it. */
data class MissedCall(val name: String, val number: String, val time: Long)

/** The newest first, once for each number. Callers who hid their number cannot be called back, so they are left out. */
internal fun loadMissedCalls(context: Context): List<MissedCall> {
    val columns = arrayOf(Calls.CACHED_NAME, Calls.NUMBER, Calls.DATE)
    val wanted = "${Calls.TYPE} = ${Calls.MISSED_TYPE} AND ${Calls.NUMBER_PRESENTATION} = ${Calls.PRESENTATION_ALLOWED}"
    return context.contentResolver.query(Calls.CONTENT_URI, columns, wanted, null, "${Calls.DATE} DESC")?.use { rows ->
        val found = LinkedHashMap<String, MissedCall>()
        while (found.size < MOST_CALLS && rows.moveToNext()) {
            val number = phoneNumberIn(rows.getString(1).orEmpty()) ?: continue
            found.getOrPut(number.sameNumberKey()) { MissedCall(rows.getString(0).orEmpty(), number, rows.getLong(2)) }
        }
        found.values.toList()
    }.orEmpty()
}

/** True for one number written with and without its country code. */
fun isSameNumber(one: String, other: String): Boolean = one.sameNumberKey() == other.sameNumberKey()
