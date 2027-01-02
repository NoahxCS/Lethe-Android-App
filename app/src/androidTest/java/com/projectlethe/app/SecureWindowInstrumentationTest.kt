package com.projectlethe.app

import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guards the screenshot/recording protection on the window that shows vault
 * plaintext and ring material. A temporary QA build once disabled this flag;
 * this test makes that regression fail loudly.
 */
@RunWith(AndroidJUnit4::class)
class SecureWindowInstrumentationTest {
    @Test
    fun mainActivitySetsFlagSecure() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val flags = activity.window.attributes.flags
                assertTrue(
                    "MainActivity must set FLAG_SECURE so screenshots and screen recording cannot capture vault plaintext",
                    flags and WindowManager.LayoutParams.FLAG_SECURE != 0
                )
            }
        }
    }
}
