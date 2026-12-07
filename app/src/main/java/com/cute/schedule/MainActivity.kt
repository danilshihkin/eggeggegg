@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.cute.schedule

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalTime
import kotlin.math.roundToInt

private val Bg0 = Color(0xFF0D0F14)
private val Bg1 = Color(0xFF171B26)
private val Glass = Color(0x0FFFFFFF)
private val GlassStroke = Color(0x1AFFFFFF)
private val Pink = Color(0xFFF9A8D4)
private val TextMain = Color(0xFFF8FAFC)
private val TextDim = Color(0xFF94A3B8)
private val Tnum = TextStyle(fontFeatureSettings = "tnum")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = ScheduleRepository(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Pink,
                    onPrimary = Color(0xFF3B0A26),
                    secondary = Color(0xFF6366F1),
                    background = Bg0,
                    surface = Bg1
                )
            ) {
                CuteApp(repo) { WidgetUpdater.updateAll(applicationContext) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        WidgetUpdater.updateAll(applicationContext)
    }
}

@Composable
fun CuteApp(repo: ScheduleRepository, onChanged: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var config by remember { mutableStateOf(repo.loadConfig()) }
    val tabs = listOf("✨ Сейчас", "📚 Уроки", "🧪 Симуляция")

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg0, Bg1)))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Text(
                "🎀 Расписание~", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)
            )
            Text(
                "Гимназия № 6 · Мурманск", color = Pink, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Glass)
                    .border(1.dp, GlassStroke, RoundedCornerShape(50))
                    .padding(4.dp)
            ) {
                tabs.forEachIndexed { i, title ->
                    val sel = tab == i
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) Pink.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { tab = i }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            title, color = if (sel) Pink else TextDim, fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
            when (tab) {
                0 -> NowScreen(repo, config)
                1 -> EditorScreen(
                    config = config,
                    onSave = { days -> repo.saveLessons(days); config = repo.loadConfig(); onChanged() },
                    onReset = { repo.resetLessons(); config = repo.loadConfig(); onChanged() }
                )
                else -> SimScreen(repo, onChanged)
            }
        }
    }
}

/* ---------------- Вкладка «Сейчас» (тик каждую секунду) ---------------- */

@Composable
fun NowScreen(repo: ScheduleRepository, config: ScheduleConfig) {
    var now by remember { mutableStateOf(repo.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = repo.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }
    val state = ScheduleEngine.compute(now, config)
    val p = Presenter.present(state, withSeconds = true)
    val feed = Presenter.feed(state, config)
    val accent = Color(p.mood.accent)
    val soft = Color(p.mood.soft)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${Ru.date(now.toLocalDate())} · ${Ru.hms(now.toLocalTime())}",
                        color = TextDim, fontSize = 13.sp, style = Tnum, modifier = Modifier.weight(1f)
                    )
                    Pill(p.badge, soft)
                }
                if (repo.simEnabled) {
                    Text("🧪 Включена симуляция времени", color = Pink, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        item {
            GlassCard(border = accent.copy(alpha = 0.55f)) {
                Text(p.title, color = TextMain, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.sub, color = TextDim, fontSize = 14.sp, style = Tnum,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Text(p.timer, color = soft, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, style = Tnum)
                Spacer(Modifier.height(6.dp))
                Text(p.next, color = TextMain, fontSize = 14.sp)
                val pr = p.progress
                if (pr != null) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { pr },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
                        color = accent,
                        trackColor = Color(0x1AFFFFFF)
                    )
                    Text("${(pr * 100).toInt()}% прошло", color = TextDim, fontSize = 11.sp, style = Tnum,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        item { Text(feed.title, color = Pink, fontWeight = FontWeight.SemiBold) }
        items(feed.rows) { r -> FeedRowView(r, accent) }
    }
}

@Composable
private fun FeedRowView(r: FeedRow, accent: Color) {
    val (bg, border, textColor) = when (r.status) {
        RowStatus.PAST -> Triple(Color(0x05FFFFFF), Color.Transparent, Color(0x66FFFFFF))
        RowStatus.CURRENT -> Triple(accent.copy(alpha = 0.14f), accent, TextMain)
        RowStatus.NEXT -> Triple(accent.copy(alpha = 0.10f), accent.copy(alpha = 0.7f), TextMain)
        RowStatus.NORMAL -> Triple(Glass, GlassStroke, Color(0xFFCBD5E1))
    }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${r.index + 1}", color = Pink, fontWeight = FontWeight.Bold, style = Tnum,
                modifier = Modifier.width(24.dp))
            Text(
                r.name, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (r.status == RowStatus.CURRENT) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f)
            )
            Text("${Ru.hm(r.start)}–${Ru.hm(r.end)}", color = textColor, fontSize = 13.sp, style = Tnum)
        }
        r.gapAfter?.let {
            Text("☕ перемена $it мин", color = TextDim, fontSize = 11.sp,
                modifier = Modifier.padding(start = 14.dp, top = 4.dp))
        }
    }
}

/* ---------------- Вкладка «Уроки» (редактор) ---------------- */

@Composable
fun EditorScreen(
    config: ScheduleConfig,
    onSave: (Map<DayOfWeek, List<String>>) -> Unit,
    onReset: () -> Unit
) {
    var day by remember { mutableStateOf(DayOfWeek.MONDAY) }
    var saved by remember { mutableStateOf(false) }
    val drafts = remember(config) {
        mutableStateMapOf<DayOfWeek, List<String>>().apply {
            DayOfWeek.values().forEach { put(it, config.days[it] ?: emptyList()) }
        }
    }
    val list = drafts[day] ?: emptyList()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { DayPicker(day) { day = it } }
        itemsIndexed(list) { i, name ->
            val bell = config.bells.getOrNull(i)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { v ->
                        val cur = (drafts[day] ?: emptyList()).toMutableList()
                        if (i < cur.size) {
                            cur[i] = v
                            drafts[day] = cur
                            saved = false
                        }
                    },
                    label = {
                        Text("${i + 1} урок" + (bell?.let { " · ${Ru.hm(it.start)}–${Ru.hm(it.end)}" } ?: ""))
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    val cur = (drafts[day] ?: emptyList()).toMutableList()
                    if (i < cur.size) {
                        cur.removeAt(i)
                        drafts[day] = cur
                        saved = false
                    }
                }) { Text("✕", color = Pink, fontSize = 18.sp) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        drafts[day] = (drafts[day] ?: emptyList()) + ""
                        saved = false
                    },
                    enabled = list.size < config.bells.size,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("+ Добавить урок") }
                Button(
                    onClick = {
                        onSave(drafts.mapValues { (_, v) -> v.map { it.trim() }.dropLastWhile { it.isEmpty() } })
                        saved = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (saved) "Сохранено ✨" else "💾 Сохранить и обновить виджет") }
                TextButton(onClick = { onReset(); saved = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("Сбросить к расписанию по умолчанию", color = TextDim)
                }
                Text("Пустое поле в середине дня = «Окно». Звонки меняются в ScheduleConfig.kt.",
                    color = TextDim, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text("🔔 Звонки", color = Pink, fontWeight = FontWeight.SemiBold)
                config.bells.forEachIndexed { i, b ->
                    val gap = config.breakAfter(i)
                    Text(
                        "${i + 1}. ${Ru.hm(b.start)} – ${Ru.hm(b.end)}" + (gap?.let { "   ☕ $it мин" } ?: ""),
                        color = TextMain, fontSize = 13.sp, style = Tnum
                    )
                }
            }
        }
    }
}

/* ---------------- Вкладка «Симуляция» ---------------- */

@Composable
fun SimScreen(repo: ScheduleRepository, onChanged: () -> Unit) {
    var enabled by remember { mutableStateOf(repo.simEnabled) }
    var day by remember { mutableStateOf(DayOfWeek.MONDAY) }
    var minutes by remember { mutableIntStateOf(10 * 60) }
    var simNow by remember { mutableStateOf(repo.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            simNow = repo.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }

    fun start(d: DayOfWeek, m: Int) {
        val safe = m.coerceIn(0, 1439)
        repo.startSimulation(d, LocalTime.of(safe / 60, safe % 60))
        day = d
        minutes = safe
        enabled = true
        simNow = repo.now()
        onChanged()
    }

    val presets = listOf(
        "🟣 Урок (Пн 10:00)" to (DayOfWeek.MONDAY to 600),
        "🟢 Перемена 15 мин (Пн 09:45)" to (DayOfWeek.MONDAY to 585),
        "🔵 До уроков (Вт 08:35)" to (DayOfWeek.TUESDAY to 515),
        "🎀 Последний урок (Пт 13:50)" to (DayOfWeek.FRIDAY to 830),
        "⚪ Вечер пятницы (Пт 18:00)" to (DayOfWeek.FRIDAY to 1080),
        "💤 Суббота (Сб 12:00)" to (DayOfWeek.SATURDAY to 720)
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (enabled) "🧪 Симуляция включена" else "🕒 Реальное время",
                        color = TextMain, fontWeight = FontWeight.Bold)
                    Text("${Ru.date(simNow.toLocalDate())} · ${Ru.hms(simNow.toLocalTime())}",
                        color = TextDim, fontSize = 13.sp, style = Tnum)
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        if (on) start(day, minutes) else {
                            repo.stopSimulation()
                            enabled = false
                            simNow = repo.now()
                            onChanged()
                        }
                    }
                )
            }
            Text("Время идёт дальше от выбранной точки. Виджет на столе тоже переключается.",
                color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Text("Быстрые сценарии", color = Pink, fontWeight = FontWeight.SemiBold)
        presets.forEach { (label, target) ->
            OutlinedButton(onClick = { start(target.first, target.second) }, modifier = Modifier.fillMaxWidth()) {
                Text(label)
            }
        }

        Text("Своё время", color = Pink, fontWeight = FontWeight.SemiBold)
        DayPicker(day) { day = it }
        Text(
            "Время: %02d:%02d".format(minutes / 60, minutes % 60),
            color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = Tnum
        )
        Slider(
            value = minutes.toFloat(),
            onValueChange = { minutes = it.roundToInt().coerceIn(0, 1439) },
            valueRange = 0f..1439f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-5, -1, 1, 5).forEach { d ->
                OutlinedButton(onClick = { minutes = (minutes + d).coerceIn(0, 1439) }, modifier = Modifier.weight(1f)) {
                    Text(if (d > 0) "+$d" else "$d")
                }
            }
        }
        Button(onClick = { start(day, minutes) }, modifier = Modifier.fillMaxWidth()) {
            Text("Запустить симуляцию ✨")
        }
        Spacer(Modifier.height(24.dp))
    }
}

/* ---------------- Общие компоненты ---------------- */

@Composable
private fun DayPicker(selected: DayOfWeek, onSelect: (DayOfWeek) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DayOfWeek.values().forEach { d ->
            FilterChip(selected = d == selected, onClick = { onSelect(d) }, label = { Text(Ru.dayShort(d)) })
        }
    }
}

@Composable
private fun GlassCard(border: Color = GlassStroke, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Glass)
            .border(1.dp, border, RoundedCornerShape(24.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 12.sp, style = Tnum,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}
