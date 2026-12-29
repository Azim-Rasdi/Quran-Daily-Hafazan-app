package hafazan.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeRight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private const val PHONE = "w393dp-h852dp-420dpi"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = PHONE)
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val repo by lazy { QuranRepository.get(rule.activity) }

    private fun ready() = rule.waitUntil(20_000) { rule.onAllNodesWithTag("where").fetchSemanticsNodes().isNotEmpty() }
    private fun title() = rule.onNodeWithTag("where").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)!!.joinToString(" ") { it.text }
    private fun shot(name: String) {
        val dir = System.getProperty("shots").orEmpty(); if (dir.isEmpty()) return
        rule.waitForIdle()
        val views = org.robolectric.util.ReflectionHelpers.getField<List<android.view.View>>(
            Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null), "mViews")
        val v = views.last(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(b)) }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun jumpTo(page: String) {
        rule.onNodeWithTag("where").performClick(); rule.onNodeWithText("Page").performClick()
        rule.onNodeWithTag("pageField").performTextReplacement(page); rule.onNodeWithTag("go").performClick(); rule.waitForIdle()
    }

    @Test fun `opens on the page view with colour and Malay`() {
        ready()
        rule.onAllNodesWithTag("page").onFirst().assertIsDisplayed()
        val s = Settings(rule.activity)
        assertEquals(Script.TAJWID, s.script); assertEquals(Translation.MALAY, s.translation); assertEquals(1, s.page)
        shot("p001")
        // The middle of page 1 is an ayah: tapping shows its Malay meaning.
        rule.onAllNodesWithTag("page").onFirst().performTouchInput { click(center) }
        rule.mainClock.advanceTimeBy(600) // past the wait for a second tap
        rule.onNodeWithTag("translation").assertIsDisplayed(); shot("p001-tap")
    }

    @Test fun `jumps by page and by surah, and refuses pages that do not exist`() {
        ready(); jumpTo("582")
        assertTrue(title(), title().contains("Page 582 · Juz 30")); shot("p582")
        jumpTo("605"); rule.onNodeWithText("Enter a page from 1 to 604").assertIsDisplayed()
        assertEquals(582, Settings(rule.activity).page)
        rule.onNodeWithTag("pageField").performTextInput(""); rule.onNodeWithTag("pageField").performTextReplacement("604")
        rule.onNodeWithTag("go").performClick(); rule.waitForIdle()
        assertTrue(title().contains("Page 604")); shot("p604")
    }

    @Test fun `swiping right turns to the next page, as in a mushaf`() {
        ready(); rule.onAllNodesWithTag("page").onFirst().performTouchInput { swipeRight() }; rule.waitForIdle()
        assertTrue(title(), title().contains("Page 2")); shot("p002")
    }

    @Test fun `page and choices survive recreation`() {
        ready(); jumpTo("48")
        rule.runOnUiThread { Settings(rule.activity).run { use(Translation.BOTH); use(Script.UTHMANI) } }
        rule.activityRule.scenario.recreate(); ready()
        assertTrue(title(), title().contains("Page 48 "))
        val s = Settings(rule.activity); assertEquals(Script.UTHMANI, s.script); assertEquals(Translation.BOTH, s.translation)
        shot("p048-plain"); rule.onNodeWithTag("view").performClick(); shot("a048-both")
    }

    @Test fun `IndoPak has the ayah view only and says why`() {
        ready(); jumpTo("602")
        rule.onNodeWithText("Display").performClick(); shot("display"); rule.onNodeWithText("IndoPak").performClick()
        androidx.test.espresso.Espresso.pressBack(); rule.waitForIdle()
        rule.onAllNodesWithTag("ayat").onFirst().assertIsDisplayed(); shot("a602-indopak")
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("view").performClick(); rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("there is no page view", substring = true).assertIsDisplayed()
    }

    @Test fun `sheets open`() {
        ready(); rule.onNodeWithTag("where").performClick(); rule.onNodeWithText("78. ", substring = true).assertDoesNotExist(); shot("jump")
        androidx.test.espresso.Espresso.pressBack()
        rule.onNodeWithText("Display").performClick(); rule.onNodeWithText("Tajwid colour guide").performClick(); shot("guide")
        rule.onNodeWithText("Qalqalah").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w393dp-h852dp-night-420dpi") fun `dark theme`() { ready(); jumpTo("3"); shot("p003-dark"); rule.onNodeWithTag("view").performClick(); shot("a003-dark") }

    @Test fun `switching view while zoomed does not lock the pages`() {
        ready()
        rule.onAllNodesWithTag("page").onFirst().performTouchInput {
            pinch(center - Offset(50f, 0f), center - Offset(300f, 0f), center + Offset(50f, 0f), center + Offset(300f, 0f))
        }
        rule.onAllNodesWithTag("page").onFirst().performTouchInput { swipeRight() }; rule.waitForIdle()
        assertTrue("zoomed page moves, it does not turn", title().contains("Page 1 "))
        rule.onNodeWithTag("view").performClick(); rule.waitForIdle()
        rule.onAllNodesWithTag("ayat").onFirst().performTouchInput { swipeRight() }; rule.waitForIdle()
        assertTrue(title(), title().contains("Page 2 "))
    }

    @Test @Config(qualifiers = "w360dp-h640dp-320dpi") fun `the chosen ayah stays in view above its translation on a small phone`() {
        ready(); jumpTo("582")
        val page = rule.onNodeWithContentDescription("Page 582.", substring = true)
        page.performScrollTo()
        rule.onAllNodesWithTag("page").onFirst().performTouchInput { click(Offset(centerX, bottom - 40f)) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); shot("p582-small")
        val range = page.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("panel leaves less room than the page needs", range.maxValue() > 0f)
        assertEquals(range.maxValue(), range.value(), 60f)
    }

    @Test fun `every page keeps its ink inside the screen and its words apart`() {
        val w = 1080f; val h = 1800f; val margin = 38f; val pack = repo.uthmani.pack
        for (p in 1..604) {
            val g = layoutPage(p, w, h, margin, pack, repo.meta)
            g.words.forEach { assertTrue("page $p", it.x >= margin - 1 && it.x + it.run.advance * it.scaleX <= w - margin + 1) }
            g.words.groupBy { it.baseline }.values.forEach { line -> line.zipWithNext { a, b -> assertTrue("page $p overlap", b.x + b.run.advance * b.scaleX <= a.x + 1) } }
            // Marks can reach past a word's own width, so look at the drawn outlines too.
            g.words.forEach { word -> for (i in 0 until word.run.size) {
                val o = pack.outline(word.run.outlineId(i)); if (o.points.isEmpty()) continue
                val xs = o.points.filterIndexed { k, _ -> k % 2 == 0 }
                assertTrue("page $p ink", word.x + (word.run.x(i) + xs.min()) * word.scaleX >= 0 && word.x + (word.run.x(i) + xs.max()) * word.scaleX <= w)
            } }
            assertTrue(g.words.maxOf { it.baseline } < g.height)
        }
    }
}
