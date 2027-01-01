package com.focusguard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

val DAYS = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

fun hm(m: Int) = "%02d.%02d".format(m / 60, m % 60)

fun now(): Pair<Int, Int> {
    val c = Calendar.getInstance()
    return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 to
        c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}

data class Rule(
    var days: Int = 127,
    var blockStart: Int = 0,
    var blockEnd: Int = 0,          // sama = 24 jam
    var accessStart: Int = 17 * 60,
    var accessEnd: Int = 18 * 60    // sama = tanpa akses
) {
    fun has(d: Int) = days and (1 shl d) != 0

    fun active(d: Int, m: Int) = when {
        blockStart == blockEnd -> has(d)
        blockStart < blockEnd -> has(d) && m >= blockStart && m < blockEnd
        else -> (m >= blockStart && has(d)) || (m < blockEnd && has((d + 6) % 7))
    }

    fun allows(m: Int) =
        if (accessStart <= accessEnd) m >= accessStart && m < accessEnd
        else m >= accessStart || m < accessEnd
}

fun isBlocked(rules: List<Rule>, d: Int, m: Int): Boolean {
    val active = rules.filter { it.active(d, m) }
    return active.isNotEmpty() && active.none { it.allows(m) }
}

fun nextOpen(rules: List<Rule>): String? {
    val (d, m) = now()
    for (i in 1..7 * 1440) {
        val day = (d + (m + i) / 1440) % 7
        val min = (m + i) % 1440
        if (!isBlocked(rules, day, min))
            return if (i < 1440 - m) hm(min) else "${DAYS[day]} ${hm(min)}"
    }
    return null
}

fun openRanges(rules: List<Rule>, d: Int): String {
    val out = mutableListOf<String>()
    var start = -1
    for (m in 0..1440) {
        val open = m < 1440 && !isBlocked(rules, d, m)
        if (open && start < 0) start = m
        if (!open && start >= 0) {
            out.add("${hm(start)}-${if (m == 1440) "24.00" else hm(m)}")
            start = -1
        }
    }
    return if (out.isEmpty()) "diblokir seharian" else "bisa dibuka " + out.joinToString()
}

class Store(context: Context) {
    private val p = context.getSharedPreferences("focusguard", Context.MODE_PRIVATE)

    var master: Boolean
        get() = p.getBoolean("master", true)
        set(v) = p.edit().putBoolean("master", v).apply()

    val apps: Set<String>
        get() = p.getStringSet("apps", emptySet())!!.toSet()

    fun setEnabled(pkg: String, on: Boolean) {
        p.edit().putStringSet("apps", if (on) apps + pkg else apps - pkg).apply()
        if (on && rules(pkg).isEmpty()) save(pkg, listOf(Rule()))
    }

    fun rules(pkg: String): MutableList<Rule> {
        val a = JSONArray(p.getString("rules_$pkg", "[]"))
        return MutableList(a.length()) {
            val o = a.getJSONObject(it)
            Rule(o.getInt("d"), o.getInt("bs"), o.getInt("be"), o.getInt("as"), o.getInt("ae"))
        }
    }

    fun save(pkg: String, list: List<Rule>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("d", it.days).put("bs", it.blockStart)
                .put("be", it.blockEnd).put("as", it.accessStart).put("ae", it.accessEnd))
        }
        p.edit().putString("rules_$pkg", a.toString()).apply()
    }

    fun blockedNow(pkg: String): Boolean {
        if (!master || pkg !in apps) return false
        val (d, m) = now()
        return isBlocked(rules(pkg), d, m)
    }
}
