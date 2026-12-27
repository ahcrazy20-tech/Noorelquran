package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.legal.Legal
import com.example.ui.screens.ReportReason
import com.example.ui.screens.reportText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** What a public release has to keep: the licences travel with the app, and the AI keys stay on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PublishingTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun everyLicenceIsInsideTheApp() {
        Legal.licences.forEach { (title, file) -> assertTrue(title, Legal.licence(context, file).length > 500) }
    }

    @Test
    fun aiKeysAreNotInTheCloudBackup() {
        // The file must be the one AiSettingsStore writes.
        assertEquals(listOf("cloud-backup"), excluding(R.xml.data_extraction_rules, "noor_ai.xml"))
        assertEquals(listOf("full-backup-content"), excluding(R.xml.backup_rules, "noor_ai.xml"))
    }

    @Test
    fun aReportSaysWhatWasWrongAndWithWhichModel() {
        val r = reportText("نص الرد", "Google Gemini", ReportReason.FAKE)
        assertTrue(r.contains("نص الرد") && r.contains("Google Gemini") && r.contains(ReportReason.FAKE.arabicName))
    }

    /** The sections of a backup rules file that leave [path] out. */
    private fun excluding(xml: Int, path: String): List<String> {
        val found = ArrayList<String>()
        val parents = ArrayDeque<String>()
        context.resources.getXml(xml).use { p ->
            while (p.next() != XmlPullParser.END_DOCUMENT) when (p.eventType) {
                XmlPullParser.START_TAG -> {
                    if (p.name == "exclude" && p.getAttributeValue(null, "path") == path) found += parents.last()
                    parents.addLast(p.name)
                }
                XmlPullParser.END_TAG -> parents.removeLast()
            }
        }
        return found
    }
}
