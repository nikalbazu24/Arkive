package com.arkive.files.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.arkive.files.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class ExtractionResult(val taskId: String, val success: Boolean, val message: String, val folder: File?, val needsPassword: Boolean = false, val archive: File? = null)

/** Canal entre el servicio de extracción y la interfaz. */
object ExtractionBus {
    private val _task = MutableStateFlow<TransferTask?>(null)
    val task = _task.asStateFlow()
    private val _results = MutableSharedFlow<ExtractionResult>(extraBufferCapacity = 8)
    val results = _results.asSharedFlow()
    @Volatile var cancelRequested = false

    fun update(t: TransferTask?) { _task.value = t }
    fun emit(r: ExtractionResult) { _results.tryEmit(r) }
}

class ExtractionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            ExtractionBus.cancelRequested = true
            return START_NOT_STICKY
        }
        val archive = intent?.getStringExtra(EXTRA_ARCHIVE)?.let(::File) ?: return START_NOT_STICKY.also { stopSelf() }
        val target = intent.getStringExtra(EXTRA_TARGET)?.let(::File) ?: return START_NOT_STICKY.also { stopSelf() }
        val password = intent.getStringExtra(EXTRA_PASSWORD)
        val deleteOriginal = intent.getBooleanExtra(EXTRA_DELETE, false)
        val taskId = intent.getStringExtra(EXTRA_TASK) ?: System.currentTimeMillis().toString()

        createChannel()
        val initial = TransferTask(taskId, "Extrayendo ${archive.name}", "→ ${target.absolutePath}", indeterminate = true,
            phase = "Preparando motor", cancellable = true)
        ExtractionBus.cancelRequested = false
        ExtractionBus.update(initial)
        val notif = buildNotification(initial)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIF_ID, notif)
        acquireWakeLock()

        scope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            var lastNotif = 0L
            try {
                ArchiveEngine.extract(archive, target, password, { ExtractionBus.cancelRequested }) { p ->
                    val t = TransferTask(
                        id = taskId, title = "Extrayendo ${archive.name}", detail = "→ ${target.absolutePath}",
                        progress = p.fraction, phase = p.phase, currentFile = p.currentFile,
                        itemCounter = if (p.totalItems > 0) "${p.currentItem} de ${p.totalItems}" else "",
                        bytesSummary = "${Storage.formatBytes(p.bytesDone)} de ${Storage.formatBytes(p.bytesTotal)}",
                        speed = "${Storage.formatBytes(p.bytesPerSec)}/s", cancellable = true,
                    )
                    ExtractionBus.update(t)
                    val now = System.currentTimeMillis()
                    if (now - lastNotif > 700) {
                        lastNotif = now
                        nm.notify(NOTIF_ID, buildNotification(t))
                    }
                }
                if (deleteOriginal) archive.delete()
                ExtractionBus.update(null)
                ExtractionBus.emit(ExtractionResult(taskId, true, "${archive.name} extraído en ${target.name}", target))
                nm.notify(NOTIF_DONE_ID, doneNotification("Extracción lista", "${archive.name} → ${target.name}"))
            } catch (e: WrongPasswordException) {
                ExtractionBus.update(null)
                ExtractionBus.emit(ExtractionResult(taskId, false, e.message ?: "Contraseña incorrecta", target, needsPassword = true, archive = archive))
            } catch (e: InterruptedException) {
                ExtractionBus.update(null)
                ExtractionBus.emit(ExtractionResult(taskId, false, "Extracción cancelada", null))
            } catch (e: Throwable) {
                CrashReporter.reportNonFatal(this@ExtractionService, "Extracción de ${archive.extension}", e)
                ExtractionBus.update(null)
                ExtractionBus.emit(ExtractionResult(taskId, false, "Error al extraer: ${e.message ?: e.javaClass.simpleName}", null))
                nm.notify(NOTIF_DONE_ID, doneNotification("No se pudo extraer", archive.name))
            } finally {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Arkive::Extraction").apply { acquire(6 * 60 * 60 * 1000L) }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Descompresión en segundo plano", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Mantiene activa la extracción aunque apagues la pantalla"
            })
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildNotification(t: TransferTask): Notification {
        val cancel = PendingIntent.getService(this, 1, Intent(this, ExtractionService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(t.title)
            .setContentText(listOf(t.currentFile, t.speed).filter { it.isNotBlank() }.joinToString(" · "))
            .setProgress(100, (t.progress * 100).toInt(), t.indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(0, "Cancelar", cancel)
            .build()
    }

    private fun doneNotification(title: String, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()

    companion object {
        const val CHANNEL = "arkive_extraction"
        const val NOTIF_ID = 4101
        const val NOTIF_DONE_ID = 4102
        const val ACTION_CANCEL = "com.arkive.files.CANCEL"
        const val EXTRA_ARCHIVE = "archive"
        const val EXTRA_TARGET = "target"
        const val EXTRA_PASSWORD = "password"
        const val EXTRA_DELETE = "delete_original"
        const val EXTRA_TASK = "task"

        fun start(context: Context, archive: File, target: File, password: String?, deleteOriginal: Boolean) {
            val i = Intent(context, ExtractionService::class.java)
                .putExtra(EXTRA_ARCHIVE, archive.absolutePath)
                .putExtra(EXTRA_TARGET, target.absolutePath)
                .putExtra(EXTRA_PASSWORD, password)
                .putExtra(EXTRA_DELETE, deleteOriginal)
                .putExtra(EXTRA_TASK, System.currentTimeMillis().toString())
            context.startForegroundService(i)
        }

        fun cancel(context: Context) {
            ExtractionBus.cancelRequested = true
            runCatching { context.startService(Intent(context, ExtractionService::class.java).setAction(ACTION_CANCEL)) }
        }
    }
}
