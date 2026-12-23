package com.example.app_blocking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.TaskLockDateUtils
import com.example.data.local.TaskLockLocalDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FocusGuardService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val taskTitle = intent?.getStringExtra(EXTRA_TASK_TITLE) ?: "جلسة تركيز نشطة"
                startForeground(NOTIFICATION_ID, buildNotification(taskTitle, "التركيز الإلزامي مفعل"))
                startMonitoring()
            }
        }
        return START_STICKY
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val db = TaskLockLocalDb.getInstance(applicationContext)
            var lastAlertPkg: String? = null
            var lastAlertTime = 0L
            while (isActive) {
                val active = db.activeFocusDao().getActive()
                if (active == null || !active.strictLockActive) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
                val elapsedSec = active.elapsedOffsetSeconds +
                    ((System.currentTimeMillis() - active.startedAtMillis) / 1000L).coerceAtLeast(0L)

                val blockedSet = active.blockedPackagesCsv
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()

                val allowedSet = active.allowedPackagesCsv
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet() + setOf(
                    applicationContext.packageName,
                    AppCatalogHelper.PKG_GEMINI,
                    AppCatalogHelper.resolveDefaultDialerPackage(applicationContext),
                    AppCatalogHelper.resolveDefaultCameraPackage(applicationContext)
                )

                val fgPkg = UsageStatsHelper.getCurrentForegroundPackage(applicationContext)
                val now = System.currentTimeMillis()
                val shouldBlock = fgPkg != null &&
                    fgPkg in blockedSet &&
                    fgPkg !in allowedSet &&
                    (fgPkg != lastAlertPkg || now - lastAlertTime > 5_000L)

                if (shouldBlock) {
                    lastAlertPkg = fgPkg
                    lastAlertTime = now
                    Log.i(TAG, "Blocked distracting app detected during focus: $fgPkg")
                    notifyBlockedApp(active.taskTitle)
                    try {
                        val returnIntent = Intent(applicationContext, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra(EXTRA_BLOCKED_APP_ALERT, fgPkg)
                        }
                        applicationContext.startActivity(returnIntent)
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not bring TaskLock to front: ${e.message}")
                    }
                }

                updateNotification(
                    active.taskTitle,
                    "الوقت المنقضي: ${TaskLockDateUtils.formatClock(elapsedSec)} • التطبيقات المشتتة مقيدة"
                )
                delay(2_000L)
            }
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("TASKLOCK • $title")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(title, text))
    }

    private fun notifyBlockedApp(taskTitle: String) {
        val nm = getSystemService(NotificationManager::class.java)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            1,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تم تقييد تطبيق مشتت")
            .setContentText("أكمل مهمة «$taskTitle» وأثبت إنجازك أولاً لفك القفل.")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .build()
        nm.notify(BLOCK_ALERT_ID, n)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                "وضع التركيز الإلزامي",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "يتابع جلسة التركيز النشطة وتقييد التطبيقات المشتتة."
            }
            nm.createNotificationChannel(ch)
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusGuardService"
        private const val CHANNEL_ID = "tasklock_focus_guard"
        private const val NOTIFICATION_ID = 4101
        private const val BLOCK_ALERT_ID = 4102
        const val ACTION_START = "com.example.focus.START"
        const val ACTION_STOP = "com.example.focus.STOP"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_BLOCKED_APP_ALERT = "extra_blocked_app_alert"

        fun start(context: Context, taskTitle: String) {
            try {
                val intent = Intent(context, FocusGuardService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_TASK_TITLE, taskTitle)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start FocusGuardService: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, FocusGuardService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
