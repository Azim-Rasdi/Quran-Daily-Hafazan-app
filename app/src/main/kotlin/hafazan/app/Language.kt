package hafazan.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The language of the controls. The translation of the Quran is chosen apart from it. */
enum class Language(val label: String) { MALAY("Bahasa Malaysia"), ENGLISH("English") }

/** The phone's own language when the app has it, otherwise English. */
fun phoneLanguage(context: Context) = if (context.resources.configuration.locales[0].language == "ms") Language.MALAY else Language.ENGLISH

/** The language in use, set by [Settings]. Screens that show words are drawn again when it changes. */
internal var language by mutableStateOf(Language.ENGLISH)

/** The words for the user, in the language of the controls. */
fun say(english: String, malay: String) = if (language == Language.MALAY) malay else english
