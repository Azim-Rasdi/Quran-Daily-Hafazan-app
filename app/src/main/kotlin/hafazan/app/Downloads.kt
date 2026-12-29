package hafazan.app

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import hafazan.core.Qari
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Room left for the phone itself. */
private const val SPARE = 200_000_000L
/** Why a download stopped. Kept as a sign, so that it can be told in the language of the moment. */
const val NO_SPACE = "space"
const val NOT_THERE = "server"
private val twoAtATime = Semaphore(2)

/** Downloads what is missing of one juz. If stopped it runs again and goes on where it was. */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = twoAtATime.withPermit { withContext(Dispatchers.IO) {
        val qari = Qari.of(inputData.getString("qari")); val juz = inputData.getInt("juz", 0)
        if (qari == null || juz !in 1..30) return@withContext Result.failure()
        val files = AudioFiles.get(applicationContext)
        try {
            for (ayah in files.missing(qari, juz)) {
                if (files.freeSpace < SPARE) return@withContext fail(NO_SPACE)
                files.fetch(qari, ayah)
            }
            Result.success()
        } catch (e: NotThere) { fail("$NOT_THERE ${e.message}") } catch (_: IOException) { Result.retry() }
    } }

    private fun fail(why: String) = Result.failure(workDataOf("why" to why))
}

enum class DownloadState { WAITING, RUNNING, FAILED }
class Download(val state: DownloadState, val why: String?)

class Downloads(context: Context) {
    private val work = WorkManager.getInstance(context)
    private fun name(qari: Qari, juz: Int) = "audio/${qari.name}/$juz"

    fun start(qari: Qari, juzes: List<Int>, mobileData: Boolean) = juzes.forEach { juz ->
        val network = if (mobileData) NetworkType.CONNECTED else NetworkType.UNMETERED
        work.enqueueUniqueWork(name(qari, juz), ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("qari" to qari.name, "juz" to juz))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            .addTag(TAG).addTag(name(qari, juz)).build())
    }

    fun cancel(qari: Qari, juz: Int) { work.cancelUniqueWork(name(qari, juz)) }
    fun cancelAll() { work.cancelAllWorkByTag(TAG) }

    /** Unfinished or failed downloads of [qari], by juz. */
    fun of(qari: Qari): Flow<Map<Int, Download>> = work.getWorkInfosByTagFlow(TAG).map { all ->
        all.mapNotNull { info ->
            val juz = info.tags.firstNotNullOfOrNull { t -> t.removePrefix("audio/${qari.name}/").takeIf { it != t }?.toIntOrNull() } ?: return@mapNotNull null
            val state = when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DownloadState.WAITING
                WorkInfo.State.RUNNING -> DownloadState.RUNNING
                WorkInfo.State.FAILED -> DownloadState.FAILED
                else -> return@mapNotNull null
            }
            juz to Download(state, info.outputData.getString("why"))
        }.toMap()
    }

    private companion object { const val TAG = "audio" }
}
