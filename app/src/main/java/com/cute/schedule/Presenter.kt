package com.cute.schedule

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Mood(val accent: Int, val soft: Int, val bg: Int) {
    LESSON(0xFF6366F1.toInt(), 0xFFA5B4FC.toInt(), R.drawable.bg_widget_lesson),
    BREAK(0xFF10B981.toInt(), 0xFF6EE7B7.toInt(), R.drawable.bg_widget_break),
    BEFORE(0xFF38BDF8.toInt(), 0xFF7DD3FC.toInt(), R.drawable.bg_widget_before),
    OFF(0xFF64748B.toInt(), 0xFFCBD5E1.toInt(), R.drawable.bg_widget_off)
}

data class Presentation(
    val mood: Mood,
    val badge: String,
    val title: String,
    val sub: String,
    val timer: String,
    val next: String,
    val progress: Float?
)

enum class RowStatus { PAST, CURRENT, NEXT, NORMAL }

data class FeedRow(
    val index: Int,
    val name: String,
    val start: LocalTime,
    val end: LocalTime,
    val gapAfter: Long?,
    val status: RowStatus
)

data class Feed(val title: String, val rows: List<FeedRow>, val focus: Int)

object Ru {
    private val DAYS = arrayOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
    private val SHORT = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    private val MONTHS = arrayOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")
    private val HM = DateTimeFormatter.ofPattern("HH:mm")
    private val HMS = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun day(d: DayOfWeek) = DAYS[d.value - 1]
    fun dayShort(d: DayOfWeek) = SHORT[d.value - 1]
    fun dayMonth(d: LocalDate) = "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"
    fun date(d: LocalDate) = "${day(d.dayOfWeek)}, ${dayMonth(d)}"
    fun hm(t: LocalTime): String = t.format(HM)
    fun hms(t: LocalTime): String = t.format(HMS)

    fun plural(n: Int, one: String, few: String, many: String): String {
        val n10 = n % 10
        val n100 = n % 100
        return when {
            n10 == 1 && n100 != 11 -> one
            n10 in 2..4 && n100 !in 12..14 -> few
            else -> many
        }
    }

    fun lessonsCount(n: Int) = "$n ${plural(n, "урок", "урока", "уроков")}"

    /** «08 мин» / «1 ч 05 мин». Минуты округляются вверх, минимум 0. */
    fun minutesLeft(sec: Long): String {
        val m = (sec.coerceAtLeast(0L) + 59L) / 60L
        return if (m < 60) String.format(Locale.ROOT, "%02d мин", m)
        else String.format(Locale.ROOT, "%d ч %02d мин", m / 60, m % 60)
    }

    /** «14:32» / «1:02:03». Никогда не отрицательное. */
    fun clock(sec: Long): String {
        val s = sec.coerceAtLeast(0L)
        val h = s / 3600
        val m = s % 3600 / 60
        val ss = s % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, ss)
        else String.format(Locale.ROOT, "%02d:%02d", m, ss)
    }
}

object Presenter {

    fun present(s: DayState, withSeconds: Boolean): Presentation {
        fun left(sec: Long) = if (withSeconds) Ru.clock(sec) else Ru.minutesLeft(sec)

        return when (s) {
            is DayState.Lesson -> Presentation(
                mood = Mood.LESSON,
                badge = "Урок ${s.index + 1} из ${s.total}",
                title = s.subject,
                sub = "${Ru.hm(s.bell.start)} – ${Ru.hm(s.bell.end)}",
                timer = (if (s.nextSubject == null) "До конца уроков: " else "До перемены: ") + left(s.remainingSec),
                next = if (s.nextSubject != null)
                    "☕ Перемена ${s.breakAfterMin ?: 0} мин → Далее: ${s.nextSubject}"
                else "🎀 Последний урок, ещё чуть-чуть~",
                progress = s.progress
            )

            is DayState.Break -> Presentation(
                mood = Mood.BREAK,
                badge = "Перемена · ${s.nextIndex + 1} из ${s.total}",
                title = "Перемена (${s.lengthMin} мин) ☕",
                sub = "${Ru.hm(s.start)} – ${Ru.hm(s.end)}",
                timer = "До звонка: " + left(s.remainingSec),
                next = "Далее (${s.nextIndex + 1}-й урок): ${s.nextSubject} • ${Ru.hm(s.end)}",
                progress = s.progress
            )

            is DayState.BeforeSchool -> Presentation(
                mood = Mood.BEFORE,
                badge = Ru.lessonsCount(s.total),
                title = "Скоро начало уроков 🌸",
                sub = s.lessons.joinToString(" · "),
                timer = if (!withSeconds && s.remainingSec > ScheduleEngine.ACTIVE_BEFORE_SEC)
                    "До 1-го звонка: больше 3 ч 😴"
                else "До 1-го звонка: " + left(s.remainingSec),
                next = "1-й урок: ${s.firstSubject} в ${Ru.hm(s.firstStart)}",
                progress = null
            )

            is DayState.Off -> {
                val sub = if (s.finishedToday) "Уроки закончились, ты умничка 💕"
                else "Выходной, отдыхай, зайка 🎀"
                val badge = if (s.finishedToday) "Свободен ✨" else "Выходной ✨"
                val nextDate = s.nextDate
                val nextStart = s.nextStart
                if (nextDate == null || nextStart == null || s.nextLessons.isEmpty()) {
                    Presentation(Mood.OFF, badge, "На сегодня уроков нет", sub,
                        "Расписание пустое 🥺", "Добавь уроки в приложении", null)
                } else {
                    val today = s.now.toLocalDate()
                    val whenTxt = if (nextDate == today.plusDays(1))
                        "завтра, ${Ru.dayShort(nextDate.dayOfWeek)} ${Ru.dayMonth(nextDate)}"
                    else Ru.date(nextDate)
                    Presentation(
                        mood = Mood.OFF,
                        badge = badge,
                        title = "На сегодня уроков нет",
                        sub = sub,
                        timer = "Далее: $whenTxt",
                        next = "1-й урок: ${s.nextLessons[0]} в ${Ru.hm(nextStart)}",
                        progress = null
                    )
                }
            }
        }
    }

    fun feed(s: DayState, cfg: ScheduleConfig): Feed {
        val (lessons, focus, title) = when (s) {
            is DayState.Lesson -> Triple(s.lessons, s.index, "🎀 Сегодня ${Ru.lessonsCount(s.total)}")
            is DayState.Break -> Triple(s.lessons, s.nextIndex, "🎀 Сегодня ${Ru.lessonsCount(s.total)}")
            is DayState.BeforeSchool -> Triple(s.lessons, 0, "🎀 Сегодня ${Ru.lessonsCount(s.total)}")
            is DayState.Off -> {
                val d = s.nextDate
                val t = if (d != null) "📅 ${Ru.day(d.dayOfWeek)}: ${Ru.lessonsCount(s.nextLessons.size)}"
                else "Расписание пустое 🥺"
                Triple(s.nextLessons, 0, t)
            }
        }
        val rows = lessons.mapIndexed { i, name ->
            FeedRow(
                index = i,
                name = name,
                start = cfg.bells[i].start,
                end = cfg.bells[i].end,
                gapAfter = if (i < lessons.size - 1) cfg.breakAfter(i) else null,
                status = statusOf(s, i)
            )
        }
        return Feed(title, rows, focus)
    }

    private fun statusOf(s: DayState, i: Int): RowStatus = when (s) {
        is DayState.Lesson -> when {
            i < s.index -> RowStatus.PAST
            i == s.index -> RowStatus.CURRENT
            else -> RowStatus.NORMAL
        }
        is DayState.Break -> when {
            i <= s.afterIndex -> RowStatus.PAST
            i == s.nextIndex -> RowStatus.NEXT
            else -> RowStatus.NORMAL
        }
        is DayState.BeforeSchool -> if (i == 0) RowStatus.NEXT else RowStatus.NORMAL
        is DayState.Off -> RowStatus.NORMAL
    }
}
