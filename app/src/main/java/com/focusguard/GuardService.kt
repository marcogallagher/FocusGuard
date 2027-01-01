package com.focusguard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.LinearLayout

class GuardService : AccessibilityService() {
    private lateinit var store: Store
    private val handler = Handler(Looper.getMainLooper())
    private var current = ""
    private var overlay: View? = null
    private var shownFor = ""
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).build()

    private val tick = object : Runnable {
        override fun run() {
            check()
            handler.postDelayed(this, 2000)
        }
    }

    override fun onServiceConnected() {
        store = Store(this)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        val cls = e.className?.toString() ?: ""
        // Abaikan overlay sendiri, keyboard, dan panel sistem
        if (pkg == packageName && !cls.endsWith("MainActivity")) return
        if (cls == "android.inputmethodservice.SoftInputWindow") return
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val isHome = packageManager.queryIntentActivities(home, 0)
            .any { it.activityInfo.packageName == pkg }
        if (!isHome && packageManager.getLaunchIntentForPackage(pkg) == null) return
        current = pkg
        check()
    }

    private fun check() {
        if (!store.blockedNow(current)) hide()
        else if (shownFor != current) show(current)
    }

    private fun show(pkg: String) {
        hide()
        val name = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { pkg }
        val next = nextOpen(store.rules(pkg))

        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(RED)
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val card = screen.put(card(PAPER))
        card.put(ImageView(this).apply { setImageResource(R.drawable.ic_logo) }, 0, -1)
        card.put(label(name, 30f, true))
        card.put(label("SEDANG DIBLOKIR", 18f, true))
        card.put(label(
            if (next != null) "Aplikasi diblokir sampai $next. Buka aplikasi saat itu."
            else "Tidak ada jadwal akses dalam 7 hari ke depan."
        ))
        screen.put(tile("KEMBALI KE BERANDA", YELLOW, R.drawable.ic_home) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }, 20)

        val params = WindowManager.LayoutParams(
            -1, -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE
        )
        getSystemService(WindowManager::class.java).addView(screen, params)
        getSystemService(AudioManager::class.java).requestAudioFocus(focus)
        overlay = screen
        shownFor = pkg
    }

    private fun hide() {
        overlay?.let {
            getSystemService(WindowManager::class.java).removeView(it)
            getSystemService(AudioManager::class.java).abandonAudioFocusRequest(focus)
        }
        overlay = null
        shownFor = ""
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        hide()
        super.onDestroy()
    }
}
