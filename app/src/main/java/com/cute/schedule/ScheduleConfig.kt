package com.cute.schedule

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime

/* ================== КОНФИГ РАСПИСАНИЯ ==================
 * Звонки меняются только здесь.
 * Уроки можно менять тут (по умолчанию) или в приложении (вкладка «Уроки»).
 * ======================================================= */
object DefaultSchedule {
    private fun bell(start: String, end: String) = Bell(LocalTime.parse(start), LocalTime.parse(end))

    val config = ScheduleConfig(
        bells = listOf(
            bell("09:00", "09:40"), // 1 (перемена 15)
            bell("09:55", "10:35"), // 2 (перемена 10)
            bell("10:45", "11:25"), // 3 (перемена 15)
            bell("11:40", "12:20"), // 4 (перемена 15)
            bell("12:35", "13:15"), // 5 (перемена 10)
            bell("13:25", "14:05"), // 6 (перемена 10)
            bell("14:15", "14:55"), // 7 (перемена 5)
            bell("15:00", "15:40"), // 8 (перемена 5)
            bell("15:45", "16:25")  // 9
        ),
        days = mapOf(
            DayOfWeek.MONDAY to listOf(
                "Разговор о важном", "Алгебра", "Алгебра", "География", "Русский", "Физра", "История"
            ),
            DayOfWeek.TUESDAY to listOf(
                "Геометрия", "Английский", "Русский", "Литература", "Физра", "Физика", "Физика"
            ),
            DayOfWeek.WEDNESDAY to listOf(
                "Кл. Час", "Английский", "Изо", "Русский", "Вероятность и статистика", "Технология", "Технология"
            ),
            DayOfWeek.THURSDAY to listOf(
                "Алгебра", "Алгебра", "Музыка", "Английский", "География", "Биология", "Литература"
            ),
            DayOfWeek.FRIDAY to listOf(
                "История", "Геометрия", "История", "Русский", "Геометрия", "Инфографика"
            ),
            DayOfWeek.SATURDAY to emptyList(),
            DayOfWeek.SUNDAY to emptyList()
        )
    )
}

data class Bell(val start: LocalTime, val end: LocalTime)

data class ScheduleConfig(
    val bells: List<Bell>,
    val days: Map<DayOfWeek, List<String>>
) {
    /** Уроки дня: не больше, чем звонков; пустые в конце отбрасываются, пустые в середине = «Окно». */
    fun lessonsFor(day: DayOfWeek): List<String> =
        (days[day] ?: emptyList())
            .take(bells.size)
            .dropLastWhile { it.isBlank() }
            .map { it.trim().ifEmpty { "Окно 🪟" } }

    /** Длительность перемены после урока index (в минутах), null если звонка дальше нет. */
    fun breakAfter(index: Int): Long? {
        if (index < 0 || index + 1 >= bells.size) return null
        return Duration.between(bells[index].end, bells[index + 1].start).toMinutes().coerceAtLeast(0)
    }
}
