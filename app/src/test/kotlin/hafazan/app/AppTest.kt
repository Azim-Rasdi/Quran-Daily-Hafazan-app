package hafazan.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import hafazan.core.Progress
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeRight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import androidx.compose.ui.graphics.toArgb
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

internal const val PHONE = "w393dp-h852dp-420dpi"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = PHONE)
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val repo by lazy { QuranRepository.get(rule.activity) }

    private fun opened() = rule.waitUntil(20_000) { rule.onAllNodesWithTag("tab-Mushaf").fetchSemanticsNodes().isNotEmpty() }
    private fun ready() { opened(); rule.onNodeWithTag("tab-Mushaf").performClick(); rule.waitForIdle() }
    private fun openDisplay() { rule.onNodeWithText("More").performClick(); rule.onNodeWithText("Display").performClick(); rule.waitForIdle() }
    private fun title() = rule.onNodeWithTag("where").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)!!.joinToString(" ") { it.text }
    private fun shot(name: String) = shot(name, rule)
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

    private fun staysLit(): Boolean {
        fun any(v: android.view.View): Boolean = v.keepScreenOn || v is android.view.ViewGroup && (0 until v.childCount).any { any(v.getChildAt(it)) }
        rule.waitForIdle(); return any(rule.activity.window.decorView)
    }

    @Test fun `the screen stays lit while the Quran is open, and only then`() {
        opened(); assertFalse("welcome", staysLit())
        rule.onNodeWithTag("tab-Mushaf").performClick(); assertTrue("mushaf page", staysLit())
        rule.onNodeWithTag("view").performClick(); assertTrue("mushaf ayat", staysLit())
        val ayah = repo.meta.wordsOfPage(604)
        rule.runOnUiThread { ProgressStore(rule.activity).run { save(progress.mark(ayah.first, ayah.second)) } }
        rule.activityRule.scenario.recreate(); opened()
        rule.onNodeWithTag("tab-Revision").performClick(); assertFalse("list of pages", staysLit())
        rule.onNodeWithTag("revise-604").performClick(); assertTrue("revision", staysLit())
        rule.onNodeWithTag("close").performClick(); assertFalse("closed again", staysLit())
        rule.onNodeWithTag("tab-Hafazan").performClick(); rule.waitForIdle()
        if (rule.onAllNodesWithTag("begin").fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithTag("begin").performClick()
        assertTrue("hafazan", staysLit())
    }

    /** Dark pages have light words on the phone's own bars. */
    private fun dark(): Boolean {
        rule.waitForIdle(); val v = rule.activity.window.decorView
        val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888); rule.runOnUiThread { v.draw(android.graphics.Canvas(b)) }
        val page = b.getPixel(4, v.height / 3); val dark = page == Dark.background.toArgb(); assertTrue("%x".format(page), dark || page == Light.background.toArgb())
        assertEquals(!dark, androidx.core.view.WindowCompat.getInsetsController(rule.activity.window, v).isAppearanceLightStatusBars); return dark
    }
    private fun choose(look: String) { rule.onNodeWithTag("tab-Settings").performClick(); rule.onNodeWithText(look).performScrollTo(); shot("look-$look"); rule.onNodeWithText(look).performClick(); androidx.test.espresso.Espresso.pressBack(); rule.waitForIdle() }

    @Test fun `dark or light can be chosen, is remembered, and goes with a backup`() {
        opened(); rule.onNodeWithTag("begin").performClick(); assertFalse(dark()); val old = Settings(rule.activity).export() - "shade"
        choose("Dark"); assertTrue(dark()); shot("look-dark")
        rule.activityRule.scenario.recreate(); opened(); assertTrue(dark()); assertEquals("DARK", Settings(rule.activity).export()["shade"])
        rule.runOnUiThread { Settings(rule.activity).import(old) }; assertEquals(Shade.DARK, Settings(rule.activity).shade) // an older backup says nothing of it
        rule.runOnUiThread { Settings(rule.activity).import(old + ("shade" to "LIGHT")) }; assertEquals(Shade.LIGHT, Settings(rule.activity).shade)
        choose("Follow the phone"); assertFalse(dark())
    }

    @Test @Config(qualifiers = "w393dp-h852dp-night-420dpi") fun `light can be chosen on a dark phone`() {
        opened(); rule.onNodeWithTag("begin").performClick(); assertTrue(dark()); choose("Light"); assertFalse(dark()); shot("look-light")
        choose("Follow the phone"); assertTrue(dark())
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
        openDisplay(); shot("display"); rule.onNodeWithText("IndoPak").performClick()
        androidx.test.espresso.Espresso.pressBack(); rule.waitForIdle()
        rule.onAllNodesWithTag("ayat").onFirst().assertIsDisplayed(); shot("a602-indopak")
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("view").performClick(); rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("there is no page view", substring = true).assertIsDisplayed()
    }

    @Test fun `sheets open`() {
        ready(); rule.onNodeWithTag("where").performClick(); rule.onNodeWithText("78. ", substring = true).assertDoesNotExist(); shot("jump")
        androidx.test.espresso.Espresso.pressBack()
        openDisplay(); rule.onNodeWithText("Tajwid colour guide").performClick(); shot("guide")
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
        rule.onAllNodesWithTag("page").onFirst().performTouchInput { swipeUp() }; rule.waitForIdle()
        rule.onAllNodesWithTag("page").onFirst().performTouchInput { click(Offset(centerX, bottom - 40f)) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); shot("p582-small")
        val range = page.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("panel leaves less room than the page needs", range.maxValue() > 0f)
        assertEquals(range.maxValue(), range.value(), 60f)
    }

    private val file get() = File(rule.activity.filesDir, "progress.json")
    private fun saved() = Progress.parse(file.readText())
    private fun text(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().let { n -> (listOf(n) + n.children).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString(" ") { it.text } }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
    private fun seen(what: String) = rule.onAllNodes(hasContentDescription(what, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test fun `listen, test, on to the next portion and back to the one before`() {
        opened(); shot("t-welcome"); tap("begin"); rule.onNodeWithTag("previous").assertIsNotEnabled()
        assertTrue(text("today"), text("today").contains("Page 582 · Part 1 of 3")); assertTrue(!seen("Text hidden")); assertEquals("Test ›", text("main")); shot("t-listen")
        tap("main"); assertTrue(seen("Text hidden")); assertEquals("Memorised, next ›", text("main")); shot("t-test")
        // Closing the app keeps the place.
        rule.activityRule.scenario.recreate(); opened(); assertEquals("Memorised, next ›", text("main"))
        tap("step-Listen"); assertEquals("Test ›", text("main")); assertTrue(!seen("Text hidden")); tap("step-Test")
        tap("main"); assertTrue(text("today").contains("Part 2 of 3")); assertEquals("Test ›", text("main")); val known = saved().memorised; assertEquals(1, known.size); shot("t-next")
        tap("previous"); assertTrue(text("today").contains("Part 1 of 3")); rule.onNodeWithTag("forget").assertIsDisplayed(); shot("t-previous")
        tap("forget"); assertEquals(0, rule.onAllNodesWithTag("undo").fetchSemanticsNodes().size); tap("main"); tap("main"); tap("previous")
        tap("main"); assertEquals("Next ›", text("main")); assertTrue(seen("Text hidden")); tap("main"); assertTrue(text("today").contains("Part 2 of 3")); assertEquals(known, saved().memorised)
        tap("previous"); tap("forget"); assertTrue(text("today").contains("Part 1 of 3")); assertEquals(0, saved().memorised.size); for (gone in listOf("forget", "undo")) assertEquals(gone, 0, rule.onAllNodesWithTag(gone).fetchSemanticsNodes().size)
    }

    @Test fun `undo gives the portion back at its test`() {
        opened(); tap("begin"); tap("step-Test"); tap("main"); tap("undo")
        assertTrue(text("today").contains("Part 1 of 3")); assertEquals("Memorised, next ›", text("main")); assertEquals(0, saved().memorised.size)
    }

    @Test fun `in page view a hidden ayah opens when tapped and closes when tapped again`() {
        opened(); tap("begin"); tap("step-Test"); assertTrue(seen("Text hidden"))
        // The first ayah is on the first text line, at the right of the page.
        val g = rule.onNodeWithTag("page").fetchSemanticsNode().size
        val box = layoutPage(582, g.width.toFloat(), g.height.toFloat(), 14 * rule.density.density, repo.uthmani.pack, repo.meta).let { p -> p.box(p.words.first { it.ayah == repo.meta.surahs[77].firstAyah }) }
        fun press() { rule.onNodeWithTag("page").performTouchInput { click(box.center) }; rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
        // Whether letters are drawn at that word.
        fun written(): Boolean {
            val b = screen(rule); val at = rule.onNodeWithTag("page").fetchSemanticsNode().positionInRoot + box.center
            val seen = (-20..20).flatMap { x -> (-20..20).map { y -> android.graphics.Color.luminance(b.getPixel((at.x + x).toInt(), (at.y + y).toInt())) } }
            return seen.count { it < .1f } > 20
        }
        assertTrue(!written()); press(); shot("t-peek"); assertTrue(written()); press(); assertTrue(!written())
    }

    @Test fun `ayah view hides and reveals too, and its text can be made larger`() {
        opened(); tap("begin"); tap("view"); tap("step-Test")
        rule.onNodeWithContentDescription("Ayah 1. Text hidden.").performClick(); rule.waitForIdle(); shot("t-ayah-peek")
        assertTrue(!seen("Ayah 1. Text hidden.")); assertTrue(seen("Ayah 2. Text hidden."))
        tap("step-Listen"); val before = rule.onNodeWithContentDescription(repo.text[repo.meta.surahs[77].firstAyah + 1]).fetchSemanticsNode().size.height
        rule.onNodeWithTag("tab-Settings").performClick(); rule.onNodeWithText("Script, text size and translation").performScrollTo().performClick()
        repeat(9) { rule.onNodeWithTag("size+").performScrollTo(); if (it < 5) tap("size+") }
        assertEquals("200%", text("size=")); shot("t-size-sheet"); androidx.test.espresso.Espresso.pressBack(); rule.waitForIdle(); tap("tab-Hafazan"); shot("t-size-200")
        assertEquals(200, Settings(rule.activity).textSize)
        rule.onNodeWithTag("ayat").performScrollToNode(hasContentDescription(repo.text[repo.meta.surahs[77].firstAyah + 1]))
        val after = rule.onNodeWithContentDescription(repo.text[repo.meta.surahs[77].firstAyah + 1]).fetchSemanticsNode().size.height
        assertTrue("$before to $after", after >= before * 2 - 2)
    }

    @Test fun `ticking a surah skips it, and start here moves the portion`() {
        opened(); rule.onNodeWithText("Tick memorised surahs").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("ticks").performScrollToNode(hasTestTag("tick-78")); tap("tick-78"); shot("t-tick")
        androidx.test.espresso.Espresso.pressBack(); tap("begin")
        assertTrue(text("today"), text("today").contains("Page 583"))
        tap("tab-Mushaf"); jumpTo("562"); rule.onNodeWithText("More").performClick(); shot("t-more"); rule.onNodeWithText("Start hafazan here").performClick(); rule.waitForIdle()
        assertTrue(text("today"), text("today").contains("Page 562 · Part 1"))
        tap("tab-Mushaf"); rule.onNodeWithText("More").performClick(); rule.onNodeWithText("Page memorised").performClick(); rule.waitForIdle()
        assertTrue(title(), title().contains("Memorised")); tap("tab-Hafazan"); assertTrue(text("today").contains("Page 563"))
    }

    @Test fun `removing what a session memorised asks first`() {
        opened(); tap("begin"); tap("step-Test"); tap("main"); rule.onNodeWithTag("tab-Settings").performClick()
        rule.onNodeWithText("Tick memorised surahs").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithTag("ticks").performScrollToNode(hasTestTag("tick-78")); tap("tick-78"); tap("tick-78")
        rule.onNodeWithText("Remove An-Naba", substring = true).assertIsDisplayed(); rule.onNodeWithText("Keep").performClick(); rule.waitForIdle()
        assertTrue(saved().memorised.any { it.day != null })
    }

    @Test fun `a damaged file falls back to the copy and is kept`() {
        opened(); tap("begin"); val dir = rule.activity.filesDir
        val good = Progress(begun = true).mark(0, 50, 5); File(dir, "progress.yesterday.json").writeText(good.toJson()); file.writeText("{broken")
        val store = ProgressStore(rule.activity); assertEquals(good, store.progress); assertTrue(store.notice!!.contains("copy"))
        assertEquals("{broken", dir.listFiles()!!.single { it.name.startsWith("progress.unreadable") }.readText()); assertEquals(good, saved())
        File(dir, "progress.yesterday.json").writeText("x"); file.writeText("")
        val fresh = ProgressStore(rule.activity); assertEquals(Progress(), fresh.progress); assertTrue(fresh.notice!!.contains("kept"))
    }

    @Test fun `a change that cannot be saved is reported, not lost or crashed on`() {
        opened(); val dir = rule.activity.filesDir; val store = ProgressStore(rule.activity)
        file.delete(); File(dir, "progress.json").mkdir(); File(dir, "progress.json/x").writeText("") // writing here now fails
        store.save(Progress(begun = true).mark(0, 9))
        assertTrue(store.progress.isMemorised(0, 9)); assertTrue(store.notice!!.contains("could not be saved"))
        File(dir, "progress.json").deleteRecursively()
    }

    @Test fun `the copy holds the day before`() {
        opened(); tap("begin"); val old = saved(); file.setLastModified(System.currentTimeMillis() - 86_400_000)
        val store = ProgressStore(rule.activity); store.save(old.mark(0, 9)); store.save(old.mark(0, 20))
        assertEquals(old, Progress.parse(File(rule.activity.filesDir, "progress.yesterday.json").readText()))
    }

    @Test @Config(qualifiers = "w360dp-h640dp-320dpi") fun `a small phone keeps the current ayah and the buttons in view`() {
        opened(); rule.onNodeWithTag("begin").performScrollTo(); tap("begin")
        rule.runOnUiThread { }; tap("main"); rule.onNodeWithTag("main").assertIsDisplayed(); rule.onNodeWithTag("step-Test").assertIsDisplayed(); shot("t-small")
    }

    @Test @Config(qualifiers = "w393dp-h852dp-night-420dpi") fun `today in the dark theme`() { opened(); tap("begin"); tap("main"); shot("t-dark") }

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

/** Saves what is on the screen, when asked to with SHOTS. */
internal fun shot(name: String, rule: androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>) {
    val dir = System.getProperty("shots").orEmpty(); if (dir.isEmpty()) return
    File(dir, "$name.png").outputStream().use { screen(rule).compress(Bitmap.CompressFormat.PNG, 100, it) }
}

internal fun screen(rule: androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>): Bitmap {
    rule.waitForIdle()
    val views = org.robolectric.util.ReflectionHelpers.getField<List<android.view.View>>(
        Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null), "mViews")
    val v = views.last(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
    rule.runOnUiThread { v.draw(Canvas(b)) }
    return b
}
