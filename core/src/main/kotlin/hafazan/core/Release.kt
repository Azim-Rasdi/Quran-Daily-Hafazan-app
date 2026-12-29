package hafazan.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A published version of the app and where its APK is. */
data class Release(val version: String, val link: String)

/** Compares version numbers part by part, so that 0.10 comes after 0.9. */
fun isNewer(version: String, than: String): Boolean {
    fun parts(v: String) = v.split('.').map { it.toIntOrNull() }.takeIf { null !in it }?.filterNotNull()
    val a = parts(version) ?: return false; val b = parts(than) ?: return false
    return (0 until maxOf(a.size, b.size)).map { (a.getOrElse(it) { 0 }).compareTo(b.getOrElse(it) { 0 }) }.firstOrNull { it != 0 }?.let { it > 0 } ?: false
}

/** Reads GitHub's answer about the latest release. Null while its APK is not attached yet, or when anything is not as expected. */
fun releaseOf(json: String, repository: String): Release? = runCatching {
    val all = Json.parseToJsonElement(json) as JsonObject
    val version = Regex("\\d+(\\.\\d+)+$").find((all["tag_name"] as JsonPrimitive).content)?.value ?: return null
    val link = (all["assets"] as JsonArray).map { ((it as JsonObject)["browser_download_url"] as JsonPrimitive).content }
        .firstOrNull { it.startsWith("https://github.com/$repository/releases/download/", ignoreCase = true) && it.endsWith(".apk") } ?: return null
    Release(version, link)
}.getOrNull()
