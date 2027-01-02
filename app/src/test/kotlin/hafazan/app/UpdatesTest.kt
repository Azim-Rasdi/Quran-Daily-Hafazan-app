package hafazan.app

import android.app.Application
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** No test asks the real GitHub. */
class OfflineApp : Application() { override fun onCreate() { super.onCreate(); askForLatest = none } companion object { val none: () -> String = { throw IOException("offline") } } }

private const val APK = "https://github.com/Azim-Rasdi/Quran-Daily-Hafazan-app/releases/download/v99.0/daily-hafazan-99.0.apk"
private fun release(v: String) = """{"tag_name":"v$v","assets":[{"browser_download_url":"${APK.replace("99.0", v)}"}]}"""

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = PHONE)
class UpdatesTest {
    private val asked = AtomicInteger()
    @Volatile private var answer: () -> String = { release("99.0") }
    init { newReciter = { FakeReciter() }; askForLatest = { asked.incrementAndGet(); answer() } }
    @After fun back() { newReciter = ::MediaReciter }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>(StandardTestDispatcher())

    private fun count(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun until(what: () -> Boolean) = rule.waitUntil(20_000) { what() }
    private fun settings() { until { count("tab-Mushaf") > 0 }; rule.onNodeWithTag("tab-Settings").performClick(); rule.waitForIdle() }
    /** Without scrolling there, which never ends with this dispatcher. */
    private fun press(tag: String) = rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
    private val installed get() = rule.activity.packageManager.getPackageInfo(rule.activity.packageName, 0).versionName!!

    @Test fun `a new version is told by itself, once a day, and its link opens the browser`() {
        until { count("news") > 0 }; shot("u-badge", rule); settings()
        rule.onNodeWithTag("version").assertTextContains("Daily Hafazan $installed"); rule.onNodeWithTag("update-state").assertTextContains("Version 99.0 is ready", substring = true); shot("u-new", rule)
        rule.onNodeWithTag("update").performClick(); rule.waitForIdle()
        shadowOf(rule.activity).nextStartedActivity.let { assertEquals(Intent.ACTION_VIEW, it.action); assertEquals(APK, it.dataString) }
        answer = OfflineApp.none; rule.activityRule.scenario.recreate(); until { count("news") > 0 }; rule.waitForIdle(); assertEquals(1, asked.get())
    }

    @Test fun `a card on the hafazan tab tells it until it is closed, and again for the next version`() {
        until { count("update-card") > 0 }; rule.onNodeWithTag("update-card-title").assertTextContains("New version: 99.0"); shot("u-card-welcome", rule)
        rule.onNodeWithTag("update").performClick(); rule.waitForIdle(); assertEquals(APK, shadowOf(rule.activity).nextStartedActivity.dataString)
        press("begin"); rule.waitForIdle(); assertEquals(1, count("update-card")); shot("u-card", rule)
        for (tab in listOf("Mushaf", "Revision")) { rule.onNodeWithTag("tab-$tab").performClick(); rule.waitForIdle(); assertEquals(tab, 0, count("update-card")) }
        rule.onNodeWithTag("tab-Hafazan").performClick(); rule.waitForIdle(); rule.onNodeWithTag("close-update").performClick(); rule.waitForIdle()
        assertEquals(0, count("update-card")); assertEquals(1, count("news")); shot("u-card-closed", rule)
        rule.activityRule.scenario.recreate(); until { count("news") > 0 }; rule.waitForIdle(); assertEquals(0, count("update-card"))
        settings(); assertEquals(1, count("update")) // it can still be downloaded there
        answer = { release("99.1") }; comeBackOnAnotherDay(); until { asked.get() == 2 }; rule.onNodeWithTag("tab-Hafazan").performClick(); until { count("update-card") > 0 }
        rule.onNodeWithTag("update-card-title").assertTextContains("New version: 99.1")
    }

    private fun comeBackOnAnotherDay() {
        rule.activity.getSharedPreferences("updates", 0).edit().putLong("day", 1).commit(); comeBack()
    }
    private fun comeBack() { rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED); rule.waitForIdle() }

    @Test fun `it looks again when the app is opened from the background, once a day`() {
        val mine = installed; answer = { release(mine) }; until { asked.get() == 1 }; until { rule.activity.getSharedPreferences("updates", 0).getLong("day", 0) > 1 }; comeBack(); assertEquals(1, asked.get()); assertEquals(0, count("update-card"))
        answer = { release("99.0") }; comeBackOnAnotherDay(); until { count("update-card") > 0 }; assertEquals(2, asked.get())
    }

    @Test @Config(qualifiers = "ms-rMY-w360dp-h640dp-night-320dpi") fun `the card fits a small phone in Malay and in the dark`() {
        until { count("update-card") > 0 }; press("begin"); rule.waitForIdle(); rule.onNodeWithTag("update-card-title").assertTextContains("Versi baharu: 99.0")
        rule.onNodeWithTag("main").assertIsDisplayed(); rule.onNodeWithTag("update").assertIsDisplayed(); shot("u-card-malay", rule)
    }

    @Test fun `when asked it says what it found, also that it could not look`() {
        until { asked.get() == 1 && count("news") > 0 }; settings()
        rule.runOnUiThread { rule.activity.getSharedPreferences("updates", 0).edit().clear().commit() }; answer = { throw IOException("offline") }
        rule.activityRule.scenario.recreate(); settings(); assertEquals(0, count("news")); assertEquals(0, count("update-state")) // silent by itself
        fun said(text: String) { press("check"); until { runCatching { rule.onNodeWithTag("update-state").assertTextContains(text, substring = true) }.isSuccess } }
        said("Try again when there is internet"); answer = { throw NotThere("releases") }; said("not open to the public")
        answer = { "<html>" }; said("latest version"); answer = { release(installed) }; said("latest version"); shot("u-latest", rule); answer = { release("0.1") }; said("latest version"); assertEquals(0, count("update"))
        answer = { release("99.0") }; press("check"); until { count("update") > 0 }
    }
}
