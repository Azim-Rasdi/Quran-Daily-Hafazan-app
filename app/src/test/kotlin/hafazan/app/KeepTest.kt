package hafazan.app

import hafazan.core.By
import hafazan.core.Passage
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import hafazan.core.Backup
import hafazan.core.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-420dpi")
class KeepScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val repo by lazy { QuranRepository.get(rule.activity) }
    private fun saved() = Progress.parse(File(rule.activity.filesDir, "progress.json").readText())
    private fun opened() = rule.waitUntil(20_000) { rule.onAllNodesWithTag("tab-Revision").fetchSemanticsNodes().isNotEmpty() }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
    private fun seen(what: String) = rule.onAllNodes(hasContentDescription(what, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun begin(p: Progress) { opened(); File(rule.activity.filesDir, "progress.json").writeText(p.toJson()); rule.activityRule.scenario.recreate(); opened() }
    private fun Progress.page(n: Int, day: Long? = null) = repo.meta.wordsOfPage(n).let { (a, b) -> mark(a, b, day) }
    private fun settings(entry: String) { rule.onNodeWithTag("tab-Settings").performClick(); rule.waitForIdle(); rule.onNodeWithText(entry).performScrollTo().performClick(); rule.waitForIdle() }
    private fun order() = rule.onAllNodes(hasText(" · Juz ", substring = true)).fetchSemanticsNodes().sortedBy { it.positionInRoot.y }.mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.let { Regex("Page (\\d+)").find(it) }?.groupValues?.get(1)?.toInt() }

    @Test fun `revision is empty, then shows pages in order, and Recited moves one to the end`() {
        opened(); tap("tab-Revision"); rule.onNodeWithText("Nothing to revise yet").assertIsDisplayed(); rule.onNodeWithText("once you tick them in Settings.", substring = true).assertIsDisplayed(); shot("s4-empty", rule)
        begin(Progress(begun = true).page(604).page(603).page(582, today() - 5).page(583, today() - 9))
        tap("tab-Revision"); assertEquals(listOf(603, 604, 583, 582), order()); shot("s4-list", rule)
        tap("revise-603"); assertTrue(seen("Text hidden")); shot("s4-hidden", rule); tap("hide"); assertFalse(seen("Text hidden")); shot("s4-page", rule)
        tap("recited"); assertEquals(today(), saved().revised[603]); assertEquals(listOf(604, 583, 582, 603), order())
        rule.onNodeWithText("Undo").performClick(); rule.waitForIdle(); assertNull(saved().revised[603])
        tap("revise-604"); androidx.test.espresso.Espresso.pressBack(); rule.waitForIdle(); rule.onNodeWithTag("revision").assertIsDisplayed()
    }

    @Test fun `only the memorised part of a page can be revised`() {
        opened(); val a = repo.meta.surahs[77].firstAyah; val (x, _) = repo.meta.wordsOfAyah(a); val (_, y) = repo.meta.wordsOfAyah(a + 4)
        begin(Progress(begun = true).mark(x, y)); tap("tab-Revision"); tap("revise-582"); shot("s4-part", rule); tap("view")
        assertTrue(seen("Ayah 1. Text hidden.")); rule.onNodeWithTag("ayat").performScrollToNode(hasContentDescription(repo.text[a + 5])); assertFalse(seen("Ayah 6. Text hidden."))
    }

    private fun answer(uri: Uri) {
        val asked = shadowOf(rule.activity).nextStartedActivityForResult
        rule.runOnUiThread { shadowOf(rule.activity).receiveResult(asked.intent, android.app.Activity.RESULT_OK, Intent().setData(uri)) }; rule.waitForIdle()
    }

    @Test fun `a backup is saved, and restored on another phone after asking`() {
        begin(Progress(begun = true).page(604).page(603).revised(604, 20_000)); val old = saved(); val uri = Uri.parse("content://test/backup.json")
        rule.runOnUiThread { Settings(rule.activity).run { useTextSize(140); useSpeed(75); listen(Passage(By.AYAH, 3, 900), 5, 3) } }; rule.activityRule.scenario.recreate(); opened()
        val out = ByteArrayOutputStream(); val files = shadowOf(rule.activity.contentResolver)
        files.registerOutputStreamSupplier(uri) { out }; files.registerInputStreamSupplier(uri) { ByteArrayInputStream(out.toByteArray()) }
        settings("Backup and restore"); tap("backup"); answer(uri); rule.onNodeWithTag("said").assertTextContains("Backup saved", substring = true); shot("s4-backup", rule)
        assertEquals(old, Backup.parse(String(out.toByteArray())).progress)

        androidx.test.espresso.Espresso.pressBack(); rule.waitForIdle()

        // The other phone has something else.
        rule.runOnUiThread { Settings(rule.activity).useTextSize(100) }; begin(Progress(begun = true).page(582)); val mine = saved()
        shadowOf(rule.activity.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(out.toByteArray()) }
        settings("Backup and restore"); tap("restore"); answer(uri); shot("s4-restore", rule); assertEquals(mine, saved())
        rule.onNodeWithText("memorised ayat on 2 pages", substring = true).assertIsDisplayed(); tap("replace")
        assertEquals(old, saved()); assertEquals(mine, Progress.parse(File(rule.activity.filesDir, "progress.before-restore.json").readText()))
        Settings(rule.activity).run { assertEquals(140, textSize); assertEquals(75, speed); assertEquals(Passage(By.AYAH, 3, 900), listen); assertEquals(5, listenTimes); assertEquals(3, listenAgain) }
    }

    @Test fun `another file changes nothing`() {
        begin(Progress(begun = true).page(582)); val mine = saved(); val uri = Uri.parse("content://test/photo")
        shadowOf(rule.activity.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(ByteArray(5000) { it.toByte() }) }
        settings("Backup and restore"); tap("restore"); answer(uri)
        rule.onNodeWithTag("said").assertTextContains("Nothing was changed", substring = true); assertEquals(mine, saved())
    }
}
