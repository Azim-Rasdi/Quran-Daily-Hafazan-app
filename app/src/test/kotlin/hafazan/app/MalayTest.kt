package hafazan.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On a phone in Malay the app is in Bahasa Malaysia, with nothing left in English. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ms-rMY-w393dp-h852dp-420dpi")
class MalayTest {
    private val fake = FakeReciter()
    init { newReciter = { fake } }
    @After fun back() { newReciter = ::MediaReciter }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun opened() = rule.waitUntil(20_000) { rule.onAllNodesWithTag("tab-Mushaf").fetchSemanticsNodes().isNotEmpty() }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
    private fun press(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }
    private fun pressBelow(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }
    private fun leave() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }

    private val english = Regex("\\b(the|this|these|that|and|of|to|from|with|you|your|is|are|it|not|page|pages|ayah|repeat|speed|listen|test|settings|more|close|translation|script|size|download|downloads|downloaded|delete|memorised|recited|revised|revision|next|previous|play|pause|text|hidden|view|choose|whole|start|begin|backup|save|restore|minutes?|today|colour|sources|less|on|off)\\b", RegexOption.IGNORE_CASE)
    private val seen = mutableSetOf<String>()

    /** Everything written or read aloud on the screen now. */
    private fun check(where: String) {
        val texts = rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + listOfNotNull(n.config.getOrNull(SemanticsActions.OnClick)?.label)
        }.toSet()
        assertTrue(where, texts.isNotEmpty()); seen += texts
        // Drawn by Android's own parts in the phone's language, for screen readers only.
        val left = texts.filter { t -> t !in setOf("Drag handle", "Close sheet") && english.containsMatchIn(t.replace("@quran.ws/text", "")) }
        assertEquals(where, emptyList<String>(), left)
    }

    @Test fun `hafazan is all in Malay`() {
        opened(); check("welcome"); shot("m-welcome", rule); tap("begin"); check("listen"); shot("m-listen", rule)
        tap("play"); check("reciting"); tap("repeat-portion"); check("portion"); tap("repeat-portion-1"); check("pass"); tap("repeat-ayah"); check("ayah"); tap("repeat-ayah-2"); check("endless"); shot("m-endless", rule); tap("speed"); check("speed"); leave()
        tap("main"); check("test"); shot("m-test", rule); tap("main"); check("memorised"); shot("m-next", rule); tap("previous"); check("previous"); shot("m-known", rule)
        tap("tab-Settings"); check("settings"); shot("m-settings", rule)
        val newer = """{"tag_name":"v99.0","assets":[{"browser_download_url":"https://github.com/Azim-Rasdi/Quran-Daily-Hafazan-app/releases/download/v99.0/a.apk"}]}"""
        for ((words, answer) in listOf<Pair<String, () -> String>>("apabila ada internet" to OfflineApp.none, "belum dibuka" to { throw NotThere("releases") }, "versi terkini" to { "{}" }, "Versi 99.0 sudah sedia" to { newer })) {
            askForLatest = answer; pressBelow("Semak versi baharu"); rule.waitUntil(20_000) { rule.onAllNodesWithText(words, substring = true).fetchSemanticsNodes().isNotEmpty() }; check(words)
        }
        pressBelow("Tandakan surah yang sudah dihafal"); check("tick"); leave()
        tap("tab-Settings"); pressBelow("Tulisan, saiz teks dan terjemahan"); check("display"); shot("m-display", rule)
        pressBelow("Panduan warna tajwid"); check("tajwid"); shot("m-tajwid", rule); leave()
        tap("tab-Settings"); pressBelow("Tulisan, saiz teks dan terjemahan"); pressBelow("Sumber dan lesen"); check("sources"); shot("m-sources", rule); leave()
        tap("tab-Settings"); pressBelow("Sandaran dan pemulihan"); check("backup"); shot("m-backup", rule); leave()
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(rule.activity)
        tap("tab-Settings"); pressBelow("Mishary Alafasy · tukar atau muat turun"); check("audio"); shot("m-audio", rule)
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("audio").fetchSemanticsNodes().any { it.config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f } } // the list is counted in the background
        rule.onNodeWithTag("audio").performScrollToNode(hasText("Juz 28")); check("downloads"); shot("m-downloads", rule)
    }

    @Test fun `the mushaf is all in Malay`() {
        opened(); tap("tab-Mushaf"); check("page"); shot("m-mushaf", rule); tap("where"); check("surahs"); press("Juz"); check("juz"); press("Halaman"); check("jump")
        rule.onNodeWithTag("pageField").performTextReplacement("604"); tap("go")
        press("Lagi"); check("menu"); shot("m-menu", rule); press("Tanda halaman ini sudah dihafal"); check("marked")
        tap("repeat"); check("repeat"); shot("m-repeat", rule); tap("repeat-3"); tap("play"); check("playing"); tap("range"); check("range"); shot("m-range", rule)
        for (b in listOf("AYAH", "SURAH", "JUZ")) { tap("by-$b"); check(b); if (b == "SURAH") { shot("m-surah", rule); tap("to-surah"); rule.onNodeWithText("114. ${QuranRepository.get(rule.activity).meta.surahs[113].en}").performClick(); rule.waitForIdle(); check("two surahs"); shot("m-surahs", rule) } }; tap("by-AYAH"); rule.onNodeWithTag("from-ayah").performTextReplacement("900"); check("no such ayah"); tap("from-surah"); check("surahs"); rule.onNodeWithText("Kembali").performClick(); rule.waitForIdle(); tap("by-PAGE")
        rule.onNodeWithTag("from").performTextReplacement("700"); check("wrong page"); rule.onNodeWithTag("from").performTextReplacement("602"); rule.onNodeWithTag("to").performTextReplacement("604"); tap("set-range"); tap("play"); shot("m-playing", rule); check("playing pages")
        tap("view"); check("ayah view"); shot("m-ayah", rule); tap("meanings"); check("no translation")
        rule.runOnUiThread { fake.problem = NO_AUDIO }; rule.waitForIdle(); check("no internet")
    }

    @Test fun `revision is all in Malay`() {
        opened(); tap("tab-Revision"); check("none"); shot("m-revision-none", rule)
        rule.runOnUiThread { ProgressStore(rule.activity).run { save(progress.mark(0, 200)) } }; rule.activityRule.scenario.recreate(); opened()
        check("pages"); shot("m-revision", rule); rule.onAllNodesWithTag("revise-1").onFirst().performClick(); rule.waitForIdle(); check("hidden"); shot("m-revise", rule); tap("hide"); check("shown"); tap("recited"); check("recited")
    }

    @Test fun `another language can be chosen, is remembered, and goes with a backup`() {
        opened(); tap("begin"); val old = Settings(rule.activity).export() - "language"
        tap("tab-Settings"); shot("m-language", rule); pressBelow("English"); rule.onNodeWithText("Order of juz").assertExists(); leave(); rule.onNodeWithText("Settings").assertExists(); rule.onNodeWithText("Revision").assertExists()
        assertEquals(Translation.MALAY, Settings(rule.activity).translation) // the meaning of the ayat is a separate choice
        rule.activityRule.scenario.recreate(); opened(); rule.onNodeWithText("Settings").assertExists(); assertEquals("ENGLISH", Settings(rule.activity).export()["language"])
        fun restored(from: Map<String, String>): Language { rule.runOnUiThread { Settings(rule.activity).import(from) }; rule.waitForIdle(); return language }
        assertEquals(Language.ENGLISH, restored(old)) // a backup from 0.5 has no language
        assertEquals(Language.MALAY, restored(old + ("language" to "PHONE"))); assertEquals(null, Settings(rule.activity).chosenLanguage); rule.onNodeWithText("Tetapan").assertExists()
    }

    @Test @Config(qualifiers = "en-rGB-w393dp-h852dp-420dpi") fun `on a phone in English the app is in English, and Malay can be chosen`() {
        opened(); rule.onNodeWithText("Settings").assertExists(); tap("tab-Settings"); pressBelow("Bahasa Malaysia"); leave(); check("chosen")
        rule.activityRule.scenario.recreate(); opened(); check("remembered")
        tap("tab-Settings"); pressBelow("Ikut bahasa telefon"); leave(); rule.onNodeWithText("Settings").assertExists()
    }

    @Test @Config(qualifiers = "fr-rFR-w393dp-h852dp-420dpi") fun `on a phone in any other language the app is in English`() { opened(); rule.onNodeWithText("Settings").assertExists() }

    @Test @Config(qualifiers = "ms-rMY-w360dp-h640dp-320dpi") fun `the longer words fit a small phone`() {
        opened(); rule.runOnUiThread { ProgressStore(rule.activity).run { save(progress.mark(QuranRepository.get(rule.activity).meta.wordsOfPage(604).first, QuranRepository.get(rule.activity).meta.wordCount).copy(begun = true)) } }; rule.activityRule.scenario.recreate(); opened(); tap("play"); tap("repeat-portion"); tap("repeat-portion-1"); tap("repeat-ayah"); tap("repeat-ayah-2"); shot("m-small", rule); tap("main"); tap("main"); tap("previous"); shot("m-small-known", rule); tap("tab-Mushaf"); tap("range")
        rule.onNodeWithTag("from").performTextReplacement("602"); rule.onNodeWithTag("to").performTextReplacement("604"); tap("set-range"); tap("repeat"); tap("repeat-3"); tap("speed"); tap("speed-2"); tap("play"); shot("m-small-mushaf", rule)
        tap("view"); shot("m-small-ayah", rule); tap("tab-Revision"); tap("revise-604"); shot("m-small-revise", rule)
    }

    @Test fun `every tajwid colour and month has a Malay name`() {
        opened(); val meta = QuranRepository.get(rule.activity).meta
        assertEquals(meta.legend.map { it.en }.toSet(), tajwidInMalay.keys)
        assertEquals("17 Ogo 2026", dateOf(java.time.LocalDate.of(2026, 8, 17).toEpochDay()))
    }
}
