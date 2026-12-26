package app.kalenderglobal.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.kalenderglobal.KalenderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest

/**
 * Keeps one backup file up to date by itself. The user picks where the file lives once, in
 * the system file picker (Google Drive, or any other storage app), and the app keeps
 * permission to that single file. The Drive app does the upload, so this app needs no
 * Google sign-in and sees nothing else in the user's Drive.
 *
 * A few minutes after the last change a job rewrites the file; it waits for a connection
 * and survives restarts.
 */
class AutoBackup(private val app: KalenderApp) {
    data class State(
        val enabled: Boolean = false,
        /** False when the user picked another place, e.g. the phone's own Downloads. */
        val onDrive: Boolean = false,
        /** Epoch ms of the last good backup, 0 = none yet. */
        val lastOk: Long = 0,
        /** Backups stopped working and the user has to pick the file again. */
        val broken: Boolean = false,
    )

    private val prefs = app.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<State> = _state.asStateFlow()

    private val uri: Uri? get() = prefs.getString("uri", null)?.let(Uri::parse)

    private fun read() = State(
        enabled = uri != null,
        onDrive = uri?.authority?.startsWith("com.google.android.apps.docs") == true,
        lastOk = prefs.getLong("lastOk", 0),
        broken = prefs.getInt("fails", 0) >= MAX_FAILS,
    )

    /** Starts backing up to a file the user just created. Returns false when it can't be kept or written. Blocking. */
    @Synchronized
    fun enable(newUri: Uri): Boolean {
        val resolver = app.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        if (runCatching { resolver.takePersistableUriPermission(newUri, flags) }.isFailure) return false
        val ok = runCatching { write(newUri) }.isSuccess
        if (!ok) {
            runCatching { resolver.releasePersistableUriPermission(newUri, flags) }
            return false
        }
        val old = uri
        if (old != null && old != newUri) runCatching { resolver.releasePersistableUriPermission(old, flags) }
        app.events.clearDamaged()
        prefs.edit().clear().putString("uri", newUri.toString()).apply()
        succeeded(fingerprint())
        return true
    }

    /** Stops; the file already saved stays where it is. Blocking. */
    @Synchronized
    fun disable() {
        uri?.let { u ->
            runCatching {
                app.contentResolver.releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
        }
        prefs.edit().clear().apply()
        app.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
        _state.value = read()
    }

    /** Call after any change (and on start): queues a backup when the content differs from the last one saved. */
    @Synchronized
    fun contentChanged() {
        if (uri == null) return
        val now = fingerprint()
        if (now == prefs.getString("saved", null)) return
        val js = app.getSystemService(JobScheduler::class.java) ?: return
        // Scheduling again would stop a job that is running right now for this same content.
        if (now == prefs.getString("queued", null) && js.getPendingJob(JOB_ID) != null) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(app, BackupJob::class.java))
            .setMinimumLatency(QUIET_MS)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build()
        if (js.schedule(job) == JobScheduler.RESULT_SUCCESS) prefs.edit().putString("queued", now).apply()
    }

    enum class Result { SAVED, RETRY, GAVE_UP }

    /** Writes the backup now. Blocking; call from a background thread. */
    @Synchronized
    fun run(): Result {
        val u = uri ?: return Result.GAVE_UP
        // The event file on this phone couldn't be read. Don't replace a good backup with an empty one.
        if (app.events.damaged) return failed(MAX_FAILS)
        val content = fingerprint()
        return try {
            write(u)
            succeeded(content)
            Result.SAVED
        } catch (e: SecurityException) {
            failed(MAX_FAILS) // permission is gone (new phone, storage app removed): retrying can't help
        } catch (e: Exception) {
            failed(prefs.getInt("fails", 0) + 1)
        }
    }

    private fun write(u: Uri) {
        val bytes = Backup.exportJson(app).toByteArray()
        // "wt" cuts off the old content, so a shorter backup doesn't leave a tail behind.
        app.contentResolver.openOutputStream(u, "wt")!!.use { it.write(bytes) }
    }

    private fun succeeded(content: String) {
        prefs.edit().putString("saved", content).putLong("lastOk", System.currentTimeMillis()).putInt("fails", 0).apply()
        _state.value = read()
    }

    private fun failed(fails: Int): Result {
        prefs.edit().putInt("fails", fails).apply()
        _state.value = read()
        return if (fails >= MAX_FAILS) Result.GAVE_UP else Result.RETRY
    }

    private fun fingerprint(): String =
        MessageDigest.getInstance("SHA-256").digest(Backup.exportJson(app, createdAt = "").toByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        private const val JOB_ID = 501
        private const val QUIET_MS = 5 * 60 * 1000L
        private const val MAX_FAILS = 4
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as KalenderApp
        CoroutineScope(Dispatchers.IO).launch {
            val r = app.autoBackup.run()
            jobFinished(params, r == AutoBackup.Result.RETRY)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
