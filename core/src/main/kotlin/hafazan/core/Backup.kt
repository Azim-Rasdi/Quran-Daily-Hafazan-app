package hafazan.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One file with everything except the recordings. [settings] are the app's own names and values. */
@Serializable
data class Backup(val app: String = APP, val backup: Int = 1, val day: Long, val progress: Progress, val settings: Map<String, String> = emptyMap()) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private const val APP = "daily-hafazan"
        /** Far in the future, and still a date. */
        private const val MAX_DAY = 1_000_000L
        private val json = Json { encodeDefaults = true; prettyPrint = true; ignoreUnknownKeys = true }

        /** Throws [IllegalArgumentException] for anything but a complete backup of this app. */
        fun parse(text: String): Backup {
            val b = json.decodeFromString(serializer(), text)
            require(b.app == APP && b.backup == 1) { "not a backup of this version" }
            require(b.day in 0..MAX_DAY) { "bad day" }
            // The same checks as for the progress file itself.
            return b.copy(progress = Progress.parse(b.progress.toJson()))
        }
    }
}
