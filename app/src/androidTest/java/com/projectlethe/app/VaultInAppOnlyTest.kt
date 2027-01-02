package com.projectlethe.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guards the "viewable inside LETHE only" requirement at the manifest level:
 * no FileProvider may be declared and LETHE must not resolve as a handler for
 * external file VIEW or SEND intents.
 */
@RunWith(AndroidJUnit4::class)
class VaultInAppOnlyTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Suppress("DEPRECATION")
    @Test
    fun manifestDeclaresNoFileProvider() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PROVIDERS)
        val providers = info.providers ?: emptyArray()
        assertTrue(
            "No FileProvider authority may be declared, found: " + providers.mapNotNull { it.authority },
            providers.none { provider ->
                provider.authority?.endsWith(".fileprovider") == true ||
                    provider.name?.contains("FileProvider") == true
            }
        )
    }

    @Test
    fun appIsNotAHandlerForExternalFileViewOrSend() {
        val packageManager = context.packageManager
        val probes = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(
                Uri.parse("content://${context.packageName}.fileprovider/opened/probe"),
                "text/plain"
            ),
            Intent(Intent.ACTION_SEND).setType("text/plain")
        )
        for (probe in probes) {
            val ownHandlers = packageManager
                .queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
                .filter { it.activityInfo.packageName == context.packageName }
            assertTrue(
                "LETHE must not handle ${probe.action} for external files",
                ownHandlers.isEmpty()
            )
        }
    }
}
