package hafazan.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
enum class Tab(val tag: String, val icon: Int) { HAFAZAN("Hafazan", R.drawable.tab_today), MUSHAF("Mushaf", R.drawable.tab_mushaf), REVISION("Revision", R.drawable.tab_revision), SETTINGS("Settings", R.drawable.tab_settings);
    val said get() = when (this) { REVISION -> say("Revision", "Murajaah"); SETTINGS -> say("Settings", "Tetapan"); else -> tag }
}

@Composable
fun HafazanApp(repo: QuranRepository, settings: Settings, store: ProgressStore, reciter: Reciter) {
    // Kept by name, so that a tab gone in a later version does no harm.
    var name by rememberSaveable { mutableStateOf(Tab.HAFAZAN.name) }
    val tab = Tab.entries.find { it.name == name } ?: Tab.HAFAZAN
    LaunchedEffect(settings.speed) { reciter.speed = settings.speed / 100f }
    val kept = rememberSaveableStateHolder()
    fun open(t: Tab) {
        // A look at the settings and back does not disturb the hafazan that is heard.
        if (tab != t && setOf(tab, t) != setOf(Tab.HAFAZAN, Tab.SETTINGS)) reciter.hush()
        name = t.name
    }
    BackHandler(tab == Tab.SETTINGS) { open(Tab.HAFAZAN) }
    Column {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
            kept.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.HAFAZAN -> HafazanScreen(repo, settings, store, reciter)
                    Tab.MUSHAF -> MushafScreen(repo, settings, store, reciter) { name = Tab.HAFAZAN.name }
                    Tab.REVISION -> RevisionScreen(repo, settings, store, reciter)
                    Tab.SETTINGS -> SettingsScreen(repo, settings, store, reciter)
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding().selectableGroup()) {
            Tab.entries.forEach { t ->
                val ink = if (tab == t) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(Modifier.weight(1f).selectable(tab == t, role = Role.Tab) { open(t) }.heightIn(min = 48.dp).padding(vertical = 4.dp).testTag("tab-${t.tag}"), Arrangement.Center, Alignment.CenterHorizontally) {
                    CompositionLocalProvider(LocalContentColor provides ink) { TabIcon(t); Text(t.said, style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
    }
    store.notice?.let { AlertDialog(store::noticeSeen, { TextButton(store::noticeSeen) { Text("OK") } }, title = { Text(say("Progress file", "Fail kemajuan")) }, text = { Text(it) }) }
}

/** With a dot on the settings when there is a new version. */
@Composable
private fun TabIcon(t: Tab) = BadgedBox({
    val news = say("New version", "Versi baharu")
    if (t == Tab.SETTINGS && LocalUpdates.current.newer != null) Badge(Modifier.testTag("news").semantics { contentDescription = news }, containerColor = MaterialTheme.colorScheme.tertiary)
}) { Icon(painterResource(t.icon), null) }

/** Asked before removing something memorised in a session, because its date goes too. */
@Composable
fun ForgetDialog(what: String, onClose: () -> Unit, onForget: () -> Unit) = AlertDialog(
    onClose,
    { TextButton({ onForget(); onClose() }) { Text(say("Remove", "Buang")) } },
    dismissButton = { TextButton(onClose) { Text(say("Keep", "Kekalkan")) } },
    title = { Text(say("Remove $what?", "Buang $what?")) },
    text = { Text(say("You memorised part of this in a session. Its date will be removed, and it will be given to you again.", "Sebahagiannya anda hafal dalam sesi hafazan. Tarikhnya akan dibuang dan bahagian itu akan diberi semula kepada anda.")) },
)
