package com.focusguard

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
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
    private val command = "pm grant com.focusguard android.permission.WRITE_SECURE_SETTINGS"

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
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")))
        })

        val auto = root.put(card(BLUE), 14)
        auto.put(label("2. Mulai otomatis", 18f, true), 0)
        auto.put(label("Di info aplikasi, aktifkan Autostart dan set baterai ke Tanpa batasan. Lalu kunci FocusGuard di recent."))
        auto.put(tile("BUKA INFO APLIKASI", WHITE) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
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
        } else {
            restore.put(label("Belum ada izin. Jalankan perintah ini sekali lewat ADB:"))
            restore.put(label("adb shell $command", 13f, true))
            restore.put(label("Tanpa PC: aktifkan Debugging nirkabel, pakai aplikasi LADB, lalu tempel perintahnya (tanpa 'adb shell')."))
            restore.put(tile("SALIN PERINTAH", WHITE) {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("adb", command))
                Toast.makeText(this, "Disalin", Toast.LENGTH_SHORT).show()
            })
        }
    }
}
