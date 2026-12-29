package hafazan.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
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
    private fun holdPage(p: Int) = listeningClips(p..p, 1, meta).map { it.file }.also { l -> l.forEach { files.file(Q, it).run { parentFile!!.mkdirs(); writeBytes(MP3) } } }

    @Test fun `a range of pages is played as many rounds as chosen, from the chosen ayah`() {
        val page = holdPage(604); val r = MediaReciter(context); r.speed = 1.5f
        r.play(Q, listeningClips(604..604, 3, meta), true, 2); assertEquals(page.drop(2) + page + page, hear(r) { it.size >= 3 && r.now == null }); r.release()
    }

    @Test fun `a recording from the internet is fetched once however often it is repeated`() {
        val server = Server(); AudioFiles.use(AudioFiles(dir, meta, files.sizes, server.url))
        try { val r = MediaReciter(context); r.play(Q, clips(listOf(5), 1, meta), true); hear(r) { it.isNotEmpty() }; val t = System.currentTimeMillis()
            until("three rounds") { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); System.currentTimeMillis() - t > 1500 }
            assertTrue(r.playing); assertNull(r.problem); assertEquals(listOf("001006.mp3"), server.asked.toList()); r.stop(); r.release()
        } finally { server.stop() }
    }

    @Test fun `without end it goes on past the end`() {
        val page = holdPage(604); val r = MediaReciter(context); r.play(Q, listeningClips(604..604, 0, meta), true)
        assertEquals((page + page + page + page).take(page.size * 3 + 2), hear(r) { it.size == page.size * 3 + 2 }); r.stop(); r.release()
    }

    @Test fun `listening goes on when the screen is closed and is found again, a portion is not`() {
        holdPage(604); val r = MediaReciter(context); r.play(Q, listeningClips(604..604, 0, meta), true); until("playing") { r.playing && r.now != null }; r.release()
        val again = MediaReciter(context); until("found again") { again.playing && again.now?.listening == true }
        again.play(Q, clips(listOf(6230), 50, meta)); until("portion") { again.now?.listening == false }; again.release()
        val third = MediaReciter(context); repeat(30) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(2) }; assertNull(third.now); third.release()
    }

    @Test fun `the whole Quran can be asked for`() {
        for (a in listOf(0, 1)) files.file(Q, a).run { parentFile!!.mkdirs(); writeBytes(MP3) }
        val r = MediaReciter(context); val t = System.currentTimeMillis(); r.play(Q, listeningClips(1..604, 1, meta)); until("playing") { r.now?.file == 1 }
        println("whole Quran begins after ${System.currentTimeMillis() - t} ms"); r.stop(); r.release()
    }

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

private class FakeReciter : Reciter {
    override var now by mutableStateOf<Clip?>(null)
    override var playing by mutableStateOf(false)
    override var problem by mutableStateOf<String?>(null)
    var asked: Pair<Qari, List<Clip>>? = null; var released = false
    var round = false; override var speed = 1f
    override fun play(qari: Qari, clips: List<Clip>, round: Boolean, start: Int) { asked = qari to clips.drop(start); this.round = round; now = clips[start]; playing = true }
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
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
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
        rule.onNodeWithTag("todo").assertTextContains("Mishary Alafasy: ayah 3 · round 1 of 3"); shot("s3-follow", rule)
        tap("play"); assertFalse(fake.playing); assertTrue(fake.now != null); rule.onNodeWithContentDescription("Play Mishary Alafasy").assertIsDisplayed()
        tap("play"); assertTrue(fake.playing); tap("main"); assertNull(fake.now)
    }

    @Test fun `repeat and speed are set beside the play button, also while he recites`() {
        begin(); shot("s4-listen", rule); tap("play"); val once = fake.asked!!.second.size / 3; assertFalse(fake.round)
        tap("repeat-5"); assertEquals(once * 5, fake.asked!!.second.size); tap("repeat-0"); assertEquals(once, fake.asked!!.second.size); assertTrue(fake.round)
        tap("speed"); tap("speed-75"); assertEquals(.75f, fake.speed); assertTrue(fake.playing); shot("s4-repeat", rule)
        for (s in listOf(125, 150)) { tap("speed"); tap("speed-$s"); assertEquals(s / 100f, fake.speed) }
        rule.activityRule.scenario.recreate(); opened(); assertEquals(150, Settings(rule.activity).speed); assertEquals(0, ProgressStore(rule.activity).progress.plan.listen)
        tap("main"); tap("play"); assertFalse(fake.round); assertEquals(once, fake.asked!!.second.size)
    }

    @Test fun `one tapped ayah can be repeated alone`() {
        begin(); tap("view"); rule.onNodeWithContentDescription(repo.text[naba + 1]).performClick(); rule.waitForIdle(); shot("s4-from", rule)
        rule.onNodeWithTag("translation").assertIsDisplayed(); tap("this-ayah"); assertEquals(List(3) { naba + 1 }, fake.asked!!.second.map { it.file })
    }

    @Test fun `a range of pages or a juz is chosen, played and goes on in the background`() {
        opened(); tap("tab-Listen"); tap("range"); shot("s4-range", rule)
        rule.onNodeWithTag("from").performTextReplacement("604"); rule.onNodeWithTag("to").performTextReplacement("603"); rule.onNodeWithTag("set-range").assertIsNotEnabled()
        rule.onNodeWithTag("from").performTextReplacement("602"); tap("set-range"); tap("repeat-3"); tap("play")
        val (a, b) = repo.meta.ayatOnPage(602).first to repo.meta.ayatOnPage(603).last
        fake.asked!!.second.run { assertEquals(a, first().ayah); assertEquals(b, last().ayah); assertTrue(all { it.listening && it.rounds == 3 }) }; assertTrue(fake.round)
        rule.runOnUiThread { fake.now = fake.asked!!.second.last() }; rule.waitForIdle(); rule.onNodeWithText("Page 603 · Juz 30").assertIsDisplayed(); shot("s4-range-play", rule)
        // Another count goes on from the same ayah; so does every other tab, and turning the phone.
        tap("repeat-5"); assertEquals(b, fake.now!!.ayah); tap("tab-Mushaf"); tap("tab-Hafazan"); assertTrue(fake.playing); tap("begin"); assertTrue(fake.playing)
        rule.activityRule.scenario.recreate(); opened(); assertTrue(fake.playing); tap("tab-Listen"); tap("play"); assertFalse(fake.playing); assertEquals(b, fake.now!!.ayah)
        // Hafazan takes its place.
        tap("tab-Hafazan"); tap("play"); assertFalse(fake.now!!.listening); tap("tab-Listen"); assertNull(fake.now)
        tap("range"); rule.onNodeWithTag("ranges").performScrollToNode(hasText("Juz 1")); rule.onNodeWithText("Juz 1").performClick(); rule.waitForIdle()
        assertEquals(1..21, Settings(rule.activity).listen); assertEquals(5, Settings(rule.activity).listenTimes); tap("play"); assertEquals(0, fake.now!!.ayah)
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

    @Test fun `in the mushaf a tapped ayah plays if downloaded, and Play is there otherwise`() {
        hold(naba + 1); opened(); tap("tab-Mushaf"); tap("where"); rule.onNodeWithText("Page").performClick()
        rule.onNodeWithTag("pageField").performTextReplacement("582"); tap("go"); tap("view")
        rule.onNodeWithContentDescription(repo.text[naba + 1]).performClick(); rule.waitForIdle(); assertEquals(listOf(naba + 1), fake.asked!!.second.map { it.file })
        fake.asked = null; rule.onNodeWithContentDescription(repo.text[naba]).performClick(); rule.waitForIdle(); assertNull(fake.asked)
        shot("s3-mushaf", rule); tap("play"); assertEquals(listOf(0, naba), fake.asked!!.second.map { it.file })
    }
}
