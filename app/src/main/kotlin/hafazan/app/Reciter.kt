package hafazan.app

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import hafazan.core.Clip
import hafazan.core.Qari

/** What the screens need from a player. */
interface Reciter {
    /** The recording being played or paused, or null when there is none. */
    val now: Clip?
    val playing: Boolean
    /** Why nothing is heard, in words for the user. */
    val problem: String?
    fun play(qari: Qari, clips: List<Clip>)
    fun pause()
    fun resume()
    fun stop()
    fun release()
}

const val NO_AUDIO = "Not downloaded, no internet. Go on without it."

/** Talks to [PlaybackService], which goes on playing with the screen off. */
class MediaReciter(private val context: Context) : Reciter {
    override var now by mutableStateOf<Clip?>(null); private set
    override var playing by mutableStateOf(false); private set
    override var problem by mutableStateOf<String?>(null); private set
    private var connecting: ListenableFuture<MediaController>? = null
    private var player: MediaController? = null
    private var released = false

    private val listener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) {
            playing = p.playWhenReady && p.playbackState in listOf(Player.STATE_BUFFERING, Player.STATE_READY)
            now = if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) null else p.currentMediaItem?.let { Clip.decode(it.mediaId)?.second }
        }
        override fun onPlayerError(error: PlaybackException) {
            problem = if (error.errorCode in 2000..2999) NO_AUDIO else "This recording could not be played."
        }
    }

    private fun connected(then: (MediaController) -> Unit) {
        player?.let { if (it.isConnected) { then(it); return } }
        val f = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
        connecting?.let(MediaController::releaseFuture); connecting = f
        f.addListener({
            if (released || connecting !== f) return@addListener
            val p = try { f.get() } catch (_: Exception) { problem = "The player could not start."; return@addListener }
            player = p; p.addListener(listener); then(p)
        }, context.mainExecutor)
    }

    private fun online() = context.getSystemService(ConnectivityManager::class.java).activeNetwork != null

    override fun play(qari: Qari, clips: List<Clip>) {
        problem = null
        val files = AudioFiles.get(context)
        if (clips.isEmpty()) return
        if (!online() && clips.any { !files.has(qari, it.file) }) { problem = NO_AUDIO; stop(); return }
        connected { p -> p.setMediaItems(clips.map { MediaItem.Builder().setMediaId(it.encode(qari)).build() }); p.prepare(); p.play() }
    }

    override fun pause() { player?.pause() }
    override fun resume() { player?.play() }
    override fun stop() { player?.run { stop(); clearMediaItems() }; now = null; playing = false }
    override fun release() { stop(); released = true; connecting?.let(MediaController::releaseFuture) }
}

/** The player itself: a downloaded file when there is one, otherwise the same recording online. */
fun recitationPlayer(context: Context): ExoPlayer = ExoPlayer.Builder(context)
    .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
    .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).build()

/** Turns the id sent by [MediaReciter] into something playable, or null if it is not ours. */
fun playable(id: String, context: Context): MediaItem? {
    val (qari, clip) = Clip.decode(id) ?: return null
    val files = AudioFiles.get(context)
    val uri = if (files.has(qari, clip.file)) files.file(qari, clip.file).toUri() else files.url(qari, clip.file).toUri()
    return MediaItem.Builder().setMediaId(id).setUri(uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(QuranRepository.get(context).reference(clip.ayah)).setArtist(qari.label).build()).build()
}

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val open = android.app.PendingIntent.getActivity(this, 0, android.content.Intent(this, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, recitationPlayer(this)).setSessionActivity(open).setCallback(object : MediaSession.Callback {
            override fun onAddMediaItems(s: MediaSession, c: MediaSession.ControllerInfo, items: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> =
                Futures.immediateFuture(items.mapNotNull { playable(it.mediaId, this@PlaybackService) }.toMutableList())
        }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session
    override fun onDestroy() { session?.run { player.release(); release() }; session = null; super.onDestroy() }
}
