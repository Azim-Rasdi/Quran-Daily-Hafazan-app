package hafazan.app

import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.media3.test.utils.robolectric.ShadowMediaCodecConfig
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import hafazan.core.By
import hafazan.core.Passage
import hafazan.core.ayahAt
import hafazan.core.AudioSizes
import hafazan.core.Clip
import hafazan.core.Qari
import hafazan.core.clips
import hafazan.core.listeningClips
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** One second of silence: 38 MPEG frames, 128 kbit/s, 44.1 kHz. */
private val MP3 = ByteArray(417 * 38).also { b -> repeat(38) { f -> byteArrayOf(-1, -5, -112, 0).copyInto(b, f * 417) } }
private val Q = Qari.ALAFASY

private class Server {
    val asked = CopyOnWriteArrayList<String>()
    @Volatile var answer: (String) -> Pair<Int, ByteArray> = { 200 to MP3 }
    @Volatile var cutOff: String? = null
    @Volatile var slow = 0L
    private val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    init {
        thread(isDaemon = true) { while (true) { val c = try { socket.accept() } catch (_: IOException) { break }; thread(isDaemon = true) { c.use(::serve) } } }
    }
    private fun serve(c: Socket) = try {
        val lines = c.getInputStream().bufferedReader(); val name = lines.readLine().split(' ')[1].substringAfterLast('/'); while (lines.readLine().isNotEmpty()) Unit
        asked += name; val (code, body) = answer(name); val out = c.getOutputStream()
        out.write("HTTP/1.1 $code X\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(body, 0, body.size / 2); out.flush(); Thread.sleep(slow)
        if (name != cutOff) out.write(body, body.size / 2, body.size - body.size / 2)
        out.flush()
    } catch (_: IOException) { }
    val url = "http://127.0.0.1:${socket.localPort}"
    fun stop() = socket.close()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DownloadTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val server = Server()
    private val dir = File(context.noBackupFilesDir, "audio")
    private val sizes = AudioSizes.read(context.assets.open("audio/sizes.bin").use { it.readBytes() })
    private fun files() = AudioFiles(dir, QuranRepository.get(context).meta, sizes, server.url)
    private fun kept() = File(dir, Q.folder).list().orEmpty().toList()

    @After fun stop() { AudioFiles.use(null); server.stop() }

    @Test fun `a whole recording is kept and found again`() = runBlocking {
        val f = files(); f.fetch(Q, 5); assertTrue(f.has(Q, 5)); assertTrue(MP3.contentEquals(f.file(Q, 5).readBytes()))
        f.fetch(Q, 5); assertEquals(1, server.asked.size); assertTrue(files().has(Q, 5)); assertEquals(1, f.version.value)
    }

    @Test fun `a cut off, refused or false recording leaves nothing`() = runBlocking {
        fun fails(ayah: Int) = try { runBlocking { files().fetch(Q, ayah) }; false } catch (_: IOException) { true }
        server.cutOff = "001006.mp3"; assertTrue(fails(5)); assertEquals(emptyList<String>(), kept())
        server.answer = { 200 to "<html>Log in to this Wi-Fi</html>".toByteArray() }; assertTrue(fails(6))
        server.answer = { 503 to ByteArray(3) }; assertTrue(fails(6)); assertEquals(emptyList<String>(), kept())
    }

    @Test fun `two downloads that need the same basmalah do not spoil it`() = runBlocking {
        server.slow = 300; val f = files()
        listOf(1, 2).map { async(Dispatchers.IO) { f.fetch(Q, 0) } }.awaitAll()
        assertTrue(MP3.contentEquals(f.file(Q, 0).readBytes())); assertEquals(listOf("001001.mp3"), kept())
    }

    @Test fun `a file left half written when the phone went off is removed`() {
        File(dir, Q.folder).mkdirs(); File(dir, "${Q.folder}/001002.mp3.part").writeText("half")
        val f = files(); assertFalse(f.has(Q, 1)); assertEquals(emptyList<String>(), kept())
    }

    private fun work(juz: Int) = runBlocking { TestListenableWorkerBuilder<DownloadWorker>(context, workDataOf("qari" to Q.name, "juz" to juz)).build().doWork() }

    @Test fun `a juz stopped half way goes on where it was`() {
        val f = files(); AudioFiles.use(f); val wanted = f.wanted(29).size
        server.cutOff = "070001.mp3"; assertEquals(ListenableWorker.Result.retry(), work(29))
        val before = f.missing(Q, 29).size; assertTrue(before in 1 until wanted); assertTrue(f.has(Q, 0))
        server.asked.clear(); server.cutOff = null; assertEquals(ListenableWorker.Result.success(), work(29))
        assertEquals(before, server.asked.size); assertEquals(0, f.missing(Q, 29).size); assertEquals(wanted, kept().size)
    }

    @Test fun `a busy server is tried again, a missing recording is reported`() {
        AudioFiles.use(files()); server.answer = { 429 to ByteArray(3) }; assertEquals(ListenableWorker.Result.retry(), work(30))
        server.answer = { 404 to ByteArray(3) }; val r = work(30)
        assertTrue(r is ListenableWorker.Result.Failure); assertTrue(r.outputData.getString("why")!!.contains("001001.mp3"))
    }

    @Test fun `deleting a juz leaves the others and their basmalah`() = runBlocking {
        val f = files(); val a = f.wanted(30).last(); val b = f.wanted(29).last(); for (i in listOf(0, a, b)) f.fetch(Q, i)
        f.delete(Q, 30); assertFalse(f.has(Q, a)); assertTrue(f.has(Q, b)); assertTrue(f.has(Q, 0))
        f.delete(Q, 29); assertEquals(emptyList<String>(), kept())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerTest {
    @get:Rule val codecs: ShadowMediaCodecConfig = ShadowMediaCodecConfig.withAllDefaultSupportedCodecs()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dir = File(context.noBackupFilesDir, "audio")
    private val meta = QuranRepository.get(context).meta
    private val files = AudioFiles(dir, meta, AudioSizes.read(context.assets.open("audio/sizes.bin").use { it.readBytes() }), "http://127.0.0.1:1")
    private val service = Robolectric.buildService(PlaybackService::class.java)

    @Before fun start() {
        AudioFiles.use(files)
        val s = service.create().get(); val name = ComponentName(context, PlaybackService::class.java)
        shadowOf(context as android.app.Application).setComponentNameAndServiceForBindService(name, s.onBind(Intent("androidx.media3.session.MediaSessionService")))
    }
    @After fun stop() { service.destroy(); AudioFiles.use(null) }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!done()) { if (System.currentTimeMillis() > end) throw AssertionError("never: $what"); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(2) }
    }

    @Test fun `plays the basmalah and each repeat in order through the service, then stops`() {
        val ikhlas = meta.surahs[111].firstAyah
        for (i in listOf(0, ikhlas)) files.file(Q, i).run { parentFile!!.mkdirs(); writeBytes(MP3) }
        val r = MediaReciter(context); val want = clips(listOf(ikhlas), 2, meta); val heard = mutableListOf<Clip>()
        r.play(Q, want)
        until("finished, heard $heard, ${r.problem}") { r.now?.let { if (heard.lastOrNull() != it) heard += it }; heard.size == want.size && r.now == null }
        assertEquals(want, heard); assertFalse(r.playing); assertNull(r.problem); r.release()
    }

    @Test fun `pausing keeps the place and stopping clears it`() {
        files.file(Q, 5).run { parentFile!!.mkdirs(); writeBytes(MP3) }
        val r = MediaReciter(context); r.play(Q, clips(listOf(5), 5, meta)); until("playing") { r.playing && r.now != null }
        r.pause(); until("paused") { !r.playing }; assertEquals(5, r.now!!.file); r.resume(); until("resumed") { r.playing }
        r.stop(); assertNull(r.now); assertFalse(r.playing); r.release()
    }

    private fun hear(r: MediaReciter, enough: (List<Int>) -> Boolean): List<Int> {
        // One entry for each time a recording begins, also when the same one begins again.
        val heard = mutableListOf<Int>(); var before: Clip? = null
        until("enough, heard $heard, ${r.problem}") { if (r.now != before) { r.now?.let { heard += it.file }; before = r.now }; enough(heard) }
        return heard
    }
    private fun holdPage(p: Int) = listeningClips(meta.ayatOnPage(p), 1, meta).map { it.file }.also { l -> l.forEach { files.file(Q, it).run { parentFile!!.mkdirs(); writeBytes(MP3) } } }

    @Test fun `a repeated recording from the internet is fetched once`() {
        val server = Server(); AudioFiles.use(AudioFiles(dir, meta, files.sizes, server.url))
        try { val r = MediaReciter(context); r.play(Q, listOf(Clip(5, 5, 1, 0))); hear(r) { it.isNotEmpty() }; val t = System.currentTimeMillis()
            until("three rounds") { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); System.currentTimeMillis() - t > 1500 }
            assertTrue(r.playing); assertNull(r.problem); assertEquals(listOf("001006.mp3"), server.asked.toList()); r.stop(); r.release()
        } finally { server.stop() }
    }

    /** What the player itself begins, repeats included, which the app does not see. */
    private fun begun(play: (MediaReciter) -> Unit, enough: (MediaReciter, List<Int>) -> Boolean): List<Int> {
        val heard = mutableListOf<Int>(); val r = MediaReciter(context); r.speed = 1.5f
        PlaybackService.watch = { heard += it.file }
        try { play(r); until("enough, heard $heard, ${r.problem}") { enough(r, heard) } } finally { PlaybackService.watch = null; r.stop(); r.release() }
        return heard
    }

    @Test fun `each ayah of the pages is repeated before the next, the basmalah is not`() {
        val page = holdPage(604); val want = page.flatMap { f -> List(if (f == 0) 1 else 3) { f } }
        assertEquals(want.drop(1), begun({ it.play(Q, listeningClips(meta.ayatOnPage(604), 3, meta), 1) }) { r, h -> h.size >= want.size - 1 && r.now == null })
    }

    @Test fun `a range is heard as often as set, its ayat as often as set, and knows its round`() {
        val ayat = 6230..6232; for (a in ayat) files.file(Q, a).run { parentFile!!.mkdirs(); writeBytes(MP3) }; files.file(Q, 0).writeBytes(MP3)
        fun file(c: Clip) = c.file
        val clips = listeningClips(ayat, 2, meta, 3); val once = clips.flatMap { c -> List(if (c.file == c.ayah) 2 else 1) { c.file } }; val passes = mutableListOf<Int>()
        val h = begun({ it.play(Q, clips) }) { r, _ -> r.now?.let { if (passes.lastOrNull() != it.pass) passes += it.pass }; r.now == null && passes.isNotEmpty() }
        assertEquals(once + once + once, h); assertEquals(listOf(1, 2, 3), passes)
        // One ayah alone, and a range entered in its second round.
        assertEquals(List(3) { 6231 }, begun({ it.play(Q, listeningClips(6231..6231, 1, meta, 3)) }) { r, h -> h.size >= 3 && r.now == null })
        assertEquals(listOf(6231, 6232).plus(clips.map(::file)), begun({ r -> listeningClips(ayat, 1, meta, 3, 2).let { l -> r.play(Q, l, l.indexOfFirst { it.file == 6231 }) } }) { r, h -> h.size >= 2 && r.now == null })
        assertEquals(clips.map(::file) + clips.map(::file), begun({ it.play(Q, listeningClips(ayat, 1, meta, 0)) }) { _, h -> h.size >= 2 * clips.size }.take(2 * clips.size))
    }

    @Test fun `without end it stays on the ayah until told to go on`() {
        val page = holdPage(604); var told = false // 0 stands for the basmalah
        val h = begun({ it.play(Q, listeningClips(meta.ayatOnPage(604), 0, meta)) }) { r, h -> if (h.size == 6 && !told) { told = true; r.play(Q, listeningClips(meta.ayatOnPage(604), 0, meta), 2) }; h.size == 9 }
        assertEquals(listOf(0) + List(5) { page[1] } + List(3) { page[2] }, h)
    }

    @Test fun `a portion without end begins again`() {
        val ayat = listOf(6230, 6231).onEach { files.file(Q, it).run { parentFile!!.mkdirs(); writeBytes(MP3) } }
        fun portion(rounds: Int) = ayat.map { Clip(it, it, 1, rounds, passes = 0) }
        assertEquals(ayat + ayat + ayat, begun({ it.play(Q, portion(1)) }) { _, h -> h.size >= 6 }.take(6))
    }

    @Test fun `listening goes on when the screen is closed and is found again, a portion is not`() {
        holdPage(604); val r = MediaReciter(context); r.play(Q, listeningClips(meta.ayatOnPage(604), 0, meta)); until("playing") { r.playing && r.now != null }; r.release()
        val again = MediaReciter(context); until("found again") { again.playing && again.now?.listening == true }
        again.play(Q, clips(listOf(6230), 50, meta)); until("portion") { again.now?.listening == false }; again.release()
        val third = MediaReciter(context); repeat(30) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(2) }; assertNull(third.now); third.release()
    }

    @Test fun `the whole Quran can be asked for`() {
        for (a in listOf(0, 1)) files.file(Q, a).run { parentFile!!.mkdirs(); writeBytes(MP3) }
        val r = MediaReciter(context); val t = System.currentTimeMillis(); r.play(Q, listeningClips(meta.ayahs.indices, 1, meta)); until("playing") { r.now?.file == 1 }
        println("whole Quran begins after ${System.currentTimeMillis() - t} ms"); r.stop(); r.release()
    }

    private fun wait(ms: Int) = repeat(ms / 20) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(2) }

    @Test @Config(sdk = [26]) fun `plays on the oldest Android the app installs on`() {
        files.file(Q, 5).run { parentFile!!.mkdirs(); writeBytes(MP3) }
        val r = MediaReciter(context); r.play(Q, clips(listOf(5), 5, meta)); until("playing, ${r.problem}") { r.playing && r.now?.file == 5 }; r.stop(); r.release()
    }

    @Test fun `stopped before the player is ready, nothing is heard later`() {
        files.file(Q, 5).run { parentFile!!.mkdirs(); writeBytes(MP3) }
        val r = MediaReciter(context); r.play(Q, clips(listOf(5), 5, meta)); r.hush(); wait(1000); assertNull(r.now); assertFalse(r.playing)
        r.play(Q, clips(listOf(5), 5, meta)); until("playing afterwards") { r.playing && r.now?.file == 5 }; r.stop(); r.release()
    }

    @Test fun `when Android ends the player the screen no longer says it is playing`() {
        files.file(Q, 5).run { parentFile!!.mkdirs(); writeBytes(MP3) }
        val r = MediaReciter(context); r.play(Q, clips(listOf(5), 50, meta)); until("playing") { r.playing && r.now != null }
        service.destroy(); wait(1000); assertFalse(r.playing); assertNull(r.now); r.release()
    }

    /** A second one would keep its own, older progress and could save it over the newer. */
    @Test fun `there is only ever one screen of the app`() = assertEquals(android.content.pm.ActivityInfo.LAUNCH_SINGLE_TASK,
        context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0).launchMode)

    @Test fun `an unreachable recording says so`() {
        val r = MediaReciter(context); r.play(Q, clips(listOf(5), 1, meta)); until("problem") { r.problem != null }
        assertEquals(NO_AUDIO, r.problem); r.release()
    }

    /** Only with REAL_AUDIO set: every qari's own files, downloaded, checked and played through. */
    @Test fun `real recordings download and play`() {
        assumeTrue(System.getenv("REAL_AUDIO") != null)
        val ikhlas = meta.surahs[111].firstAyah; val real = AudioFiles(dir, meta, files.sizes); AudioFiles.use(real)
        for (q in Qari.entries) {
            for (a in listOf(0, ikhlas)) { runBlocking { real.fetch(q, a) }; assertEquals("$q", real.sizes.of(q, a).toLong(), real.file(q, a).length()) }
            val r = MediaReciter(context); val want = clips(listOf(ikhlas), 1, meta); val heard = mutableListOf<Clip>(); r.play(q, want)
            until("$q $heard ${r.problem}") { r.now?.let { if (heard.lastOrNull() != it) heard += it }; heard.size == want.size && r.now == null }
            assertNull("$q", r.problem); r.release()
        }
    }

    @Test fun `offline it says so at once`() {
        shadowOf(context.getSystemService(android.net.ConnectivityManager::class.java)).setDefaultNetworkActive(false)
        shadowOf(context.getSystemService(android.net.ConnectivityManager::class.java)).setActiveNetworkInfo(null)
        val r = MediaReciter(context); r.play(Q, clips(listOf(5), 1, meta)); assertEquals(NO_AUDIO, r.problem); assertNull(r.now)
    }
}

internal class FakeReciter : Reciter {
    override var now by mutableStateOf<Clip?>(null)
    override var playing by mutableStateOf(false)
    override var problem by mutableStateOf<String?>(null)
    var asked: Pair<Qari, List<Clip>>? = null; var released = false
    override var speed = 1f
    override fun play(qari: Qari, clips: List<Clip>, start: Int) { asked = qari to clips.drop(start); now = clips[start]; playing = true }
    override fun pause() { playing = false }
    override fun resume() { playing = true }
    override fun stop() { now = null; playing = false }
    override fun release() { released = true }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-420dpi")
class AudioScreenTest {
    private val fake = FakeReciter()
    init { newReciter = { fake } }
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<MainActivity>(StandardTestDispatcher()) // The counted downloads reach the screen on the main thread, as on a phone.
    private val repo by lazy { QuranRepository.get(rule.activity) }
    private val naba by lazy { repo.meta.surahs[77].firstAyah }

    @Before fun work() { WorkManagerTestInitHelper.initializeTestWorkManager(rule.activity) }
    @After fun back() { newReciter = ::MediaReciter; AudioFiles.use(null) }

    private fun opened() = rule.waitUntil(20_000) { rule.onAllNodesWithTag("tab-Mushaf").fetchSemanticsNodes().isNotEmpty() }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
    private fun begin() { opened(); tap("begin") }
    private fun hold(vararg ayat: Int) = AudioFiles.get(rule.activity).let { f -> ayat.forEach { a -> f.file(Q, a).run { parentFile!!.mkdirs(); writeBytes(MP3) } } }
    private fun openAudio() {
        rule.onNodeWithTag("tab-Mushaf").performClick(); rule.onNodeWithText("More").performClick(); rule.onNodeWithText("Qari and downloads").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("audio").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun row(tag: String) { rule.waitUntil(10_000) { try { rule.onNodeWithTag("audio").performScrollToNode(hasTestTag(tag)); true } catch (_: AssertionError) { false } } }

    @Test fun `listening follows the ayah, and the next step stops it`() {
        begin(); tap("play"); assertEquals(Q, fake.asked!!.first); assertEquals(Clip(0, naba, 1, 3), fake.asked!!.second.first())
        rule.onNodeWithTag("todo").assertTextContains("Mishary Alafasy: basmalah"); shot("s3-listen", rule)
        rule.runOnUiThread { fake.now = fake.asked!!.second.first { it.file == naba + 2 } }; rule.waitForIdle()
        rule.onNodeWithTag("todo").assertTextContains("Mishary Alafasy: ayah 3 · 1 of 3"); shot("s3-follow", rule)
        tap("play"); assertFalse(fake.playing); assertTrue(fake.now != null); rule.onNodeWithContentDescription("Play Mishary Alafasy").assertIsDisplayed()
        tap("play"); assertTrue(fake.playing); tap("main"); assertNull(fake.now)
    }

    @Test fun `repeat and speed are set beside the play button, also while he recites`() {
        begin(); shot("s4-listen", rule); tap("play"); assertEquals(listOf(0, naba, naba, naba, naba + 1), fake.asked!!.second.take(5).map { it.file })
        rule.runOnUiThread { fake.now = fake.asked!!.second.first { it.file == naba + 2 } }; rule.waitForIdle()
        tap("repeat-ayah"); shot("s9-ayah", rule); tap("repeat-ayah-0"); assertEquals(listOf(naba + 2, naba + 3, naba + 4), fake.asked!!.second.take(3).map { it.file }) // the same ayah goes on
        rule.onNodeWithTag("todo").assertTextContains("Mishary Alafasy: ayah 3"); shot("s9-once", rule)
        tap("repeat-ayah"); tap("repeat-ayah-1"); assertEquals(List(3) { naba + 2 } + (naba + 3), fake.asked!!.second.take(4).map { it.file })
        tap("repeat-ayah"); tap("repeat-ayah-2"); assertEquals(naba + 2, fake.now!!.file); tap("next-ayah"); assertEquals(naba + 3, fake.now!!.file)
        tap("speed"); tap("speed-0"); assertEquals(.75f, fake.speed); assertTrue(fake.playing); shot("s4-repeat", rule)
        for (i in 2..3) { tap("speed"); tap("speed-$i"); assertEquals(SPEEDS[i] / 100f, fake.speed) }
        rule.activityRule.scenario.recreate(); opened(); assertEquals(150, Settings(rule.activity).speed); assertEquals(0, ProgressStore(rule.activity).progress.plan.listen)
        tap("main"); tap("play"); assertTrue(fake.asked!!.second.all { it.rounds == 1 })
    }

    @Test fun `the settings are a tab, and a look at them does not stop the hafazan`() {
        begin(); tap("play"); val now = fake.now!!; assertEquals(0, rule.onAllNodesWithTag("version").fetchSemanticsNodes().size)
        tap("tab-Settings"); rule.onNodeWithTag("version").assertExists(); assertEquals(now, fake.now); shot("n-settings", rule)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); rule.onNodeWithTag("todo").assertTextContains("Mishary Alafasy", substring = true); assertEquals(now, fake.now); shot("n-hafazan", rule)
        tap("tab-Settings"); tap("tab-Revision"); assertEquals(null, fake.now)
    }

    private fun hears(c: Clip) { rule.runOnUiThread { fake.now = c }; rule.waitForIdle() }
    private fun can(tag: String, yes: Boolean) = rule.onNodeWithTag(tag).run { if (yes) assertIsEnabled() else assertIsNotEnabled() }

    @Test fun `in hafazan the ayah buttons stay in the portion`() {
        begin(); can("previous-ayah", false); can("next-ayah", false); tap("play"); can("previous-ayah", false) // on the first
        val ayat = fake.asked!!.second.map { it.ayah }.distinct(); val end = ayat.last()
        for (a in ayat.drop(1)) { tap("next-ayah"); assertEquals(Clip(a, a, 1, 3), fake.now) }
        can("next-ayah", false); tap("previous-ayah"); assertEquals(end - 1, fake.now!!.ayah); shot("v11-hafazan", rule)
        // Heard more than once, its first ayah follows its last.
        tap("repeat-portion"); tap("repeat-portion-1"); hears(Clip(end, end, 2, 3, pass = 2, passes = 3)); tap("next-ayah"); assertEquals(naba to 3, fake.now!!.ayah to fake.now!!.pass)
        hears(Clip(end, end, 1, 3, pass = 3, passes = 3)); can("next-ayah", false)
        tap("repeat-portion"); tap("repeat-portion-2"); hears(Clip(end, end, 1, 3, passes = 0)); tap("next-ayah"); assertEquals(naba, fake.now!!.ayah)
        // Also in the test, and when the pieces begin elsewhere.
        tap("main"); can("next-ayah", false); tap("play"); tap("next-ayah"); assertEquals(Clip(naba + 1, naba + 1, 1, 1), fake.now)
    }

    @Test fun `in the mushaf the ayah buttons go through the whole Quran when nothing is set`() {
        opened(); tap("tab-Mushaf"); jump(582); can("next-ayah", false); tap("play"); val first = repo.meta.ayatOnPage(582).first
        tap("previous-ayah"); assertEquals(first - 1, fake.now!!.ayah); rule.onNodeWithTag("where").assertTextContains("Page 581", substring = true)
        tap("next-ayah"); assertEquals(first, fake.now!!.ayah); rule.onNodeWithTag("where").assertTextContains("Page 582", substring = true); shot("v11-mushaf", rule)
        assertEquals(repo.meta.ayatOnPage(582).last, fake.asked!!.second.last().ayah) // and goes on from there
        // Within chosen pages they stop at the ends.
        tap("range"); rule.onNodeWithTag("from").performTextReplacement("582"); rule.onNodeWithTag("to").performTextReplacement("583"); tap("set-range"); tap("play")
        tap("next-ayah"); assertEquals(Passage(By.PAGE, 582, 583), Settings(rule.activity).listen); assertEquals(repo.meta.ayatOnPage(583).last, fake.asked!!.second.last().ayah)
        val end = repo.meta.ayatOnPage(583).last; hears(Clip(end, end, 1, 1, true)); can("next-ayah", false); tap("range"); rule.onNodeWithText("The page that is open").performClick(); rule.waitForIdle()
        tap("play"); hears(Clip(end, end, 1, 1, true)); rule.runOnUiThread { fake.stop() }; rule.waitForIdle() // finished
        tap("next-ayah"); assertEquals(end + 1, fake.now!!.ayah); assertEquals(null, Settings(rule.activity).listen); rule.onNodeWithTag("where").assertTextContains("Page 584", substring = true)
        jump(604); tap("play"); hears(Clip(6235, 6235, 1, 1, true)); can("next-ayah", false); can("previous-ayah", true)
        jump(1); tap("play"); hears(Clip(0, 0, 1, 1, true)); can("previous-ayah", false); can("next-ayah", true)
    }

    @Test fun `the portion is repeated as chosen, also while he recites`() {
        begin(); tap("repeat-portion"); shot("s9-portion", rule); tap("repeat-portion-1"); tap("play"); val all = fake.asked!!.second
        assertEquals(3, all.count { it.file == 0 }); assertEquals(3, all.last().pass)
        rule.runOnUiThread { fake.now = all.first { it.file == naba + 2 && it.pass == 2 } }; rule.waitForIdle()
        rule.onNodeWithTag("todo").assertTextContains("Mishary Alafasy: ayah 3 · 1 of 3 · portion 2/3"); shot("s9-pass", rule)
        tap("repeat-ayah"); tap("repeat-ayah-0"); assertEquals(Clip(naba + 2, naba + 2, 1, 1, pass = 2, passes = 3), fake.now) // the same place goes on
        tap("repeat-portion"); tap("repeat-portion-2"); assertEquals(0, fake.now!!.passes); assertEquals(naba + 2, fake.now!!.file)
        rule.activityRule.scenario.recreate(); opened(); assertEquals(0, ProgressStore(rule.activity).progress.plan.again)
        tap("main"); tap("play"); assertTrue(fake.asked!!.second.all { it.passes == 1 }) // a test is heard once
    }

    @Test fun `listening can begin at a tapped ayah`() {
        begin(); tap("view"); rule.onNodeWithContentDescription(repo.text[naba + 1]).performClick(); rule.waitForIdle(); shot("s4-from", rule)
        rule.onNodeWithTag("translation").assertIsDisplayed(); tap("from-here"); assertEquals(List(3) { naba + 1 } + (naba + 2), fake.asked!!.second.take(4).map { it.file })
    }

    private fun jump(p: Int) { tap("where"); rule.onNodeWithText("Page").performClick(); rule.onNodeWithTag("pageField").performTextReplacement("$p"); tap("go") }

    @Test fun `in the mushaf pages or a juz are played, and go on in other tabs`() {
        opened(); tap("tab-Mushaf"); jump(50); tap("range"); shot("s4-range", rule)
        rule.onNodeWithTag("from").performTextReplacement("604"); rule.onNodeWithTag("to").performTextReplacement("603"); rule.onNodeWithTag("set-range").assertIsNotEnabled()
        rule.onNodeWithTag("from").performTextReplacement("602"); tap("set-range"); rule.onNodeWithTag("where").assertTextContains("Page 602", substring = true)
        tap("repeat"); shot("s5-repeat", rule); tap("repeat-1"); tap("play")
        val a = repo.meta.ayatOnPage(602).first; val b = repo.meta.ayatOnPage(603).first; val end = repo.meta.ayatOnPage(603).last
        fake.asked!!.second.run { assertEquals(a, first().ayah); assertEquals(end, last().ayah); assertTrue(all { it.listening && it.rounds == 3 }) }
        fun hears(ayah: Int) { rule.runOnUiThread { fake.now = fake.now!!.copy(file = ayah, ayah = ayah) }; rule.waitForIdle() }
        hears(b); rule.onNodeWithTag("where").assertTextContains("Page 603", substring = true); shot("s5-play", rule)
        tap("repeat"); tap("repeat-2"); assertEquals(b, fake.now!!.ayah); assertEquals(5, fake.now!!.rounds) // the same ayah, another count
        jump(10); hears(b + 1); rule.onNodeWithTag("where").assertTextContains("Page 10", substring = true) // reading elsewhere is not disturbed
        tap("tab-Hafazan"); tap("begin"); assertTrue(fake.playing); rule.activityRule.scenario.recreate(); opened(); assertTrue(fake.playing)
        tap("play"); assertFalse(fake.now!!.listening) // hafazan takes its place
        tap("tab-Mushaf"); assertNull(fake.now); tap("range"); tap("by-JUZ"); rule.onNodeWithTag("ranges").performScrollToNode(hasText("Juz 1")); rule.onNodeWithText("Juz 1").performClick(); rule.waitForIdle()
        assertEquals(Passage(By.JUZ, 1, 1), Settings(rule.activity).listen); tap("play"); assertEquals(repo.meta.ayatOnPage(10).first, fake.now!!.ayah)
    }

    /** Looks for surah [n] further down the list. */
    private fun pickSurah(tag: String, n: Int) {
        tap(tag); val row = rule.onAllNodes(hasText("$n. ${repo.meta.surahs[n - 1].en}"))
        for (i in 1..40) { if (row.fetchSemanticsNodes().any { it.boundsInRoot.height > 100 }) break; rule.onNodeWithTag("surah-list").performTouchInput { swipeUp(durationMillis = 1500) }; rule.mainClock.advanceTimeBy(3000); rule.waitForIdle() } // a tap while it glides only stops it
        row[0].performClick(); rule.waitForIdle(); rule.onNodeWithTag("surah-list").assertDoesNotExist()
    }

    @Test fun `ayat from one surah into another are a range, and the buttons stay in it`() {
        val a = repo.meta.ayahAt(112, 3)!!; val b = repo.meta.ayahAt(113, 2)!!
        opened(); tap("tab-Mushaf"); tap("range"); tap("by-AYAH"); pickSurah("from-surah", 112); pickSurah("to-surah", 113); shot("v12-ayah", rule)
        rule.onNodeWithTag("from-ayah").performTextReplacement("5"); rule.onNodeWithTag("wrong").assertTextContains("has ayat 1 to 4", substring = true); rule.onNodeWithTag("set-range").assertIsNotEnabled()
        rule.onNodeWithTag("from-ayah").performTextReplacement("3"); rule.onNodeWithTag("to-ayah").performTextReplacement("2"); rule.onNodeWithTag("source").assertTextContains("4 ayat", substring = true); tap("set-range")
        rule.onNodeWithTag("where").assertTextContains("Page 604", substring = true); tap("again"); shot("v12-again", rule); tap("again-1"); tap("repeat"); tap("repeat-1"); tap("play")
        assertEquals(listOf(a, a + 1, 0, a + 2, b), fake.asked!!.second.map { it.file }); assertTrue(fake.asked!!.second.all { it.rounds == 3 && it.passes == 3 && it.pass == 1 })
        can("previous-ayah", false); repeat(3) { tap("next-ayah") }; assertEquals(b, fake.now!!.ayah); shot("v12-mushaf", rule)
        tap("next-ayah"); assertEquals(a to 2, fake.now!!.ayah to fake.now!!.pass); rule.onNodeWithTag("again").assertTextContains("2/3")
        tap("repeat"); tap("repeat-0"); assertEquals(a to 2, fake.now!!.ayah to fake.now!!.pass) // the same place goes on
        hears(Clip(b, b, 1, 1, true, 3, 3)); can("next-ayah", false); tap("again"); tap("again-3"); assertEquals(0, fake.now!!.passes); tap("next-ayah"); assertEquals(a, fake.now!!.ayah)
        rule.activityRule.scenario.recreate(); opened(); Settings(rule.activity).run { assertEquals(Passage(By.AYAH, a, b), listen); assertEquals(1 to 0, listenTimes to listenAgain) }
    }

    @Test fun `one surah or several are a range`() {
        opened(); tap("tab-Mushaf"); tap("range"); tap("by-SURAH"); shot("v12-surah", rule); pickSurah("from-surah", 93); tap("set-range"); tap("play")
        fun heard() = fake.asked!!.second.let { it.first().ayah to it.last().ayah }
        val duha = repo.meta.surahs[92]; assertEquals(duha.firstAyah to duha.firstAyah + 10, heard()); rule.onNodeWithTag("range").assertTextContains(duha.en)
        tap("range"); pickSurah("to-surah", 114); tap("set-range"); assertNull(fake.now); tap("play"); assertEquals(duha.firstAyah to 6235, heard()); shot("v12-surahs", rule)
        assertEquals(Passage(By.SURAH, 93, 114), Settings(rule.activity).listen)
        // An ayah outside it can still be played on purpose, and then its page is what is played.
        jump(1); tap("view"); rule.onNodeWithContentDescription(repo.text[2]).performClick(); rule.waitForIdle(); tap("from-here"); assertEquals(2, fake.now!!.ayah); assertNull(Settings(rule.activity).listen)
    }

    @Test fun `a surah is alone until the second box is tapped`() {
        fun box(text: String) = rule.onNodeWithTag("to-surah").assertTextContains(text, substring = true)
        fun set() = Settings(rule.activity).listen
        // Page 604 has three surahs, but only the first is offered.
        opened(); tap("tab-Mushaf"); jump(604); tap("range"); tap("by-SURAH"); box("Tap to add"); rule.onNodeWithTag("source").assertTextContains("4 ayat", substring = true)
        rule.onNodeWithText("The page that is open").performClick(); rule.waitForIdle(); jump(1); tap("range"); tap("by-SURAH")
        pickSurah("from-surah", 18); box("Tap to add"); shot("v13-alone", rule); tap("set-range"); assertEquals(Passage(By.SURAH, 18, 18), set())
        tap("play"); assertEquals(110, fake.asked!!.second.map { it.ayah }.distinct().size)
        tap("range"); box("Tap to add"); pickSurah("to-surah", 20); box("20. "); shot("v13-several", rule); tap("set-range"); assertEquals(Passage(By.SURAH, 18, 20), set())
        // Another first surah is alone again, and so is one chosen in both boxes.
        tap("range"); box("20. "); pickSurah("from-surah", 19); box("Tap to add"); pickSurah("to-surah", 21); box("21. "); pickSurah("to-surah", 19); box("Tap to add"); tap("set-range"); assertEquals(Passage(By.SURAH, 19, 19), set())
    }

    @Test fun `the cross makes it one surah again in one tap`() {
        fun told(text: String) = rule.onNodeWithTag("source").assertTextContains(text, substring = true)
        fun crosses() = rule.onAllNodesWithTag("one-surah").fetchSemanticsNodes().size
        val kahf = repo.meta.surahs[17].en; val taha = repo.meta.surahs[19].en
        opened(); tap("tab-Mushaf"); tap("range"); tap("by-SURAH"); pickSurah("from-surah", 18); assertEquals(0, crosses()); told("$kahf only · 110 ayat")
        pickSurah("to-surah", 20); told("$kahf to $taha · 3 surahs · 343 ayat"); shot("v14-several", rule); tap("one-surah")
        rule.onNodeWithTag("surah-list").assertDoesNotExist(); rule.onNodeWithTag("to-surah").assertTextContains("Tap to add", substring = true); assertEquals(0, crosses()); told("$kahf only"); shot("v14-alone", rule)
        tap("set-range"); assertEquals(Passage(By.SURAH, 18, 18), Settings(rule.activity).listen)
        // The ayah way always has two ends, and nothing follows the last surah.
        tap("range"); tap("by-AYAH"); assertEquals(0, crosses()); tap("by-SURAH"); pickSurah("from-surah", 114); rule.onNodeWithTag("to-surah").assertDoesNotExist()
    }

    @Test fun `what was set in an older version is kept`() {
        opened(); val prefs = rule.activity.getSharedPreferences("display", 0)
        for ((old, new) in listOf("3 9 5" to Triple(Passage(By.PAGE, 3, 9), 5, 1), "0 0 3" to Triple(null, 3, 1), "AYAH 5 9/0/3" to Triple(Passage(By.AYAH, 5, 9), 0, 3), "/3/5" to Triple(null, 3, 5), "SURAH 9 900/1/1" to Triple(null, 1, 1), "9 9" to Triple(null, 1, 1))) {
            prefs.edit().putString("listen", old).commit(); Settings(rule.activity).run { assertEquals(old, new, Triple(listen, listenTimes, listenAgain)) }
        }
    }

    @Test fun `play is for the open page at first, pauses, goes on, and begins again after the end`() {
        opened(); tap("tab-Mushaf"); jump(604); tap("play"); val page = repo.meta.ayatOnPage(604)
        fake.asked!!.second.run { assertEquals(page.first, first().ayah); assertEquals(page.last, last().ayah); assertEquals(1, first().rounds) }
        tap("play"); assertFalse(fake.playing); tap("play"); assertTrue(fake.playing)
        rule.runOnUiThread { fake.now = Clip(page.first + 2, page.first + 2, 1, 1, true) }; rule.waitForIdle(); rule.runOnUiThread { fake.stop() }; rule.waitForIdle()
        tap("play"); assertEquals(page.first + 2, fake.now!!.ayah)
        rule.runOnUiThread { fake.now = Clip(page.last, page.last, 1, 1, true) }; rule.waitForIdle(); rule.runOnUiThread { fake.stop() }; rule.waitForIdle()
        tap("play"); assertEquals(page.first, fake.now!!.ayah)
        tap("play"); jump(603); tap("play"); assertEquals(repo.meta.ayatOnPage(603).first, fake.now!!.ayah)
    }

    @Test fun `turning the phone does not end the recitation`() {
        begin(); tap("play"); rule.activityRule.scenario.recreate(); opened(); assertFalse(fake.released); assertTrue(fake.playing)
    }

    @Test fun `without audio the reason is shown and every step still works`() {
        begin(); rule.runOnUiThread { fake.problem = NO_AUDIO }; rule.waitForIdle()
        rule.onNodeWithTag("problem").assertIsDisplayed(); shot("s3-offline", rule)
        tap("main"); tap("main")
        assertTrue(ProgressStore(rule.activity).progress.isMemorised(repo.meta.wordsOfAyah(naba).first, repo.meta.wordsOfAyah(naba).second))
    }

    @Test fun `changing qari waits for the next portion unless restarted`() {
        begin(); tap("main"); openAudio(); shot("s3-audio", rule)
        rule.onNodeWithText("Mahmoud Khalil al-Husary").performClick(); rule.waitForIdle(); row("restart"); shot("s3-change", rule)
        rule.onNodeWithTag("restart").performClick(); rule.waitForIdle()
        androidx.test.espresso.Espresso.pressBack(); tap("tab-Hafazan"); tap("play"); assertEquals(Qari.HUSARY, fake.asked!!.first)
    }

    @Test fun `a juz can be asked for, waits for Wi-Fi, and can be stopped`() {
        begin(); openAudio(); row("get-30"); rule.onNodeWithTag("audio-30").assertTextContains("54 MB")
        rule.onNodeWithTag("get-30").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("waiting for Wi-Fi", substring = true)).fetchSemanticsNodes().isNotEmpty() }; shot("s3-waiting", rule)
        rule.onNodeWithTag("get-30").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("54 MB")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `in ayah view one button hides and shows the translation, a tapped ayah still tells its meaning`() {
        fun lines() = rule.onAllNodesWithTag("meaning", useUnmergedTree = true).fetchSemanticsNodes().size
        opened(); tap("tab-Mushaf"); assertEquals(0, rule.onAllNodesWithTag("meanings").fetchSemanticsNodes().size)
        jump(582); tap("view"); assertTrue(lines() > 0); shot("s5-meaning", rule); tap("meanings"); assertEquals(0, lines()); shot("s5-no-meaning", rule)
        rule.onNodeWithContentDescription(repo.text[naba + 1]).performClick(); rule.waitForIdle(); rule.onNodeWithTag("translation").assertIsDisplayed()
        rule.activityRule.scenario.recreate(); opened(); tap("tab-Hafazan"); tap("begin"); assertEquals(0, lines()); tap("meanings"); assertTrue(lines() > 0)
        rule.runOnUiThread { Settings(rule.activity).use(Translation.HIDDEN) }; rule.activityRule.scenario.recreate(); opened(); assertEquals(0, lines()); tap("meanings"); assertTrue(lines() > 0)
    }

    @Test fun `in the mushaf a tapped ayah opens without disturbing, and plays from there`() {
        opened(); tap("tab-Mushaf"); jump(582); tap("view"); tap("play"); val now = fake.now
        rule.onNodeWithContentDescription(repo.text[naba + 1]).performClick(); rule.waitForIdle(); assertEquals(now, fake.now); shot("s3-mushaf", rule)
        tap("from-here"); assertEquals(naba + 1, fake.now!!.ayah); assertEquals(0, rule.onAllNodesWithTag("from-here").fetchSemanticsNodes().size)
    }
}
