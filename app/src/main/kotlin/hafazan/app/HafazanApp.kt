package hafazan.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource

/** [tag] is for tests, [said] is what the user reads. */
enum class Tab(val tag: String, val icon: Int) { HAFAZAN("Hafazan", R.drawable.tab_today), MUSHAF("Mushaf", R.drawable.tab_mushaf), REVISION("Revision", R.drawable.tab_revision);
    val said get() = if (this == REVISION) say("Revision", "Murajaah") else tag
}

@Composable
fun HafazanApp(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter) {
    // Kept by name, so that a tab gone in a later version does no harm.
    var name by rememberSaveable { mutableStateOf(Tab.HAFAZAN.name) }
    val tab = Tab.entries.find { it.name == name } ?: Tab.HAFAZAN
    LaunchedEffect(settings.speed) { reciter.speed = settings.speed / 100f }
    val kept = rememberSaveableStateHolder()
    Column {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
            kept.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.HAFAZAN -> HafazanScreen(repo, settings, store, reciter)
                    Tab.MUSHAF -> MushafScreen(repo, settings, store, reciter) { name = Tab.HAFAZAN.name }
                    Tab.REVISION -> RevisionScreen(repo, settings, store, reciter)
                }
            }
        }
        HorizontalDivider()
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Tab.entries.forEach { t ->
                NavigationBarItem(tab == t, { if (tab != t) reciter.hush(); name = t.name }, { Icon(painterResource(t.icon), null) }, Modifier.testTag("tab-${t.tag}"), label = { Text(t.said) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = MaterialTheme.colorScheme.tertiary, selectedTextColor = MaterialTheme.colorScheme.tertiary))
            }
        }
    }
    store.notice?.let { AlertDialog(store::noticeSeen, { TextButton(store::noticeSeen) { Text("OK") } }, title = { Text(say("Progress file", "Fail kemajuan")) }, text = { Text(it) }) }
}

/** Asked before removing something memorised in a session, because its date goes too. */
@Composable
fun ForgetDialog(what: String, onClose: () -> Unit, onForget: () -> Unit) = AlertDialog(
    onClose,
    { TextButton({ onForget(); onClose() }) { Text(say("Remove", "Buang")) } },
    dismissButton = { TextButton(onClose) { Text(say("Keep", "Kekalkan")) } },
    title = { Text(say("Remove $what?", "Buang $what?")) },
    text = { Text(say("You memorised part of this in a session. Its date will be removed, and it will be given to you again.", "Sebahagiannya anda hafal dalam sesi hafazan. Tarikhnya akan dibuang dan bahagian itu akan diberi semula kepada anda.")) },
)
