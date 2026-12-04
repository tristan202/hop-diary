package dk.hopdiary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun comparesVersions() {
        assertTrue(Updater.isNewer("1.1", "1.0"))
        assertTrue(Updater.isNewer("1.10", "1.9"))
        assertTrue(Updater.isNewer("2", "1.9.9"))
        assertFalse(Updater.isNewer("1.0", "1.0"))
        assertFalse(Updater.isNewer("1.0.0", "1.0"))
        assertFalse(Updater.isNewer("0.9", "1.0"))
    }

    @Test fun parsesRelease() {
        val r = Updater.parse(
            """{"tag_name":"v1.2","body":"Nyt: ting","assets":[
               {"name":"notes.txt","browser_download_url":"https://x/notes.txt"},
               {"name":"HopDiary-1.2.apk","browser_download_url":"https://x/HopDiary-1.2.apk"}]}"""
        )!!
        assertEquals("1.2", r.version)
        assertEquals("Nyt: ting", r.notes)
        assertEquals("https://x/HopDiary-1.2.apk", r.apkUrl)
    }

    @Test fun releaseWithoutApkIsIgnored() {
        assertNull(Updater.parse("""{"tag_name":"v1.2","assets":[]}"""))
    }
}
