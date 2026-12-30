package com.automateandroid.phone

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CallLog
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** The phone does the choosing and sorting, so this only answers with rows. */
class FakeCallLog : ContentProvider() {
    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, wanted: String?, values: Array<String>?, order: String?) =
        MatrixCursor(columns!!).apply {
            asked = "$wanted, $order"
            rows.forEach(::addRow)
        }

    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, wanted: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, new: ContentValues?, wanted: String?, values: Array<String>?) = 0

    companion object {
        var asked = ""
        val rows = mutableListOf<Array<Any?>>()
    }
}

@RunWith(RobolectricTestRunner::class)
class MissedCallsTest {
    @Test fun `each caller comes once and hidden numbers are left out`() {
        Robolectric.setupContentProvider(FakeCallLog::class.java, CallLog.AUTHORITY)
        FakeCallLog.rows += listOf(
            arrayOf("Priya", "+919000000001", 30L), arrayOf(null, "", 25L), arrayOf("Priya", "9000000001", 20L), arrayOf(null, "9000000002", 10L),
        )
        val calls = loadMissedCalls(ApplicationProvider.getApplicationContext<Application>())
        assertEquals(listOf(MissedCall("Priya", "+919000000001", 30), MissedCall("", "9000000002", 10)), calls)
        assertTrue(FakeCallLog.asked, "type = 3" in FakeCallLog.asked && "date DESC" in FakeCallLog.asked)
    }
}
