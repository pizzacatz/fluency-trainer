package com.fluencytrainer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun versionOrdering() {
        assertTrue(Updater.isNewer("1.1.0", "1.0.0"))
        assertTrue(Updater.isNewer("v1.10.0", "1.9.9"))
        assertTrue(Updater.isNewer("2.0", "1.99.99"))
        assertFalse(Updater.isNewer("1.0.0", "1.0.0"))
        assertFalse(Updater.isNewer("1.0", "1.0.0"))
        assertFalse(Updater.isNewer("1.0.9", "1.1.0"))
    }

    @Test fun parsesGithubLatestRelease() {
        val json = """{"tag_name":"v1.2.0","html_url":"https://github.com/x/y/releases/tag/v1.2.0","body":"Notes",
          "assets":[{"name":"notes.txt","browser_download_url":"u0","size":1},
                    {"name":"fluency-trainer-v1.2.0.apk","browser_download_url":"https://e/a.apk","size":54000,
                     "digest":"sha256:ABCDEF"}]}"""
        val r = Updater.parseRelease(json)!!
        assertEquals("1.2.0", r.version)
        assertEquals("https://e/a.apk", r.apkUrl)
        assertEquals(54000L, r.size)
        assertEquals("abcdef", r.sha256)
        assertEquals("Notes", r.notes)
    }

    @Test fun releaseWithoutApkIsIgnored() {
        assertNull(Updater.parseRelease("""{"tag_name":"v2.0.0","assets":[]}"""))
    }
}
