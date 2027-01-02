package hafazan.app

import android.app.Application
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Replaced in tests, which have no real player. */
internal var newReciter: (Context) -> Reciter = ::MediaReciter

/** Keeps the player when the phone is turned, and stops it when the app is closed. */
class Voice(app: Application) : AndroidViewModel(app) {
    val reciter = newReciter(app)
    override fun onCleared() = reciter.release()
}

class MainActivity : ComponentActivity() {
    private val voice: Voice by viewModels()

    /** The phone's own bars and the window behind the app, to go with the pages. */
    private fun dress(dark: Boolean) {
        fun bar(light: Int, night: Int) = if (dark) SystemBarStyle.dark(night) else SystemBarStyle.light(light, night)
        enableEdgeToEdge(bar(Color.TRANSPARENT, Color.TRANSPARENT), bar(Color.argb(0xe6, 0xff, 0xff, 0xff), Color.argb(0x80, 0x1b, 0x1b, 0x1b)))
        window.setBackgroundDrawable((if (dark) Dark else Light).background.toArgb().toDrawable())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings = remember { Settings(applicationContext) }; val dark = settings.shade.dark()
            LaunchedEffect(dark) { dress(dark) }
            HafazanTheme(dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val repo by produceState<QuranRepository?>(null) { value = withContext(Dispatchers.IO) { QuranRepository.get(applicationContext) } }
                    val store = remember { ProgressStore(applicationContext) }
                    val updates = remember { Updates(applicationContext) }; val scope = rememberCoroutineScope()
                    LifecycleResumeEffect(updates) { val asking = scope.launch { updates.checkDaily() }; onPauseOrDispose { asking.cancel() } } // also when it comes back from the background
                    repo?.let { CompositionLocalProvider(LocalUpdates provides updates) { HafazanApp(it, settings, store, voice.reciter) } }
                }
            }
        }
    }
}
