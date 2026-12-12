package com.mhb.noche

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val ORANGE = Color(0xFFFDBA74)
val GREY = Color(0xFF4B5563)

// ---------- iconos pixel ----------
object Icons {
    val prev = listOf("   # ", "  ## ", " ### ", "#### ", " ### ", "  ## ", "   # ")
    val next = listOf(" #   ", " ##  ", " ### ", " ####", " ### ", " ##  ", " #   ")
    val play = listOf("#    ", "##   ", "###  ", "#### ", "###  ", "##   ", "#    ")
    val stop = listOf("     ", "#####", "#####", "#####", "#####", "#####", "     ")
    val moon = listOf("  ## ", " ##  ", "##   ", "##   ", "##   ", " ##  ", "  ###")
    val up = listOf("  #  ", " ### ", "#####")
    val down = listOf("#####", " ### ", "  #  ")
    val bell = listOf("  #  ", " ### ", " ### ", " ### ", "#####", "     ", "  #  ")
    val note = listOf("  ###", "  # #", "  #  ", "  #  ", "###  ", "###  ", "     ")
    val video = listOf("     ", "#### ", "#####", "#### ", "#####", "#### ", "     ")
}

@Composable
fun PixelIcon(map: List<String>, color: Color, height: Dp) {
    val w = map[0].length
    val rows = map.size
    Canvas(Modifier.size(height * w / rows.toFloat(), height)) {
        val c = size.height / rows
        for (r in map.indices) for (k in map[r].indices) if (map[r][k] == '#')
            drawRect(color, Offset(k * c, r * c), Size(c * 0.9f, c * 0.9f))
    }
}

@Composable
fun IconBtn(map: List<String>, color: Color, size: Dp = 34.dp, icon: Dp = 14.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        PixelIcon(map, color, icon)
    }
}

/** Botón que repite mientras se mantiene pulsado. */
@Composable
fun RepeatBtn(map: List<String>, color: Color, onStep: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    Box(
        Modifier
            .size(96.dp, 52.dp)
            .background(Color(0xFF141922), RoundedCornerShape(6.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    step()
                    var wait = 450L
                    while (true) {
                        val up = withTimeoutOrNull(wait) { waitForUpOrCancellation() }
                        if (up != null) break
                        step()
                        wait = 70L
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) { PixelIcon(map, color, 16.dp) }
}

@Composable
fun PxButton(text: String, color: Color, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .height(42.dp)
            .background(if (filled) color else Color.Transparent, RoundedCornerShape(5.dp))
            .border(2.dp, color, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { PixelText(text, 2.6.dp, if (filled) Color(0xFF0B0B0B) else color) }
}

@Composable
fun Chip(text: String, selected: Boolean, color: Color = CYAN, onClick: () -> Unit) {
    Box(
        Modifier
            .height(32.dp)
            .background(if (selected) color else Color(0xFF1A1F27), RoundedCornerShape(4.dp))
            .border(1.dp, if (selected) color else Color(0xFF2D3541), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (selected) Color(0xFF0B0B0B) else Color(0xFFD1D5DB),
            fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1
        )
    }
}

@Composable
fun Label(text: String) {
    Text(text.uppercase(ES), color = MUTED, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

@Composable
fun PanelFrame(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(BG)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(horizontal = 32.dp, vertical = 16.dp),
        content = content
    )
}

/** Vista previa corta de un sonido. */
@Composable
fun rememberPreview(): (String) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cur = remember { mutableStateOf<NatureSynth?>(null) }
    val ring = remember { mutableStateOf<android.media.Ringtone?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            cur.value?.stop()
            runCatching { ring.value?.stop() }
        }
    }
    return { id ->
        cur.value?.stop(); cur.value = null
        runCatching { ring.value?.stop() }; ring.value = null
        if (id == "toque") {
            runCatching {
                val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ring.value = RingtoneManager.getRingtone(ctx, uri)?.also { it.play() }
            }
        } else {
            cur.value = runCatching { NatureSynth(id, alarm = false).also { it.start(0.8f) } }.getOrNull()
        }
        val mine = cur.value
        val myRing = ring.value
        scope.launch {
            delay(4000)
            if (cur.value === mine) { mine?.stop(); cur.value = null }
            if (ring.value === myRing) { runCatching { myRing?.stop() }; ring.value = null }
        }
    }
}

// ---------- panel de alarma ----------
@Composable
fun AlarmPanel(initial: AlarmCfg, onCancel: () -> Unit, onSave: (AlarmCfg) -> Unit) {
    var h by remember { mutableIntStateOf(initial.hour) }
    var m by remember { mutableIntStateOf(initial.minute) }
    var on by remember { mutableStateOf(true) }
    var days by remember { mutableIntStateOf(initial.days) }
    var sound by remember { mutableStateOf(initial.sound) }
    var ramp by remember { mutableIntStateOf(initial.ramp) }
    val preview = rememberPreview()
    val dayLabels = listOf("S", "T", "Q", "Q", "S", "S", "D")
    PanelFrame {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(Icons.bell, ORANGE, 20.dp)
            Spacer(Modifier.width(10.dp))
            PixelText("ALARME", 3.dp, Color.White)
            Spacer(Modifier.weight(1f))
            PxButton(if (on) "LIGADO" else "DESLIGADO", if (on) ORANGE else GREY, filled = on) { on = !on }
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tc = if (on) ORANGE else GREY
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RepeatBtn(Icons.up, tc) { h = (h + 1) % 24 }
                Spacer(Modifier.height(10.dp))
                PixelText("%02d".format(h), 10.dp, tc)
                Spacer(Modifier.height(10.dp))
                RepeatBtn(Icons.down, tc) { h = (h + 23) % 24 }
            }
            Spacer(Modifier.width(6.dp))
            PixelText(":", 10.dp, tc)
            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RepeatBtn(Icons.up, tc) { m = (m + 1) % 60 }
                Spacer(Modifier.height(10.dp))
                PixelText("%02d".format(m), 10.dp, tc)
                Spacer(Modifier.height(10.dp))
                RepeatBtn(Icons.down, tc) { m = (m + 59) % 60 }
            }
            Spacer(Modifier.width(40.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Dias")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayLabels.forEachIndexed { i, l ->
                        val sel = (days shr i) and 1 == 1
                        Box(
                            Modifier
                                .size(34.dp, 32.dp)
                                .background(if (sel) CYAN else Color(0xFF1A1F27), RoundedCornerShape(4.dp))
                                .clickable { days = days xor (1 shl i) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(l, color = if (sel) Color.Black else Color(0xFFD1D5DB), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Label("Som")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (Nature.ids + "toque").forEach { id ->
                        Chip(Nature.label(id), sound == id, PINK) { sound = id; preview(id) }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Label("Suavizado")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 3, 5, 10).forEach { r ->
                        Chip("$r min", ramp == r, YELLOW) { ramp = r }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxButton("CANCELAR", MUTED, onClick = onCancel)
            Spacer(Modifier.width(12.dp))
            PxButton("SALVAR", CYAN, filled = true) { onSave(AlarmCfg(h, m, on, days, sound, ramp)) }
        }
    }
}

// ---------- panel para dormir ----------
@Composable
fun SleepPanel(onCancel: () -> Unit, onStart: (String, Int) -> Unit, onStop: () -> Unit) {
    val ctx = LocalContext.current
    var what by remember { mutableStateOf(PlayerState.what ?: ctx.prefs().getString("sleep_what", "chuva") ?: "chuva") }
    var min by remember { mutableIntStateOf(ctx.prefs().getInt("sleep_min", 30)) }
    PanelFrame {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIcon(Icons.moon, Color(0xFFA78BFA), 20.dp)
            Spacer(Modifier.width(10.dp))
            PixelText("DORMIR", 3.dp, Color.White)
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            Label("Rádio")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Radios.list.forEachIndexed { i, s ->
                    Chip(s.label, what == "radio:$i", CYAN) { what = "radio:$i" }
                }
            }
            Spacer(Modifier.height(4.dp))
            Label("Natureza")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Nature.ids.forEach { id -> Chip(Nature.label(id), what == id, PINK) { what = id } }
            }
            Spacer(Modifier.height(4.dp))
            Label("Desligar em")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 45, 60, 90).forEach { v -> Chip("$v min", min == v, YELLOW) { min = v } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (PlayerState.what != null) {
                PxButton("PARAR", PINK, onClick = onStop)
                Spacer(Modifier.width(12.dp))
            }
            PxButton("CANCELAR", MUTED, onClick = onCancel)
            Spacer(Modifier.width(12.dp))
            PxButton("INICIAR", Color(0xFFA78BFA), filled = true) {
                ctx.prefs().edit().putString("sleep_what", what).putInt("sleep_min", min).apply()
                onStart(what, min)
            }
        }
    }
}

// ---------- zona de radio de la pantalla principal ----------
/** Botones grandes: cómodos de tocar con el brazo estirado desde la cama. */
@Composable
fun RadioCard(nowMs: Long, openSleep: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { PlayerState.station = ctx.prefs().getInt("station", 0) }
    val playing = PlayerState.what
    val st = PlayerState.station
    val color = if (playing != null) CYAN else Color(0xFF9CA3AF)
    fun select(i: Int) {
        val n = (i + Radios.list.size) % Radios.list.size
        PlayerState.station = n
        ctx.prefs().edit().putInt("station", n).apply()
        if (playing != null && playing.startsWith("radio:")) PlayerState.play(ctx, "radio:$n")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .height(60.dp)
                .border(2.dp, color.copy(alpha = if (playing != null) 1f else 0.5f), RoundedCornerShape(8.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(Icons.prev, color, size = 56.dp, icon = 18.dp) { select(st - 1) }
            Box(Modifier.width(118.dp), contentAlignment = Alignment.Center) {
                val name = if (playing != null && !playing.startsWith("radio:")) PlayerState.label(playing)
                else Radios.list[st].label
                PixelText(if (PlayerState.loading) "..." else name, 2.3.dp, color)
            }
            IconBtn(Icons.next, color, size = 56.dp, icon = 18.dp) { select(st + 1) }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(60.dp)
                .background(if (playing != null) CYAN.copy(alpha = 0.15f) else Color.Transparent, RoundedCornerShape(8.dp))
                .border(2.dp, color.copy(alpha = if (playing != null) 1f else 0.5f), RoundedCornerShape(8.dp))
                .clickable { if (playing != null) PlayerState.stop(ctx) else PlayerState.play(ctx, "radio:$st") },
            contentAlignment = Alignment.Center
        ) { PixelIcon(if (playing != null) Icons.stop else Icons.play, color, 22.dp) }
        Spacer(Modifier.width(10.dp))
        val sleeping = PlayerState.sleepEnd > 0
        val mc = if (sleeping) Color(0xFFA78BFA) else Color(0xFF9CA3AF)
        Row(
            Modifier
                .height(60.dp)
                .widthIn(min = 60.dp)
                .border(2.dp, mc.copy(alpha = if (sleeping) 1f else 0.5f), RoundedCornerShape(8.dp))
                .clickable(onClick = openSleep)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            PixelIcon(Icons.moon, mc, 22.dp)
            if (sleeping) {
                Spacer(Modifier.width(8.dp))
                val left = ((PlayerState.sleepEnd - nowMs) / 60_000L + 1).coerceAtLeast(0)
                PixelText(left.toString(), 2.6.dp, mc)
            }
        }
    }
}

// ---------- accesos directos ----------
@Composable
fun Shortcuts() {
    val ctx = LocalContext.current
    val apps = listOf(
        Triple("com.spotify.music", Icons.note, Color(0xFF1ED760)),
        Triple("com.google.android.youtube", Icons.play, Color(0xFFFF4D4D)),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        apps.forEach { (pkg, map, col) ->
            val icon = remember(pkg) {
                runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(144, 144).asImageBitmap() }.getOrNull()
            }
            val open = {
                val launch = ctx.packageManager.getLaunchIntentForPackage(pkg)
                val i = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
                runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
                    runCatching {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                Unit
            }
            if (icon != null) {
                Image(icon, null, Modifier.size(56.dp).clickable { open() })
            } else {
                Box(
                    Modifier
                        .size(56.dp)
                        .background(Color(0xFF161B22), RoundedCornerShape(10.dp))
                        .border(2.dp, col, RoundedCornerShape(10.dp))
                        .clickable { open() },
                    contentAlignment = Alignment.Center
                ) { PixelIcon(map, col, 24.dp) }
            }
        }
    }
}
