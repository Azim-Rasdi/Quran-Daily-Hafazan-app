package hafazan.app

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import hafazan.core.Clip
import hafazan.core.ENDLESS
import hafazan.core.Qari
import java.io.File

/** What the screens need from a player. */
interface Reciter {
    /** The recording being played or paused, or null when there is none. */
    val now: Clip?
    val playing: Boolean
    /** Why nothing is heard, in words for the user. */
    val problem: String?
    /** 1 is the qari's own speed. The pitch does not change. */
    var speed: Float
    fun play(qari: Qari, clips: List<Clip>, start: Int = 0)
    fun pause()
    fun resume()
    fun stop()
    fun release()
}

/** Stops what belongs to one screen. Listening to a range of pages goes on. */
fun Reciter.hush() { if (now?.listening != true) stop() }

val NO_AUDIO get() = say("Not downloaded, no internet. Go on without it.", "Belum dimuat turun, tiada internet. Teruskan tanpanya.")

/** Talks to [PlaybackService], which goes on playing with the screen off. */
class MediaReciter(private val context: Context) : Reciter {
    override var now by mutableStateOf<Clip?>(null); private set
    override var playing by mutableStateOf(false); private set
    override var problem by mutableStateOf<String?>(null); private set
    private var connecting: ListenableFuture<MediaController>? = null
    private var player: MediaController? = null
    private var released = false

    private val listener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) = show(p)
        fun show(p: Player) {
            playing = p.playWhenReady && p.playbackState in listOf(Player.STATE_BUFFERING, Player.STATE_READY)
            now = if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) null else p.currentMediaItem?.let { Clip.decode(it.mediaId)?.second }
        }
        override fun onPlayerError(error: PlaybackException) {
            problem = if (error.errorCode in 2000..2999) NO_AUDIO else say("This recording could not be played.", "Rakaman ini tidak dapat dimainkan.")
        }
    }

    override var speed = 1f
        set(value) { field = value; player?.takeIf { it.isConnected }?.setPlaybackSpeed(value) }

    /** What to do once the service answers. Null when nothing was asked, or it was stopped before that. */
    private var wanted: ((MediaController) -> Unit)? = null

    // Opened again while listening went on without the screen: show it.
    init { if (PlaybackService.running) connect() }

    private fun connect() {
        if (connecting?.isDone == false) return
        connecting?.let(MediaController::releaseFuture)
        val f = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).setListener(object : MediaController.Listener {
            // Android ended the service: nothing is heard any more, and the next play connects again.
            override fun onDisconnected(c: MediaController) { if (player === c) { player = null; now = null; playing = false } }
        }).buildAsync()
        connecting = f; val main = Handler(Looper.getMainLooper()) // Context.mainExecutor is not in Android 8
        f.addListener({
            if (released) return@addListener
            val p = try { f.get() } catch (_: Exception) { wanted = null; problem = say("The player could not start.", "Pemain audio tidak dapat dimulakan."); return@addListener }
            player = p; p.addListener(listener); wanted?.invoke(p) ?: listener.show(p); wanted = null
        }, { main.post(it) })
    }

    private fun online() = context.getSystemService(ConnectivityManager::class.java).activeNetwork != null

    override fun play(qari: Qari, clips: List<Clip>, start: Int) {
        problem = null
        val files = AudioFiles.get(context)
        if (clips.isEmpty()) return
        if (!online() && clips.distinctBy { it.file }.any { !files.has(qari, it.file) }) { problem = NO_AUDIO; stop(); return }
        val begin = { p: MediaController ->
            p.setMediaItems(clips.map { MediaItem.Builder().setMediaId(it.encode(qari)).build() }, start, 0); p.setPlaybackSpeed(speed); p.prepare(); p.play()
        }
        player?.takeIf { it.isConnected }?.let(begin) ?: run { wanted = begin; connect() }
    }

    override fun pause() { player?.pause() }
    override fun resume() { player?.play() }
    override fun stop() { wanted = null; player?.run { stop(); clearMediaItems() }; now = null; playing = false }
    override fun release() { hush(); released = true; connecting?.let(MediaController::releaseFuture) }
}

/** The player itself: a downloaded file when there is one, otherwise the same recording online, kept in [heard] so that repeating it costs no more data. */
@OptIn(UnstableApi::class)
fun recitationPlayer(context: Context, heard: Cache): ExoPlayer = ExoPlayer.Builder(context)
    .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context,
        CacheDataSource.Factory().setCache(heard).setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory()).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR))))
    .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
    .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).build()

/** Turns the id sent by [MediaReciter] into something playable, or null if it is not ours. */
fun playable(id: String, context: Context): MediaItem? {
    val (qari, clip) = Clip.decode(id) ?: return null
    val files = AudioFiles.get(context)
    val uri = if (files.has(qari, clip.file)) files.file(qari, clip.file).toUri() else files.url(qari, clip.file).toUri()
    return MediaItem.Builder().setMediaId(id).setUri(uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(QuranRepository.get(context).reference(clip.ayah)).setArtist(qari.said).build()).build()
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private lateinit var heard: SimpleCache

    companion object {
        var running = false; private set
        /** For tests: told of every recording that begins, repeats included. */
        internal var watch: ((Clip) -> Unit)? = null
    }

    /** Stays on an ayah as often as its clip says, and begins a portion or range without end again. Hafazan lists its rounds itself, unless they are without end. */
    private inner class Rounds(val player: Player) : Player.Listener {
        private var round = 1
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            round = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) round + 1 else 1
            val clip = item?.let { Clip.decode(it.mediaId)?.second }
            clip?.let { watch?.invoke(it) }
            if (clip != null && clip.listening && clip.pass < clip.passes && player.currentMediaItemIndex == player.mediaItemCount - 1) addRound(clip)
            val stay = clip != null && clip.file == clip.ayah && (clip.rounds == ENDLESS || clip.listening && round < clip.rounds)
            player.repeatMode = if (stay) Player.REPEAT_MODE_ONE else if (clip?.passes == ENDLESS) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        }
    }
    /** At the last ayah of a range the next round is put behind it, so that a long range never waits in the player several times. */
    private fun Rounds.addRound(last: Clip) = player.run {
        val round = (0 until mediaItemCount).map(::getMediaItemAt).mapNotNull { i ->
            val (qari, c) = Clip.decode(i.mediaId) ?: return@mapNotNull null
            if (c.pass == last.pass) i.buildUpon().setMediaId(c.copy(pass = c.pass + 1).encode(qari)).build() else null
        }
        addMediaItems(round); removeMediaItems(0, currentMediaItemIndex)
    }
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate(); running = true
        heard = SimpleCache(File(cacheDir, "heard"), LeastRecentlyUsedCacheEvictor(100_000_000), StandaloneDatabaseProvider(this))
        val open = android.app.PendingIntent.getActivity(this, 0, android.content.Intent(this, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, recitationPlayer(this, heard).also { it.addListener(Rounds(it)) }).setSessionActivity(open).setCallback(object : MediaSession.Callback {
            override fun onAddMediaItems(s: MediaSession, c: MediaSession.ControllerInfo, items: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> =
                Futures.immediateFuture(items.mapNotNull { playable(it.mediaId, this@PlaybackService) }.toMutableList())
        }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session
    override fun onDestroy() { session?.run { player.release(); release() }; session = null; heard.release(); running = false; super.onDestroy() }
}
