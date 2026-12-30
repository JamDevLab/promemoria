package de.jamdevlab.promemoria

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** Private data must never reach the cloud backup, but has to move along to a new phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupRulesTest {
    /** "section/tag" to its domains, e.g. "cloud-backup/exclude". */
    private fun rules(xml: Int): Map<String, Set<String>> {
        val p = ApplicationProvider.getApplicationContext<Context>().resources.getXml(xml)
        val out = mutableMapOf<String, Set<String>>()
        var section = ""
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType != XmlPullParser.START_TAG) continue
            val domain = p.getAttributeValue(null, "domain")
            if (domain == null) section = p.name else out.merge("$section/${p.name}", setOf(domain)) { a, b -> a + b }
        }
        return out
    }

    @Test fun cloudBackupGetsNothingAndTheNewPhoneGetsTheStore() {
        val store = setOf("device_file", "device_sharedpref")
        val r = rules(R.xml.data_extraction_rules)
        assertTrue(r.getValue("cloud-backup/exclude").containsAll(store + setOf("root", "file", "database", "sharedpref", "external", "device_root", "device_database")))
        assertEquals(store, r["device-transfer/include"])
        assertEquals(store, rules(R.xml.backup_rules)["full-backup-content/include"])
    }
}
