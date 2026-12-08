package com.macroflow.app.service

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.macroflow.app.MacroFlowApplication
import com.macroflow.app.MainActivity
import com.macroflow.core.model.AutomationStatus
import com.macroflow.core.model.RuntimeAutomationState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AutomationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateCollectorJob: Job? = null

    private val coordinator by lazy {
        (application as MacroFlowApplication).container.automationCoordinator
    }
    private val repository by lazy {
        (application as MacroFlowApplication).container.automationRepository
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                serviceScope.launch { coordinator.pauseAutomation() }
            }
            ACTION_RESUME -> {
                serviceScope.launch { coordinator.resumeAutomation() }
            }
            ACTION_STOP -> {
                serviceScope.launch {
                    coordinator.stopAutomation(isEmergency = false)
                    stopForegroundAndSelf()
                }
                return START_NOT_STICKY
            }
            else -> {
                promoteToForeground(
                    buildNotification(
                        profileName = "MacroFlow Automation",
                        state = RuntimeAutomationState(status = AutomationStatus.RUNNING)
                    )
                )
                startObservingState()
            }
        }
        return START_STICKY
    }

    private fun startObservingState() {
        if (stateCollectorJob?.isActive == true) return
        stateCollectorJob = serviceScope.launch {
            repository.runtimeState.collectLatest { state ->
                val profileName = repository.currentProfiles()
                    .firstOrNull { it.id == state.selectedProfileId }
                    ?.name ?: "MacroFlow"

                when (state.status) {
                    AutomationStatus.RUNNING, AutomationStatus.PAUSED -> {
                        val notification = buildNotification(profileName, state)
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIFICATION_ID, notification)
                    }
                    AutomationStatus.IDLE,
                    AutomationStatus.STOPPED,
                    AutomationStatus.COMPLETED,
                    AutomationStatus.ERROR -> {
                        stopForegroundAndSelf()
                    }
                }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun stopForegroundAndSelf() {
        stateCollectorJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(
        profileName: String,
        state: RuntimeAutomationState
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextRunText = state.nextExecutionEpochMs?.let { epoch ->
            val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            "Next run at ${fmt.format(Date(epoch))}"
        } ?: if (state.status == AutomationStatus.PAUSED) {
            "Paused"
        } else {
            "Scheduled"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("$profileName · ${state.status.displayLabel}")
            .setContentText("$nextRunText · Completed: ${state.completedRepetitions}")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (state.status == AutomationStatus.RUNNING) {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                "Pause",
                serviceActionPendingIntent(ACTION_PAUSE, 101)
            )
        } else if (state.status == AutomationStatus.PAUSED) {
            builder.addAction(
                android.R.drawable.ic_media_play,
                "Resume",
                serviceActionPendingIntent(ACTION_RESUME, 102)
            )
        }

        builder.addAction(
            android.R.drawable.ic_delete,
            "Stop",
            serviceActionPendingIntent(ACTION_STOP, 103)
        )

        return builder.build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, AutomationForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Automations",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible status and Pause/Stop controls for running MacroFlow schedules"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "macroflow_automation"
        const val NOTIFICATION_ID = 3001
        const val ACTION_START = "com.macroflow.app.action.START"
        const val ACTION_PAUSE = "com.macroflow.app.action.PAUSE"
        const val ACTION_RESUME = "com.macroflow.app.action.RESUME"
        const val ACTION_STOP = "com.macroflow.app.action.STOP"

        fun startIntent(context: Context): Intent =
            Intent(context, AutomationForegroundService::class.java).apply {
                action = ACTION_START
            }
    }
}
