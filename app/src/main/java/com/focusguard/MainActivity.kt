package com.focusguard

import android.app.Activity
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import kotlin.concurrent.thread

class WeekView(c: Context, private val rules: List<Rule>, private val onDay: (Int) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val row = c.dp(30)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), row * 7)

    override fun onDraw(cv: Canvas) {
        val left = context.dp(40).toFloat()
        val step = (width - left) / 96
        p.textSize = context.dp(12).toFloat()
        p.typeface = Typeface.DEFAULT_BOLD
        for (d in 0..6) {
            val top = d * row + context.dp(3).toFloat()
            val bottom = (d + 1) * row - context.dp(3).toFloat()
            p.style = Paint.Style.FILL
            p.color = INK
            cv.drawText(DAYS[d].take(3), 0f, bottom - context.dp(7), p)
            for (i in 0 until 96) {
                p.color = if (isBlocked(rules, d, i * 15)) RED else GREEN
                cv.drawRect(left + i * step, top, left + (i + 1) * step + 1, bottom, p)
            }
            p.color = INK
            p.style = Paint.Style.STROKE
            p.strokeWidth = context.dp(2).toFloat()
            cv.drawRect(left, top, width - p.strokeWidth, bottom, p)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) onDay((e.y.toInt() / row).coerceIn(0, 6))
        return true
    }
}

class AppInfo(val pkg: String, val name: String, val icon: Drawable)

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var root: LinearLayout
    private var apps: List<AppInfo>? = null
    private var editing: Pair<String, String>? = null
    private var selectedDay = 0
    private val updaters = mutableListOf<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            updaters.forEach { it() }
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(40))
        }
        setContentView(ScrollView(this).apply { addView(root) })
        loadApps()
    }

    private fun loadApps() = thread {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = packageManager.queryIntentActivities(query, 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in listOf(packageName, "com.android.settings") }
            .map {
                AppInfo(it.activityInfo.packageName,
                    it.loadLabel(packageManager).toString(), it.loadIcon(packageManager))
            }
            .sortedBy { it.name.lowercase() }
        runOnUiThread {
            apps = list
            if (editing == null && !isDestroyed) showList()
        }
    }

    override fun onResume() {
        super.onResume()
        KeepAliveService.start(this)
        Guard.restore(this)
        editing?.let { showEditor(it.first, it.second) } ?: showList()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (editing != null) showList() else super.onBackPressed()
    }

    private fun clear() {
        root.removeAllViews()
        updaters.clear()
    }

    private fun toggle(get: () -> Boolean, set: (Boolean) -> Unit): TextView {
        lateinit var v: TextView
        fun paint() {
            v.text = if (get()) "ON" else "OFF"
            v.background = brutal(if (get()) GREEN else WHITE)
            v.setPadding(dp(12), dp(8), dp(17), dp(13))
        }
        v = tile("", WHITE) { set(!get()); paint(); updaters.forEach { it() } }
        v.minWidth = dp(68)
        paint()
        return v
    }

    private fun showList() {
        editing = null
        clear()

        val head = root.put(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }, 0)
        head.addView(ImageView(this).apply { setImageResource(R.drawable.ic_logo) }, dp(72), dp(72))
        head.addView(label("FOCUSGUARD", 26f, true))

        val prefs = getSharedPreferences("focusguard", MODE_PRIVATE)
        prefs.getString("crash", null)?.let { error ->
            val box = root.put(card(WHITE))
            box.put(label("ERROR TERAKHIR", 16f, true), 0)
            box.put(label(error.lineSequence().take(4).joinToString("\n"), 11f))
            box.put(tile("SALIN DAN HAPUS", YELLOW) {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("error", error))
                prefs.edit().remove("crash").apply()
                showList()
            })
        }

        val warn = root.put(card(RED))
        warn.put(label("Layanan Aksesibilitas mati. Pemblokiran tidak berjalan.", 15f, true), 0)
        warn.put(tile("NYALAKAN", YELLOW) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        val master = root.put(card(YELLOW), 14)
        val count = master.put(label("", 20f, true), 0)
        master.put(label("Saklar utama pemblokiran"))
        master.put(toggle({ store.master }, { store.master = it }))

        root.put(tile("ANTI MATI", BLUE) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }, 14)

        updaters.add {
            warn.visibility = if (Guard.serviceOn(this)) View.GONE else View.VISIBLE
            count.text = "${store.apps.size} APLIKASI DIBATASI"
        }

        val loaded = apps
        if (loaded == null) root.put(label("Memuat aplikasi...", 16f, true), 20)
        val selected = store.apps
        loaded?.sortedBy { it.pkg !in selected }?.forEach { app ->
            val row = root.put(card(WHITE).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { showEditor(app.pkg, app.name) }
            })
            row.addView(ImageView(this).apply { setImageDrawable(app.icon) }, dp(44), dp(44))
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
            }
            texts.addView(label(app.name, 16f, true))
            val status = label("", 13f)
            texts.addView(status)
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(toggle({ app.pkg in store.apps }, { store.setEnabled(app.pkg, it) }))
            updaters.add {
                status.text = when {
                    app.pkg !in store.apps -> "Ketuk untuk atur jadwal"
                    !store.master -> "Saklar utama mati"
                    store.rules(app.pkg).isEmpty() -> "Belum ada jadwal"
                    store.blockedNow(app.pkg) -> "DIBLOKIR SEKARANG"
                    else -> "Bisa dibuka sekarang"
                }
            }
        }
        updaters.forEach { it() }
    }

    private fun showEditor(pkg: String, name: String) {
        editing = pkg to name
        clear()
        val rules = store.rules(pkg)
        fun update() {
            store.save(pkg, rules)
            showEditor(pkg, name)
        }

        root.put(tile("KEMBALI", WHITE, R.drawable.ic_back) { showList() }, 0, -2)
        root.put(label(name, 28f, true), 14)

        val enable = root.put(card(YELLOW))
        enable.put(label("Batasi aplikasi ini", 16f, true), 0)
        enable.put(toggle({ pkg in store.apps }, { store.setEnabled(pkg, it); showEditor(pkg, name) }))

        val week = root.put(card(WHITE), 14)
        week.put(label("MINGGU INI", 18f, true), 0)
        week.put(label("Hijau: bisa dibuka. Merah: diblokir. Ketuk hari untuk detail.", 12f))
        val detail = label("", 14f, true)
        fun showDay(d: Int) {
            selectedDay = d
            detail.text = "${DAYS[d]}: ${openRanges(rules, d)}"
        }
        week.put(WeekView(this, rules, ::showDay))
        week.put(detail)
        showDay(selectedDay)

        rules.forEachIndexed { i, r ->
            val box = root.put(card(BLUE), 14)
            box.put(label("JADWAL ${i + 1}", 18f, true), 0)
            val chips = box.put(LinearLayout(this))
            DAYS.forEachIndexed { d, day ->
                val chip = tile(day.take(3), if (r.has(d)) YELLOW else WHITE) {
                    r.days = r.days xor (1 shl d)
                    update()
                }
                chip.textSize = 10f
                chip.setPadding(0, dp(10), dp(5), dp(15))
                chips.addView(chip, LinearLayout.LayoutParams(0, -2, 1f))
            }
            box.put(tile("PILIH SEMUA HARI", WHITE) { r.days = 127; update() })

            fun times(title: String, a: Int, b: Int, set: (Boolean, Int) -> Unit) {
                box.put(label(title, 14f, true), 14)
                val line = box.put(LinearLayout(this))
                listOf(a, b).forEachIndexed { n, value ->
                    line.addView(tile((if (n == 0) "Dari " else "Sampai ") + hm(value), WHITE) {
                        TimePickerDialog(this, { _, h, m -> set(n == 0, h * 60 + m); update() },
                            value / 60, value % 60, true).show()
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                }
            }

            val allDay = r.blockStart == r.blockEnd
            box.put(tile(if (allDay) "BLOKIR 24 JAM" else "BLOKIR JAM TERTENTU",
                if (allDay) RED else WHITE) {
                r.blockStart = if (allDay) 9 * 60 else 0
                r.blockEnd = if (allDay) 21 * 60 else 0
                update()
            })
            if (!allDay) times("Jam pemblokiran", r.blockStart, r.blockEnd) { first, v ->
                if (first) r.blockStart = v else r.blockEnd = v
            }
            times("Jam boleh dibuka", r.accessStart, r.accessEnd) { first, v ->
                if (first) r.accessStart = v else r.accessEnd = v
            }
            if (r.accessStart == r.accessEnd) box.put(label("Jam sama berarti tanpa akses.", 12f))
            box.put(tile("HAPUS JADWAL", RED, R.drawable.ic_trash) { rules.removeAt(i); update() }, 14)
        }
        root.put(tile("TAMBAH JADWAL", GREEN, R.drawable.ic_plus) {
            rules.add(Rule())
            update()
        }, 14)
    }
}
