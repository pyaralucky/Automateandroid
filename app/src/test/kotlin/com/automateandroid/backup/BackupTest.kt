package com.automateandroid.backup

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import com.automateandroid.FakePhone
import com.automateandroid.action.People
import com.automateandroid.action.Places
import com.automateandroid.home.BlockedApps
import com.automateandroid.home.app
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val turns = StandardTestDispatcher()

    /** Work done on another thread must wait for its turn. Otherwise it draws while the test is drawing. */
    @OptIn(ExperimentalTestApi::class)
    @get:Rule val compose = createComposeRule(turns)
    @get:Rule val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakePhone()
    private var restarts = 0

    /** Picks [place] whenever the user is asked for a file. */
    private class Files(val place: Uri) : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, place)
            }
        }
    }

    private fun show(file: File) {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides Files(Uri.fromFile(file))) {
                MaterialTheme { BackupCard(phone, onRestored = { restarts++ }, onClose = {}) }
            }
        }
        compose.runOnUiThread { turns.scheduler.runCurrent() }
        compose.waitForIdle()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun type(label: String, text: String) = compose.onNodeWithText(label).performTextInput(text)
    private fun waitFor(text: String) = compose.waitUntil(20_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `what is locked opens only with the same password`() {
        val file = BackupFile.lock("my lists ନମସ୍କାର", "correct horse")
        assertFalse("my lists" in String(file))
        assertEquals(Opened.Text("my lists ନମସ୍କାର"), BackupFile.open(file, "correct horse"))
        assertEquals(Opened.WrongPassword, BackupFile.open(file, "correct house"))
        assertEquals(Opened.NotABackup, BackupFile.open("a photo".toByteArray(), "correct horse"))
        assertEquals(Opened.NotABackup, BackupFile.open("{}".toByteArray(), "correct horse"))
    }

    @Test fun `lists, choices and reminders come back, and later changes go`() {
        People(context).save("My wife - 9000000001")
        BlockedApps(context).set(app("Camera"), true)
        val text = collectBackup(context, phone, now = 5)
        People(context).save("Boss - 9000000002")
        Places(context).save("Home - 12 MG Road")
        BlockedApps(context).set(app("Camera"), false)
        val backup = readBackup(text)!!
        assertEquals(5L, backup.saved)
        backup.restore(context, phone)
        assertEquals("My wife - 9000000001", People(context).text)
        assertEquals("", Places(context).text)
        assertTrue(app("Camera") in BlockedApps(context))
        assertEquals("all reminders", phone.restored)
    }

    @Test fun `the Claude key and recent commands are never in it`() {
        listOf("claude", "recent_commands", "backup").forEach { store ->
            context.getSharedPreferences(store, Context.MODE_PRIVATE).edit { putString("key", "secret-$store") }
        }
        assertFalse("secret" in collectBackup(context, phone, now = 5))
    }

    @Test fun `other text is not a backup`() {
        assertNull(readBackup("[]"))
        assertNull(readBackup("""{"saved":1,"reminders":"","stores":{"people":{"list":["int","x"]}}}"""))
    }

    @Test fun `saving asks for a password once, and restoring asks before it replaces anything`() {
        val file = folder.newFile()
        People(context).save("My wife - 9000000001")
        show(file)
        tap("Save a backup")
        type("Backup password", "short")
        tap("Save a backup with it")
        compose.onNodeWithText("Use at least 8 characters.").assertIsDisplayed()
        type("Backup password", "er password")
        type("The same password again", "shorter password")
        // The text goes in where the cursor is, so the order of the two parts does not matter here.
        compose.waitForIdle()
        tap("Save a backup with it")
        compose.waitUntil(20_000) {
            listOf("Backup saved ✓", "The two passwords are different.").any { compose.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onNodeWithText("Backup saved ✓").assertIsDisplayed()
        assertFalse("9000000001" in file.readText())

        People(context).save("Boss - 9000000002")
        tap("Restore a backup")
        waitFor("Restore")
        assertEquals("Boss - 9000000002", People(context).text)
        assertEquals(0, restarts)
        tap("Restore")
        compose.waitForIdle()
        assertEquals("My wife - 9000000001", People(context).text)
        assertEquals(1, restarts)
    }

    @Test fun `on a new phone the password is asked for`() {
        val file = folder.newFile()
        People(context).save("My wife - 9000000001")
        file.writeBytes(BackupFile.lock(collectBackup(context, phone, now = 5), "correct horse"))
        People(context).save("")
        show(file)
        tap("Restore a backup")
        waitFor("Open")
        type("Backup password", "wrong one")
        tap("Open")
        waitFor("This password doesn’t open the file.")
        type("Backup password", "correct horse")
        tap("Open")
        waitFor("Restore")
        tap("Restore")
        compose.waitForIdle()
        assertEquals("My wife - 9000000001", People(context).text)
    }

    @Test fun `a file that is no backup changes nothing`() {
        show(folder.newFile().apply { writeText("a photo") })
        tap("Restore a backup")
        waitFor("Open")
        type("Backup password", "anything")
        tap("Open")
        waitFor("This file is not a Jarvis backup, or it is damaged.")
    }
}
