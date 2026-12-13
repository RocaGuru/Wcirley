package com.mhb.noche

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

val ES: Locale = Locale("pt", "BR")
val BG = Color(0xFF07080B)
val PANEL = Color(0xFF12151B)
val MUTED = Color(0xFF8B93A1)
val CYAN = Color(0xFF22D3EE)
val PINK = Color(0xFFE548C2)
val YELLOW = Color(0xFFFACC15)
val Condensed = FontFamily.SansSerif

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()

        val wanted = buildList {
            add(Manifest.permission.READ_CALENDAR)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { !has(it) }
        if (wanted.isNotEmpty()) permLauncher.launch(wanted.toTypedArray())
        AlarmScheduler.schedule(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = CYAN, surface = PANEL, background = BG)) {
                App(refresh, ::setDim)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideBars()
        refresh++
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    private fun hideBars() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.hide(WindowInsetsCompat.Type.systemBars())
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun setDim(dim: Boolean) {
        val lp = window.attributes
        lp.screenBrightness = if (dim) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }
}

@Composable
fun App(refresh: Int, setDim: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }
    // modo noche automático 23:00–07:00, tocar el reloj lo alterna
    val night = now.hour >= 23 || now.hour < 7
    // automático; mantener pulsado el reloj lo cambia hasta el siguiente cambio automático
    var override by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(night) { override = null }
    val dim = override ?: night
    LaunchedEffect(dim) { setDim(dim) }

    var weather by remember { mutableStateOf<Weather?>(null) }
    LaunchedEffect(refresh) {
        while (true) {
            WeatherRepo.load(ctx)?.let { weather = it }
            delay(30 * 60_000L)
        }
    }

    val today = now.toLocalDate()
    var events by remember { mutableStateOf<List<Ev>>(emptyList()) }
    LaunchedEffect(refresh, today) {
        while (true) {
            events = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                CalendarRepo.load(ctx, LocalDate.now(), 3)
            }
            delay(5 * 60_000L)
        }
    }

    var alarm by remember { mutableStateOf(AlarmStore.load(ctx)) }
    var panel by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { delay(5000); toast = null } }
    androidx.activity.compose.BackHandler(panel != null) { panel = null }
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxSize()
            .background(BG)
            .nightFilter(dim)
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), userScrollEnabled = panel == null) { page ->
            if (page == 0) ClockPage(
                now, weather, dim, alarm,
                toggleDim = { override = !dim },
                openAlarm = { panel = "alarm" },
                openSleep = { panel = "sleep" },
            )
            else AgendaPage(today, events) { scope.launch { pager.animateScrollToPage(0) } }
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(2) { i ->
                Box(
                    Modifier
                        .size(7.dp)
                        .background(
                            if (pager.currentPage == i) Color.White else Color(0xFF4B5563),
                            RoundedCornerShape(50)
                        )
                )
            }
        }
        when (panel) {
            "alarm" -> AlarmPanel(alarm, onCancel = { panel = null }) { a ->
                AlarmStore.save(ctx, a)
                alarm = a
                panel = null
                if (a.enabled) {
                    val mins = ((a.next(System.currentTimeMillis()) - System.currentTimeMillis()) / 60_000L + 1)
                    val d = mins / 1440
                    val h = (mins % 1440) / 60
                    val m = mins % 60
                    toast = "Alarme toca em " + listOfNotNull(
                        if (d > 0) "${d}d" else null, if (h > 0 || d > 0) "${h}h" else null, "${m}min"
                    ).joinToString(" ")
                }
                val ok = AlarmScheduler.schedule(ctx)
                if (!ok && Build.VERSION.SDK_INT >= 31) {
                    runCatching {
                        ctx.startActivity(
                            Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                .setData(Uri.parse("package:" + ctx.packageName))
                        )
                    }
                }
            }
            "sleep" -> SleepPanel(
                onCancel = { panel = null },
                onStart = { what, min -> PlayerState.play(ctx, what, min); panel = null },
                onStop = { PlayerState.stop(ctx); panel = null },
            )
        }
        toast?.let { t ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .background(Color(0xFF1A1F27), RoundedCornerShape(8.dp))
                    .border(2.dp, ORANGE, RoundedCornerShape(8.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) { Text(t, color = ORANGE, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Modo noche: todo en ámbar (escala de grises teñida). */
fun Modifier.nightFilter(on: Boolean): Modifier = if (!on) this else this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawRect(BG)
        drawContent()
        if (Build.VERSION.SDK_INT >= 29) drawRect(Color.White, blendMode = BlendMode.Saturation)
        drawRect(Color(0xFFFF9A3C), blendMode = BlendMode.Multiply)
    }

// ---------------- Página 1: reloj ----------------

@Composable
fun ClockPage(
    now: LocalDateTime, weather: Weather?, dim: Boolean, alarm: AlarmCfg,
    toggleDim: () -> Unit, openAlarm: () -> Unit, openSleep: () -> Unit,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val fmtDate = remember { DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ES) }
    val time = "%02d:%02d".format(now.hour, now.minute)
    // desplazamiento leve cada minuto para no marcar la pantalla AMOLED
    val shiftX = ((now.minute % 5) - 2) * 3
    val shiftY = (((now.minute / 5) % 3) - 1) * 3
    val nowMs = now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 32.dp, end = 32.dp, top = 12.dp, bottom = 20.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures(onLongPress = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            toggleDim()
                        })
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    Modifier
                        .fillMaxWidth(0.78f)
                        .fillMaxHeight(0.92f)
                        .offset(shiftX.dp, shiftY.dp)
                ) { drawPixelClock(time, dim) }
            }
            Text(
                now.format(fmtDate).uppercase(ES),
                color = Color(0xFFE5E7EB),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Condensed,
                letterSpacing = 0.5.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .offset(shiftX.dp, 0.dp)
            )
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Shortcuts()
                Spacer(Modifier.width(14.dp))
                RadioCard(nowMs, openSleep)
                WeatherLane(weather, dim, Modifier.weight(1f).height(64.dp).padding(horizontal = 16.dp))
                WeatherBox(weather, dim)
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 14.dp, end = 24.dp)
        ) { AlarmChip(alarm, openAlarm) }
    }
}

@Composable
fun AlarmChip(a: AlarmCfg, onClick: () -> Unit) {
    val col = if (a.enabled) Color(0xFFFDBA74) else Color(0xFF4B5563)
    Row(
        Modifier
            .height(36.dp)
            .border(2.dp, col, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BellIcon(col)
        Spacer(Modifier.width(8.dp))
        PixelText(if (a.enabled) "%02d:%02d".format(a.hour, a.minute) else "--:--", 2.2.dp, col)
    }
}

@Composable
fun BellIcon(color: Color) {
    val map = listOf("  #  ", " ### ", " ### ", " ### ", "#####", "     ", "  #  ")
    Canvas(Modifier.size(13.dp, 18.dp)) {
        val c = size.width / 5f
        for (r in map.indices) for (k in 0 until 5) if (map[r][k] == '#')
            drawRect(color, androidx.compose.ui.geometry.Offset(k * c, r * c), androidx.compose.ui.geometry.Size(c * 0.9f, c * 0.9f))
    }
}

/** El icono del tiempo cruza de izquierda a derecha por el hueco libre y vuelve a empezar. */
@Composable
fun WeatherLane(w: Weather?, dim: Boolean, modifier: Modifier) {
    if (w == null) { Spacer(modifier); return }
    val map = if (dim) PixelWeather.forCode(w.tCode, true) else PixelWeather.forCode(w.code, w.isDay)
    val anim = rememberInfiniteTransition(label = "tiempo")
    val p by anim.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(if (dim) 45000 else 16000, easing = LinearEasing)),
        label = "x"
    )
    Canvas(modifier.clipToBounds()) {
        val prog = PixelWeather.freeze ?: p
        val side = minOf(size.height * 0.85f, 54.dp.toPx())
        val x = -side + prog * (size.width + side)
        // pequeño vaivén vertical
        val y = (size.height - side) / 2f + kotlin.math.sin(prog * 2f * Math.PI.toFloat() * 3f) * 3.dp.toPx()
        // aparece y desaparece suave en los bordes
        val fade = 36.dp.toPx()
        val a = minOf(1f, (x + side) / fade, (size.width - x) / fade).coerceIn(0f, 1f)
        with(PixelWeather) { drawIcon(map, side, x, y, a * if (dim) 0.7f else 1f) }
    }
}

@Composable
fun WeatherBox(w: Weather?, tomorrow: Boolean) {
    if (w == null) return
    Row(verticalAlignment = Alignment.Bottom) {
        Column(horizontalAlignment = Alignment.End) {
            if (tomorrow) Text("AMANHÃ 8H", color = MUTED, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("${if (tomorrow) w.tTemp else w.temp}°C", color = Color.White, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Condensed)
            Text(
                weatherText(if (tomorrow) w.tCode else w.code).uppercase(ES), color = Color(0xFFE5E7EB),
                fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = Condensed
            )
            if (tomorrow) {
                Text("Máx: ${w.tMax}° / Mín: ${w.tMin}°", color = MUTED, fontSize = 12.sp, lineHeight = 15.sp)
                Text("Chuva: ${w.tRain}%", color = MUTED, fontSize = 12.sp, lineHeight = 15.sp)
            } else {
                Text("Máx: ${w.max}° / Mín: ${w.min}°", color = MUTED, fontSize = 12.sp, lineHeight = 15.sp)
                Text("Umidade: ${w.humidity}% · Chuva: ${w.rain}%", color = MUTED, fontSize = 12.sp, lineHeight = 15.sp)
            }
        }
    }
}

// ---------------- Página 2: agenda ----------------

@Composable
fun AgendaPage(today: LocalDate, events: List<Ev>, back: () -> Unit) {
    val ctx = LocalContext.current
    var done by remember { mutableStateOf(Done.get(ctx)) }
    val colors = listOf(CYAN, PINK, YELLOW)
    Row(
        Modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 22.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText("AGENDA · PROXIMOS 3 DIAS", 2.6.dp, Color.White)
            }
            Spacer(Modifier.height(8.dp))
            for (i in 0 until 3) {
                val d = today.plusDays(i.toLong())
                val evs = events.filter { d >= it.from && d <= it.to }
                DayCard(d, evs, colors[i], done, Modifier.weight(1f)) { key -> done = Done.toggle(ctx, key) }
                if (i < 2) Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.width(170.dp), horizontalAlignment = Alignment.End) {
            Row(
                Modifier
                    .clickable(onClick = back)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixelText("<", 2.dp, MUTED)
                Spacer(Modifier.width(6.dp))
                PixelText("RELOGIO", 2.dp, MUTED)
            }
            Spacer(Modifier.height(12.dp))
            MiniMonth(today)
            Spacer(Modifier.height(12.dp))
            StickyNote(Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun DayCard(
    d: LocalDate, evs: List<Ev>, color: Color, done: Set<String>,
    modifier: Modifier, toggle: (String) -> Unit,
) {
    val header = remember(d) { d.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ES)).uppercase(ES) }
    val weekday = remember(d) { d.format(DateTimeFormatter.ofPattern("EEEE", ES)).uppercase(ES) }
    val tf = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val ctx = LocalContext.current
    Row(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxHeight()
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                .background(color, RoundedCornerShape(4.dp))
                .border(3.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(4.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PixelText(d.dayOfMonth.toString(), 4.dp, Color(0xFF111111))
            Spacer(Modifier.height(4.dp))
            Text(weekday, color = Color(0xFF111111), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 6.dp)
                .background(PANEL, RoundedCornerShape(4.dp))
                .border(2.dp, color, RoundedCornerShape(4.dp))
                .padding(horizontal = 12.dp, vertical = 3.dp)
        ) {
            Text(header, color = Color.White, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Condensed)
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (evs.isEmpty()) {
                    Text("Sem eventos", color = MUTED, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                }
                evs.forEach { e ->
                    val isDone = e.key in done
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { openEvent(ctx, e) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(34.dp, 20.dp)
                                .clickable { toggle(e.key) },
                            contentAlignment = Alignment.CenterStart
                        ) { CheckBox(isDone, color) }
                        Text(
                            if (e.allDay) "Dia" else java.time.Instant.ofEpochMilli(e.begin)
                                .atZone(java.time.ZoneId.systemDefault()).format(tf),
                            color = MUTED, fontSize = 13.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace,
                            modifier = Modifier.width(46.dp)
                        )
                        Text(
                            e.title.uppercase(ES),
                            color = if (isDone) MUTED else Color.White,
                            fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium,
                            textDecoration = if (isDone) TextDecoration.LineThrough else null,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (e.calendar.isNotBlank() && !e.calendar.contains("@")) {
                            Spacer(Modifier.width(8.dp))
                            Tag(e.calendar, Color(e.color or 0xFF000000.toInt()))
                        }
                    }
                }
            }
        }
    }
}

fun openEvent(ctx: Context, e: Ev) {
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(android.provider.CalendarContract.Events.CONTENT_URI, e.id))
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, e.end)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
fun CheckBox(checked: Boolean, color: Color) {
    Box(
        Modifier
            .size(13.dp)
            .border(2.dp, if (checked) Color(0xFF4ADE80) else color, RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Text("✓", color = Color(0xFF4ADE80), fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun Tag(text: String, color: Color) {
    Text(
        text.uppercase(ES),
        color = Color(0xFF111111),
        fontSize = 9.sp,
        lineHeight = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .background(color, RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

@Composable
fun MiniMonth(today: LocalDate) {
    val ym = YearMonth.from(today)
    val first = ym.atDay(1).dayOfWeek.value - 1 // lunes = 0
    val month = remember(ym) { ym.atDay(1).format(DateTimeFormatter.ofPattern("LLLL", ES)) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF1C2027), RoundedCornerShape(4.dp))
            .border(2.dp, Color(0xFF374151), RoundedCornerShape(4.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(month, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        val heads = listOf("S", "T", "Q", "Q", "S", "S", "D")
        Row { heads.forEach { CalCell(it, MUTED, false) } }
        val total = first + ym.lengthOfMonth()
        for (w in 0 until (total + 6) / 7) {
            Row {
                for (k in 0 until 7) {
                    val day = w * 7 + k - first + 1
                    if (day < 1 || day > ym.lengthOfMonth()) CalCell("", MUTED, false)
                    else CalCell(day.toString(), if (k >= 5) CYAN else Color(0xFFD1D5DB), day == today.dayOfMonth)
                }
            }
        }
    }
}

@Composable
fun CalCell(t: String, color: Color, today: Boolean) {
    Box(
        Modifier
            .size(21.dp, 17.dp)
            .background(if (today) PINK else Color.Transparent, RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(t, color = if (today) Color.White else color, fontSize = 10.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun StickyNote(modifier: Modifier) {
    val ctx = LocalContext.current
    var note by remember { mutableStateOf(ctx.prefs().getString("note", "") ?: "") }
    var edit by remember { mutableStateOf(false) }
    Column(
        modifier
            .heightIn(min = 90.dp)
            .background(
                Brush.linearGradient(listOf(Color(0xFFFFE58F), Color(0xFFFFD1E8), Color(0xFFC7F0FF))),
                RoundedCornerShape(3.dp)
            )
            .clickable { edit = true }
            .padding(10.dp)
    ) {
        Text("LEMBRETES:", color = Color(0xFF111111), fontSize = 12.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(3.dp))
        Text(note, color = Color(0xFF1F2937), fontSize = 14.sp, lineHeight = 17.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
    }
    if (edit) {
        var tmp by remember { mutableStateOf(note) }
        AlertDialog(
            onDismissRequest = { edit = false },
            containerColor = PANEL,
            text = {
                OutlinedTextField(tmp, { tmp = it }, minLines = 4, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton({
                    note = tmp
                    ctx.prefs().edit().putString("note", tmp).apply()
                    edit = false
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton({ edit = false }) { Text("Cancelar", color = MUTED) } }
        )
    }
}

