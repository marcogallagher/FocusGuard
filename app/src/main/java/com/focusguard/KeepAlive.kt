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

object Guard {
    private fun prefs(c: Context) = c.getSharedPreferences("focusguard", Context.MODE_PRIVATE)

    fun auto(c: Context) = prefs(c).getBoolean("auto", true)
    fun setAuto(c: Context, on: Boolean) = prefs(c).edit().putBoolean("auto", on).apply()

    fun granted(c: Context) = c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
        PackageManager.PERMISSION_GRANTED

    private fun list(c: Context) = (Settings.Secure.getString(
        c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
        .split(':').filter { it.isNotEmpty() }

    fun serviceOn(c: Context) = list(c).any { it.startsWith("${c.packageName}/") }

    fun restore(c: Context) {
        if (!auto(c) || !granted(c) || serviceOn(c)) return
        val me = "${c.packageName}/${GuardService::class.java.name}"
        Settings.Secure.putString(c.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, (list(c) + me).joinToString(":"))
        Settings.Secure.putInt(c.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
    }
}

class KeepAliveService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            Guard.restore(this@KeepAliveService)
            handler.postDelayed(this, 5000)
        }
    }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = Guard.restore(this@KeepAliveService)
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("guard", "Penjaga", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "guard")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("FocusGuard aktif")
            .setContentText("Menjaga pemblokiran tetap berjalan")
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        contentResolver.registerContentObserver(Settings.Secure.getUriFor(
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, observer)
        handler.post(tick)
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onBind(i: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        contentResolver.unregisterContentObserver(observer)
        super.onDestroy()
    }

    companion object {
        fun start(c: Context) {
            c.startForegroundService(Intent(c, KeepAliveService::class.java))
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = KeepAliveService.start(c)
}
