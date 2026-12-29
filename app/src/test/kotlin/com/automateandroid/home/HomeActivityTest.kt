package com.automateandroid.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class HomeActivityTest {
    /** Gives each test its own frame clock. The real one can stay stuck from the screen of an earlier test. */
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun `the real screen starts`() {
        ActivityScenario.launch(HomeActivity::class.java).use {
            assertEquals(Lifecycle.State.RESUMED, it.state)
        }
    }

    /** The first thing listening needs is the microphone, so being asked for it shows that it started. */
    private fun asksForMicrophone(open: Intent): Boolean = ActivityScenario.launch<HomeActivity>(open).use { screen ->
        compose.waitForIdle()
        var asked = emptyArray<String>()
        screen.onActivity { asked = shadowOf(it).lastRequestedPermission?.requestedPermissions ?: asked }
        Manifest.permission.RECORD_AUDIO in asked
    }

    @Test fun `it opens listening from the assistant shortcut and the Quick Settings button only`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertTrue(asksForMicrophone(Intent(Intent.ACTION_ASSIST).setClass(context, HomeActivity::class.java)))
        assertTrue(asksForMicrophone(HomeActivity.listenIntent(context)))
        assertFalse(asksForMicrophone(Intent(Intent.ACTION_MAIN).setClass(context, HomeActivity::class.java)))
    }

    @Test fun `the phone can offer it as the assistant`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertNotNull(context.packageManager.resolveActivity(Intent(Intent.ACTION_ASSIST).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY))
    }

    @Test fun `the phone can offer it as a home app`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName)
        assertNotNull(context.packageManager.resolveActivity(home, 0))
    }
}
