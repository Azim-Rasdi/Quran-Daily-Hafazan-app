package hafazan.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class ReleaseTest {
    private val repo = "Some-One/App"
    private fun json(tag: String, vararg links: String) = """{"tag_name":"$tag","name":"x","assets":[${links.joinToString { """{"name":"a","browser_download_url":"$it"}""" }}],"extra":{"a":[1]}}"""

    @Test fun `versions are compared as numbers`() {
        for ((a, b) in listOf("0.10" to "0.9", "1.0" to "0.10", "1.0.1" to "1.0", "1.10" to "1.9", "2.0" to "1.99")) { assertTrue(isNewer(a, b), "$a $b"); assertFalse(isNewer(b, a), "$b $a") }
        for ((a, b) in listOf("1.0" to "1.0", "1.0.0" to "1.0", "" to "1.0", "x" to "1.0", "1.1" to "")) assertFalse(isNewer(a, b), "$a $b")
    }

    @Test fun `the latest release gives its version and APK`() {
        val apk = "https://github.com/some-one/app/releases/download/v1.1/daily-hafazan-1.1.apk"
        for (tag in listOf("v1.1", "1.1", "Daily_Hafazan_v1.1", "Daily_Hafazan_v.1.1")) assertEquals(Release("1.1", apk), releaseOf(json(tag, "https://github.com/some-one/app/releases/download/v1.1/notes.txt", apk), repo))
        assertEquals(null, releaseOf(json("v1.1"), repo)) // the APK is attached some minutes after publishing
        for (link in listOf("http://github.com/some-one/app/releases/download/v1.1/a.apk", "https://example.com/a.apk", "https://github.com/other/app/releases/download/v1.1/a.apk")) assertEquals(null, releaseOf(json("v1.1", link), repo), link)
        for (bad in listOf("", "[]", "{}", "<html>", json("newest", apk), """{"tag_name":"v1.1","assets":null}""")) assertEquals(null, releaseOf(bad, repo), bad)
    }
}
