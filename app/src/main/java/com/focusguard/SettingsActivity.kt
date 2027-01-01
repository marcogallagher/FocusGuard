package com.focusguard

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

class SettingsActivity : Activity() {
    private lateinit var root: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(40))
        }
        setContentView(ScrollView(this).apply { addView(root) })
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun open(intent: Intent) {
        try { startActivity(intent) } catch (e: Exception) {
            Toast.makeText(this, "Buka manual lewat Pengaturan", Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("BatteryLife")
    private fun render() {
        root.removeAllViews()
        root.put(tile("KEMBALI", WHITE, R.drawable.ic_back) { finish() }, 0, -2)
        root.put(label("ANTI MATI", 28f, true), 14)

        val battery = root.put(card(WHITE))
        val free = getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(packageName)
        battery.put(label("1. Penghemat baterai", 18f, true), 0)
        battery.put(label(if (free) "Sudah dikecualikan." else "Masih membatasi FocusGuard."))
        if (!free) battery.put(tile("KECUALIKAN", YELLOW) {
            open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")))
        })

        val auto = root.put(card(BLUE), 14)
        auto.put(label("2. Mulai otomatis", 18f, true), 0)
        auto.put(label("Aktifkan Autostart, izinkan jalan di latar belakang, lalu kunci FocusGuard di recent."))
        auto.put(tile("BUKA INFO APLIKASI", WHITE) {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")))
        })

        val restore = root.put(card(YELLOW), 14)
        restore.put(label("3. Nyalakan ulang otomatis", 18f, true), 0)
        if (Guard.granted(this)) {
            restore.put(label("Izin sudah diberikan. Kalau Aksesibilitas mati, FocusGuard menyalakannya lagi."))
            val on = Guard.auto(this)
            restore.put(tile(if (on) "ON" else "OFF", if (on) GREEN else WHITE) {
                Guard.setAuto(this, !on)
                Guard.restore(this)
                render()
            })
        } else if (Build.VERSION.SDK_INT >= 30) {
            restore.put(label("Sambungkan Wi-Fi dan nyalakan Opsi pengembang. Tekan tombol ini, buka Debugging nirkabel > Pasangkan perangkat dengan kode, lalu isi kodenya di notifikasi FocusGuard."))
            restore.put(tile("PAIRING SEKARANG", GREEN) {
                startForegroundService(Intent(this, PairService::class.java))
                open(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            })
        } else {
            restore.put(label("Android di bawah 11 perlu PC: adb shell pm grant com.focusguard android.permission.WRITE_SECURE_SETTINGS"))
        }
    }
}
