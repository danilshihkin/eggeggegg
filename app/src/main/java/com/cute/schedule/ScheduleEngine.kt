package com.cute.schedule

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

sealed class DayState {
    abstract val now: LocalDateTime

    data class Lesson(
        override val now: LocalDateTime,
        val index: Int,
        val total: Int,
        val subject: String,
        val bell: Bell,
        val remainingSec: Long,
        val progress: Float,
        val breakAfterMin: Long?,
        val nextSubject: String?,
        val lessons: List<String>
    ) : DayState()

    data class Break(
        override val now: LocalDateTime,
        val afterIndex: Int,
        val nextIndex: Int,
        val total: Int,
        val lengthMin: Long,
        val start: LocalTime,
        val end: LocalTime,
        val nextSubject: String,
        val remainingSec: Long,
        val progress: Float,
        val lessons: List<String>
    ) : DayState()

    data class BeforeSchool(
        override val now: LocalDateTime,
        val total: Int,
        val firstSubject: String,
        val firstStart: LocalTime,
        val remainingSec: Long,
        val lessons: List<String>
    ) : DayState()

    data class Off(
        override val now: LocalDateTime,
        val finishedToday: Boolean,
        val nextDate: LocalDate?,
        val nextStart: LocalTime?,
        val nextLessons: List<String>
    ) : DayState()
}

object ScheduleEngine {

    /** За сколько секунд до 1-го урока виджет начинает тикать каждую минуту. */
    const val ACTIVE_BEFORE_SEC = 3 * 3600L

    fun compute(now: LocalDateTime, cfg: ScheduleConfig): DayState {
        val lessons = cfg.lessonsFor(now.dayOfWeek)
        val total = lessons.size
        if (total == 0) return off(now, cfg, finishedToday = false)

        val bells = cfg.bells
        val t = now.toLocalTime()

        if (t.isBefore(bells[0].start)) {
            return DayState.BeforeSchool(
                now, total, lessons[0], bells[0].start, secondsUntil(t, bells[0].start), lessons
            )
        }

        for (i in 0 until total) {
            val b = bells[i]
            val isLast = i == total - 1
            if (!t.isBefore(b.start) && t.isBefore(b.end)) {
                return DayState.Lesson(
                    now = now,
                    index = i,
                    total = total,
                    subject = lessons[i],
                    bell = b,
                    remainingSec = secondsUntil(t, b.end),
                    progress = progress(t, b.start, b.end),
                    breakAfterMin = if (isLast) null else cfg.breakAfter(i),
                    nextSubject = if (isLast) null else lessons[i + 1],
                    lessons = lessons
                )
            }
            if (!isLast) {
                val n = bells[i + 1]
                if (!t.isBefore(b.end) && t.isBefore(n.start)) {
                    return DayState.Break(
                        now = now,
                        afterIndex = i,
                        nextIndex = i + 1,
                        total = total,
                        lengthMin = Duration.between(b.end, n.start).toMinutes(),
                        start = b.end,
                        end = n.start,
                        nextSubject = lessons[i + 1],
                        remainingSec = secondsUntil(t, n.start),
                        progress = progress(t, b.end, n.start),
                        lessons = lessons
                    )
                }
            }
        }
        return off(now, cfg, finishedToday = true)
    }

    /** Момент следующего обновления: ближайший звонок, начало минуты (когда идёт отсчёт) или полночь. */
    fun nextUpdate(now: LocalDateTime, cfg: ScheduleConfig, state: DayState): LocalDateTime {
        val today = now.toLocalDate()
        var best = today.plusDays(1).atStartOfDay()
        fun consider(c: LocalDateTime) {
            if (c.isAfter(now) && c.isBefore(best)) best = c
        }

        val lessons = cfg.lessonsFor(now.dayOfWeek)
        for (i in lessons.indices) {
            consider(today.atTime(cfg.bells[i].start))
            consider(today.atTime(cfg.bells[i].end))
        }

        val perMinute = when (state) {
            is DayState.Lesson, is DayState.Break -> true
            is DayState.BeforeSchool -> state.remainingSec <= ACTIVE_BEFORE_SEC
            is DayState.Off -> false
        }
        if (perMinute) {
            consider(now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1))
        } else if (state is DayState.BeforeSchool) {
            consider(now.plusMinutes(15))
        }
        return best
    }

    private fun off(now: LocalDateTime, cfg: ScheduleConfig, finishedToday: Boolean): DayState.Off {
        val today = now.toLocalDate()
        for (k in 1L..7L) {
            val d = today.plusDays(k)
            val l = cfg.lessonsFor(d.dayOfWeek)
            if (l.isNotEmpty()) return DayState.Off(now, finishedToday, d, cfg.bells[0].start, l)
        }
        return DayState.Off(now, finishedToday, null, null, emptyList())
    }

    /** Секунды до target, округлённые ВВЕРХ. Никогда не отрицательные. */
    private fun secondsUntil(t: LocalTime, target: LocalTime): Long {
        val nanos = Duration.between(t, target).toNanos()
        return if (nanos <= 0) 0L else (nanos + 999_999_999L) / 1_000_000_000L
    }

    private fun progress(t: LocalTime, start: LocalTime, end: LocalTime): Float {
        val total = Duration.between(start, end).toMillis()
        if (total <= 0) return 1f
        return (Duration.between(start, t).toMillis().toFloat() / total).coerceIn(0f, 1f)
    }
}
