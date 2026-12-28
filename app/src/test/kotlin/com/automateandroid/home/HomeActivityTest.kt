package com.automateandroid.home

import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeActivityTest {
    @Test fun `the real screen starts`() {
        ActivityScenario.launch(HomeActivity::class.java).use {
            assertEquals(Lifecycle.State.RESUMED, it.state)
        }
    }

    @Test fun `the phone can offer it as a home app`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName)
        assertNotNull(context.packageManager.resolveActivity(home, 0))
    }
}
