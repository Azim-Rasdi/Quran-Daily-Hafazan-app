package hafazan.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource

enum class Tab(val label: String, val icon: Int) { TODAY("Today", R.drawable.tab_today), MUSHAF("Mushaf", R.drawable.tab_mushaf) }

@Composable
fun HafazanApp(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val kept = rememberSaveableStateHolder()
    Column {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
            kept.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.TODAY -> TodayScreen(repo, settings, store, reciter) { page -> settings.showPage(page); kept.removeState(Tab.MUSHAF); tab = Tab.MUSHAF }
                    Tab.MUSHAF -> MushafScreen(repo, settings, store, reciter) { tab = Tab.TODAY }
                }
            }
        }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Tab.entries.forEach { t ->
                NavigationBarItem(tab == t, { if (tab != t) reciter.stop(); tab = t }, { Icon(painterResource(t.icon), null) }, Modifier.testTag("tab-${t.label}"), label = { Text(t.label) })
            }
        }
    }
    store.notice?.let { AlertDialog(store::noticeSeen, { TextButton(store::noticeSeen) { Text("OK") } }, title = { Text("Progress file") }, text = { Text(it) }) }
}

/** Asked before removing something memorised in a session, because its date goes too. */
@Composable
fun ForgetDialog(what: String, onClose: () -> Unit, onForget: () -> Unit) = AlertDialog(
    onClose,
    { TextButton({ onForget(); onClose() }) { Text("Remove") } },
    dismissButton = { TextButton(onClose) { Text("Keep") } },
    title = { Text("Remove $what?") },
    text = { Text("You memorised part of this in a session. Its date will be removed, and it will be given to you again.") },
)
