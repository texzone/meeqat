package com.meeqat.app

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.platform.alarm.ruleDescription
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalizationTest {
    private val languages = listOf("en", "ar", "ur", "tr", "id", "ms", "fr", "de", "es")

    @Test
    fun allSupportedLocalesHaveMatchingResourcesAndFormatArguments() {
        val parameters = Regex("%(?:[0-9]+\\$)?[sd]")
        fun labels(lang: String): Map<String, List<String>> {
            val suffix = when (lang) {
                "en" -> ""
                "id" -> "-in"
                else -> "-$lang"
            }
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(File("src/main/res/values$suffix/strings.xml"))
            val nodes = doc.getElementsByTagName("string")
            return (0 until nodes.length).associate { i ->
                val node = nodes.item(i)
                val name = node.attributes.getNamedItem("name").nodeValue
                assertTrue("$lang / $name", node.textContent.isNotBlank())
                name to parameters.findAll(node.textContent).map { it.value }.sorted().toList()
            }
        }
        val english = labels("en")
        for (lang in languages.drop(1)) assertEquals(lang, english, labels(lang))
    }

    @Test
    fun localizedAlarmsAndNotificationsUseTheSelectedLanguage() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val expected = listOf("Punctual", "مبكر", "بروقت", "Erken", "Tepat waktu", "Tepat waktu", "Ponctuel", "Pünktlich", "Puntual")
        for ((index, code) in languages.withIndex()) {
            val locale = Locale.forLanguageTag(code)
            val context = base.createConfigurationContext(Configuration().apply { setLocale(locale) })
            assertEquals(code, expected[index], context.getString(R.string.punctual))
            val rule = PrayerAlarmRule(prayer = PrayerType.FAJR, timingMode = AlarmTimingMode.PERCENT_ELAPSED, value = 50)
            val description = context.ruleDescription(rule)
            assertTrue(description.contains("50") || description.contains("%d".format(locale, 50)))
            val body = context.getString(R.string.notif_reminder_body, 15, "A", "B", "C")
            assertTrue(listOf("A", "B", "C").all { it in body })
            assertEquals(8, context.resources.getStringArray(R.array.compass_points).size)
        }
    }
}
