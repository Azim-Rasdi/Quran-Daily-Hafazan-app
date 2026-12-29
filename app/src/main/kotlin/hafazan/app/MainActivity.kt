package hafazan.app

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            HafazanTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val settings = remember { Settings(applicationContext) }
                    val repo by produceState<QuranRepository?>(null) { value = withContext(Dispatchers.IO) { QuranRepository.get(applicationContext) } }
                    val store = remember { ProgressStore(applicationContext) }
                    repo?.let { HafazanApp(it, settings, store, voice.reciter) }
                }
            }
        }
    }
}
