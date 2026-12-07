package com.cute.schedule

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class ScheduleRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("cute_schedule", Context.MODE_PRIVATE)

    fun loadConfig(): ScheduleConfig {
        val json = prefs.getString(KEY_DAYS, null) ?: return DefaultSchedule.config
        val days = runCatching { parseDays(json) }.getOrNull() ?: return DefaultSchedule.config
        return DefaultSchedule.config.copy(days = days)
    }

    fun saveLessons(days: Map<DayOfWeek, List<String>>) {
        prefs.edit().putString(KEY_DAYS, daysToJson(days)).apply()
    }

    fun resetLessons() {
        prefs.edit().remove(KEY_DAYS).apply()
    }

    /* ---------- Симуляция времени ---------- */

    val simEnabled: Boolean
        get() = prefs.getBoolean(KEY_SIM_ON, false)

    fun offsetMs(): Long = if (simEnabled) prefs.getLong(KEY_SIM_OFFSET, 0L) else 0L

    /** Текущее время (реальное или симулированное; время идёт дальше от выбранной точки). */
    fun now(): LocalDateTime {
        val ms = System.currentTimeMillis() + offsetMs()
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    }

    fun startSimulation(day: DayOfWeek, time: LocalTime) {
        val zone = ZoneId.systemDefault()
        val monday = LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val date = monday.plusDays((day.value - 1).toLong())
        val target = LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
        prefs.edit()
            .putBoolean(KEY_SIM_ON, true)
            .putLong(KEY_SIM_OFFSET, target - System.currentTimeMillis())
            .apply()
    }

    fun stopSimulation() {
        prefs.edit().putBoolean(KEY_SIM_ON, false).putLong(KEY_SIM_OFFSET, 0L).apply()
    }

    private fun daysToJson(days: Map<DayOfWeek, List<String>>): String {
        val root = JSONObject()
        DayOfWeek.values().forEach { d -> root.put(d.name, JSONArray(days[d] ?: emptyList<String>())) }
        return root.toString()
    }

    private fun parseDays(json: String): Map<DayOfWeek, List<String>> {
        val root = JSONObject(json)
        return DayOfWeek.values().associateWith { d ->
            val arr = root.optJSONArray(d.name) ?: JSONArray()
            (0 until arr.length()).map { arr.optString(it, "") }
        }
    }

    private companion object {
        const val KEY_DAYS = "days_json"
        const val KEY_SIM_ON = "sim_on"
        const val KEY_SIM_OFFSET = "sim_offset"
    }
}
