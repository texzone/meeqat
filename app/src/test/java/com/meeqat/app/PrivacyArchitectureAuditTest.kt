package com.meeqat.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrivacyArchitectureAuditTest {

    @Test
    fun zeroGmsFirebaseOrAnalyticsSdksPresentOnClasspath() {
        val forbiddenClasses = listOf(
            "com.google.android.gms.location.FusedLocationProviderClient",
            "com.google.firebase.FirebaseApp",
            "com.google.firebase.analytics.FirebaseAnalytics",
            "com.google.firebase.crashlytics.FirebaseCrashlytics",
            "io.sentry.Sentry",
            "com.mixpanel.android.mpmetrics.MixpanelAPI",
        )
        for (cls in forbiddenClasses) {
            val loaded = runCatching { Class.forName(cls) }.isSuccess
            assertFalse("Forbidden third-party tracker/GMS class found: $cls", loaded)
        }
    }

    @Test
    fun networkSecurityConfigForbidsCleartextTrafficGlobally() {
        val configFile = File("src/main/res/xml/network_security_config.xml")
        assertTrue("network_security_config.xml must exist", configFile.exists())
        val content = configFile.readText()
        assertTrue("Cleartext HTTP must be disabled globally", content.contains("cleartextTrafficPermitted=\"false\""))
    }

    @Test
    fun networkApisAreStrictlyIsolatedToUpdaterPackage() {
        val srcRoot = File("src/main/java/com/meeqat/app")
        assertTrue(srcRoot.exists())
        val forbiddenOutsideUpdater = listOf("HttpsURLConnection", "HttpURLConnection", "java.net.Socket", "okhttp3")
        srcRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { !it.invariantSeparatorsPath.contains("/data/updater/") }
            .forEach { file ->
                val text = file.readText()
                for (token in forbiddenOutsideUpdater) {
                    assertFalse("Network API '$token' leaked into ${file.path}", text.contains(token))
                }
            }
    }
}
