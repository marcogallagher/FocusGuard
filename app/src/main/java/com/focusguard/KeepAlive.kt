package com.focusguard

import android.Manifest
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.*
import android.provider.Settings
import android.util.Log

// Mencatat penyebab force close
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            getSharedPreferences("focusguard", MODE_PRIVATE).edit()
                .putString("crash", Log.getStackTraceString(e).take(3000)).commit()
            previous?.uncaughtException(t, e)
        }
    }
}

object Guard {
    private var downSince = 0L

    private fun prefs(c: Context) = c.getSharedPreferences("focusguard", Context.MODE_PRIVATE)

    fun auto(c: Context) = prefs(c).getBoolean("auto", true)
    fun setAuto(c: Context, on: Boolean) = prefs(c).edit().putBoolean("auto", on).apply()

    fun granted(c: Context) = c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
        PackageManager.PERMISSION_GRANTED

    private fun list(c: Context) = (Settings.Secure.getString(
        c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
        .split(':').filter { it.isNotEmpty() }

    fun serviceOn(c: Context) = list(c).any { it.startsWith("${c.packageName}/") }

    private fun write(c: Context, items: List<String>) {
        Settings.Secure.putString(c.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, items.joinToString(":"))
    }

    fun restore(c: Context) {
        if (!auto(c) || !granted(c)) return
        val listed = serviceOn(c)
        if (listed && GuardService.running) {
            downSince = 0L
            return
        }
        if (listed) {
            val t = SystemClock.elapsedRealtime()
            if (downSince == 0L) downSince = t
            if (t - downSince < 10_000) return
        }
        downSince = 0L
        val others = list(c).filterNot { it.startsWith("${c.packageName}/") }
        write(c, others)
        write(c, others + "${c.packageName}/${GuardService::class.java.name}")
        Settings.Secure.putInt(c.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
    }

    // Alarm cadangan: tetap tersimpan di sistem walau proses aplikasi mati
    fun schedule(c: Context) {
        val pending = PendingIntent.getBroadcast(c, 7, Intent(c, BootReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + 60_000, pending)
    }
}

class KeepAliveService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            Guard.restore(this@KeepAliveService)
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.activeNotifications.none { it.id == 1 }) manager.notify(1, notice())
            handler.postDelayed(this, 5000)
        }
    }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = Guard.restore(this@KeepAliveService)
    }

    private fun notice(): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "guard")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("FocusGuard aktif")
            .setContentText("Menjaga pemblokiran tetap berjalan")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun foreground() {
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, notice())
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("guard", "Penjaga", NotificationManager.IMPORTANCE_LOW))
        foreground()
        contentResolver.registerContentObserver(Settings.Secure.getUriFor(
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, observer)
        handler.post(tick)
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        foreground()
        Guard.schedule(this)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) = Guard.schedule(this)

    override fun onBind(i: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        contentResolver.unregisterContentObserver(observer)
        Guard.schedule(this)
        super.onDestroy()
    }

    companion object {
        fun start(c: Context) {
            try {
                c.startForegroundService(Intent(c, KeepAliveService::class.java))
            } catch (e: Exception) {
                Log.w("FocusGuard", "Gagal memulai penjaga", e)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Guard.schedule(c)
        KeepAliveService.start(c)
    }
}
