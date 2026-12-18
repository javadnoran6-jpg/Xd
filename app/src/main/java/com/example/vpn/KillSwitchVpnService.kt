package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Real non-root Android Kill Switch Lockdown VpnService.
 * When active, it establishes a blackhole TUN capturing 0.0.0.0/0 and ::/0
 * and discards all outbound packets so zero unencrypted traffic or DNS queries leak
 * if the WireGuard tunnel drops unexpectedly.
 */
class KillSwitchVpnService : VpnService() {

    private var lockdownInterface: ParcelFileDescriptor? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var drainJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ENABLE_LOCKDOWN -> {
                promoteToForeground()
                enableBlackholeTunnel()
            }
            ACTION_DISABLE_LOCKDOWN -> disableBlackholeTunnel()
        }
        return START_STICKY
    }

    private fun promoteToForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                PariaMonitorService.CHANNEL_ID,
                getString(R.string.vpn_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(PariaMonitorService.ACTION_NOTIFICATION_DISCONNECT).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, PariaMonitorService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_shield)
            .setContentTitle("Kill Switch فعال است • اینترنت مسدود شد")
            .setContentText("دسترسی آزاد شبکه برای جلوگیری از نشت اطلاعات قطع شده است.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "آزادسازی و قطع کامل", disconnectIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                LOCKDOWN_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(LOCKDOWN_NOTIFICATION_ID, notification)
        }
    }

    private fun enableBlackholeTunnel() {
        if (lockdownInterface != null) {
            _isLockdownRunning.value = true
            return
        }
        try {
            val builder = Builder()
                .setSession("Paria VPN Kill Switch Lockdown")
                .addAddress("10.255.255.2", 32)
                .addAddress("fd00:dead:beef::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("10.255.255.1")
                .setMtu(1280)
                .setBlocking(true)

            // Disallow ONLY our own app so auto-reconnect can re-establish WireGuard,
            // while all other device traffic and DNS queries enter the blackhole TUN.
            runCatching { builder.addDisallowedApplication(packageName) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            val pfd = builder.establish()
            if (pfd != null) {
                lockdownInterface = pfd
                _isLockdownRunning.value = true
                startDrainLoop(pfd)
            } else {
                _isLockdownRunning.value = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } catch (_: Exception) {
            _isLockdownRunning.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startDrainLoop(pfd: ParcelFileDescriptor) {
        drainJob?.cancel()
        drainJob = serviceScope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val buffer = ByteBuffer.allocate(32767)
            try {
                while (lockdownInterface != null) {
                    val read = input.read(buffer.array())
                    if (read < 0) break
                    if (read == 0) {
                        delay(50)
                    }
                    buffer.clear()
                }
            } catch (_: Exception) {
                // Interface closed or atomically replaced by WireGuard GoBackend
            }
        }
    }

    private fun disableBlackholeTunnel() {
        drainJob?.cancel()
        drainJob = null
        runCatching { lockdownInterface?.close() }
        lockdownInterface = null
        _isLockdownRunning.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        // Called atomically by Android OS when GoBackend takes over the VPN slot or user revokes
        disableBlackholeTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        drainJob?.cancel()
        runCatching { lockdownInterface?.close() }
        lockdownInterface = null
        _isLockdownRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_ENABLE_LOCKDOWN = "com.example.vpn.ACTION_ENABLE_LOCKDOWN"
        const val ACTION_DISABLE_LOCKDOWN = "com.example.vpn.ACTION_DISABLE_LOCKDOWN"
        private const val LOCKDOWN_NOTIFICATION_ID = 2041

        private val _isLockdownRunning = MutableStateFlow(false)
        val isLockdownRunning: StateFlow<Boolean> = _isLockdownRunning.asStateFlow()

        fun startLockdown(context: Context) {
            val intent = Intent(context, KillSwitchVpnService::class.java).apply {
                action = ACTION_ENABLE_LOCKDOWN
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopLockdown(context: Context) {
            runCatching {
                context.stopService(Intent(context, KillSwitchVpnService::class.java))
            }
        }
    }
}
