package com.mhb.noche

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.Normalizer

/** Fuente 5x7 propia. */
object PixelFont {
    private val g: Map<Char, List<String>> = mapOf(
        '0' to listOf(" ### ", "#   #", "#  ##", "# # #", "##  #", "#   #", " ### "),
        '1' to listOf("  #  ", " ##  ", "  #  ", "  #  ", "  #  ", "  #  ", " ### "),
        '2' to listOf(" ### ", "#   #", "    #", "   # ", "  #  ", " #   ", "#####"),
        '3' to listOf("#####", "   # ", "  #  ", "   # ", "    #", "#   #", " ### "),
        '4' to listOf("   # ", "  ## ", " # # ", "#  # ", "#####", "   # ", "   # "),
        '5' to listOf("#####", "#    ", "#### ", "    #", "    #", "#   #", " ### "),
        '6' to listOf("  ## ", " #   ", "#    ", "#### ", "#   #", "#   #", " ### "),
        '7' to listOf("#####", "    #", "   # ", "  #  ", " #   ", " #   ", " #   "),
        '8' to listOf(" ### ", "#   #", "#   #", " ### ", "#   #", "#   #", " ### "),
        '9' to listOf(" ### ", "#   #", "#   #", " ####", "    #", "   # ", " ##  "),
        'A' to listOf(" ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"),
        'B' to listOf("#### ", "#   #", "#   #", "#### ", "#   #", "#   #", "#### "),
        'C' to listOf(" ### ", "#   #", "#    ", "#    ", "#    ", "#   #", " ### "),
        'D' to listOf("#### ", "#   #", "#   #", "#   #", "#   #", "#   #", "#### "),
        'E' to listOf("#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#####"),
        'F' to listOf("#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#    "),
        'G' to listOf(" ### ", "#   #", "#    ", "# ###", "#   #", "#   #", " ####"),
        'H' to listOf("#   #", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"),
        'I' to listOf(" ### ", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", " ### "),
        'J' to listOf("  ###", "   # ", "   # ", "   # ", "   # ", "#  # ", " ##  "),
        'K' to listOf("#   #", "#  # ", "# #  ", "##   ", "# #  ", "#  # ", "#   #"),
        'L' to listOf("#    ", "#    ", "#    ", "#    ", "#    ", "#    ", "#####"),
        'M' to listOf("#   #", "## ##", "# # #", "# # #", "#   #", "#   #", "#   #"),
        'N' to listOf("#   #", "#   #", "##  #", "# # #", "#  ##", "#   #", "#   #"),
        'Ñ' to listOf(" ####", "     ", "#   #", "##  #", "# # #", "#  ##", "#   #"),
        'O' to listOf(" ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### "),
        'P' to listOf("#### ", "#   #", "#   #", "#### ", "#    ", "#    ", "#    "),
        'Q' to listOf(" ### ", "#   #", "#   #", "#   #", "# # #", "#  # ", " ## #"),
        'R' to listOf("#### ", "#   #", "#   #", "#### ", "# #  ", "#  # ", "#   #"),
        'S' to listOf(" ####", "#    ", "#    ", " ### ", "    #", "    #", "#### "),
        'T' to listOf("#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "  #  "),
        'U' to listOf("#   #", "#   #", "#   #", "#   #", "#   #", "#   #", " ### "),
        'V' to listOf("#   #", "#   #", "#   #", "#   #", "#   #", " # # ", "  #  "),
        'W' to listOf("#   #", "#   #", "#   #", "# # #", "# # #", "# # #", " # # "),
        'X' to listOf("#   #", "#   #", " # # ", "  #  ", " # # ", "#   #", "#   #"),
        'Y' to listOf("#   #", "#   #", " # # ", "  #  ", "  #  ", "  #  ", "  #  "),
        'Z' to listOf("#####", "    #", "   # ", "  #  ", " #   ", "#    ", "#####"),
        ' ' to listOf("   ", "   ", "   ", "   ", "   ", "   ", "   "),
        ':' to listOf(" ", "#", " ", " ", " ", "#", " "),
        '.' to listOf(" ", " ", " ", " ", " ", " ", "#"),
        '·' to listOf(" ", " ", " ", "#", " ", " ", " "),
        '-' to listOf("     ", "     ", "     ", "#####", "     ", "     ", "     "),
        '<' to listOf("     ", "  #  ", " #   ", "#####", " #   ", "  #  ", "     "),
        '°' to listOf("### ", "# # ", "### ", "    ", "    ", "    ", "    "),
    )

    fun normalize(s: String): String = s.uppercase().map { c ->
        if (c == 'Ñ') c else Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]
    }.joinToString("")

    fun glyph(c: Char): List<String> = g[c] ?: g[' ']!!

    /** Ancho total en celdas (con 1 celda de separación). */
    fun width(text: String): Int {
        val t = normalize(text)
        if (t.isEmpty()) return 0
        return t.sumOf { glyph(it)[0].length } + t.length - 1
    }
}

/** Texto pixelado de un color. */
@Composable
fun PixelText(
    text: String,
    cell: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val t = PixelFont.normalize(text)
    val w = PixelFont.width(t)
    Canvas(modifier.size(cell * w, cell * 7)) {
        val c = size.height / 7f
        var x = 0
        for (ch in t) {
            val gl = PixelFont.glyph(ch)
            for (r in 0 until 7) for (k in gl[r].indices) {
                if (gl[r][k] == '#') {
                    drawRect(color, Offset((x + k) * c, r * c), Size(c * 0.9f, c * 0.9f))
                }
            }
            x += gl[0].length + 1
        }
    }
}

private val clockStops = listOf(
    Color(0xFF2EF2D6), Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFFA855F7),
    Color(0xFFD946EF), Color(0xFFF472B6), Color(0xFFFB7185), Color(0xFFFDBA74),
)

private fun gradientAt(f: Float): Color {
    val p = f.coerceIn(0f, 1f) * (clockStops.size - 1)
    val i = p.toInt().coerceAtMost(clockStops.size - 2)
    return lerp(clockStops[i], clockStops[i + 1], p - i)
}

/** Reloj de celdas con brillo neón. text = "HH:MM". */
fun DrawScope.drawPixelClock(text: String, dim: Boolean) {
    // columnas: dígito(5) +1 +dígito(5) +1 + dos puntos(2) +1 + dígito(5) +1 + dígito(5) = 26
    val cols = 26
    val rows = 7
    val c = minOf(size.width / cols, size.height / rows)
    val ox = (size.width - c * cols) / 2f
    val oy = (size.height - c * rows) / 2f
    val cells = mutableListOf<Pair<Int, Int>>() // (col,row)
    var x = 0
    for (ch in text) {
        if (ch == ':') {
            for (r in listOf(1, 2, 4, 5)) for (k in 0..1) cells += (x + k) to r
            x += 3
        } else {
            val gl = PixelFont.glyph(ch)
            for (r in 0 until 7) for (k in 0 until 5) if (gl[r][k] == '#') cells += (x + k) to r
            x += 6
        }
    }
    val inset = c * 0.08f
    val s = c - inset * 2
    val radius = CornerRadius(c * 0.14f)
    val alpha = if (dim) 0.55f else 1f

    // brillo
    drawIntoCanvas { canvas ->
        val p = Paint()
        val fp = p.asFrameworkPaint()
        fp.isAntiAlias = true
        fp.maskFilter = BlurMaskFilter(c * 0.9f, BlurMaskFilter.Blur.NORMAL)
        for ((col, row) in cells) {
            val base = gradientAt((col + 0.5f) / cols)
            fp.color = base.copy(alpha = 0.55f * alpha).toArgb()
            canvas.drawRect(
                ox + col * c, oy + row * c, ox + col * c + c, oy + row * c + c, p
            )
        }
    }
    // celdas
    for ((col, row) in cells) {
        val base = gradientAt((col + 0.5f) / cols)
        val top = lerp(base, Color.White, 0.35f - row * 0.04f)
        val o = Offset(ox + col * c + inset, oy + row * c + inset)
        drawRoundRect(top.copy(alpha = alpha), o, Size(s, s), radius)
        drawRoundRect(
            Color.White.copy(alpha = 0.28f * alpha),
            Offset(o.x + s * 0.18f, o.y + s * 0.18f), Size(s * 0.64f, s * 0.64f), CornerRadius(c * 0.08f)
        )
    }
}

/** Iconos del tiempo en pixel art 10x10. */
object PixelWeather {
    // sol: disco redondo con rayos separados
    private val sun = listOf(
        "     Y     ",
        " Y       Y ",
        "    YYY    ",
        "   YLLYY   ",
        "  YLYYYYY  ",
        "Y YYYYYYY Y",
        "  YYYYYYY  ",
        "   YYYYY   ",
        "    YYY    ",
        " Y       Y ",
        "     Y     ",
    )
    private val partly = listOf(
        "       Y   ",
        "    Y     Y",
        "      YYY  ",
        "     YLYYY ",
        "   WWWYYYYY",
        "  WWWWWWYYY",
        " WWWWWWWWW ",
        "WWWWWWWWWWW",
        "WWWWWWWWWWW",
        " GGGGGGGGG ",
        "           ",
    )
    private val cloud = listOf(
        "          ", "    WWW   ", "   WWWWW  ", " WWWWWWWW ", "WWWWWWWWWW",
        "WWWWWWWWWW", "GGGGGGGGGG", "          ", "          ", "          "
    )
    private val rain = listOf(
        "    WWW   ", "   WWWWW  ", " WWWWWWWW ", "WWWWWWWWWW", "GGGGGGGGGG",
        "          ", " B  B  B  ", "B  B  B   ", "          ", " B  B  B  "
    )
    private val storm = listOf(
        "    GGG   ", "   GGGGG  ", " GGGGGGGG ", "GGGGGGGGGG", "     Y    ",
        "    Y     ", "   YYY    ", "    Y     ", "   Y      ", "          "
    )
    private val snow = listOf(
        "    WWW   ", "   WWWWW  ", " WWWWWWWW ", "WWWWWWWWWW", "GGGGGGGGGG",
        "          ", " W   W  W ", "   W   W  ", " W   W  W ", "          "
    )
    private val fog = listOf(
        "          ", " GGGGGGG  ", "          ", "  GGGGGGGG", "          ",
        "GGGGGGG   ", "          ", " GGGGGGGG ", "          ", "          "
    )
    private val moon = listOf(
        "   YYY    ", "  YYY     ", " YYY      ", " YYY      ", " YYY      ",
        " YYYY     ", "  YYYYY Y ", "   YYYY   ", "          ", "          "
    )

    fun forCode(code: Int, isDay: Boolean): List<String> = when (code) {
        0 -> if (isDay) sun else moon
        1, 2 -> if (isDay) partly else cloud
        3 -> cloud
        45, 48 -> fog
        in 51..67, in 80..82 -> rain
        in 71..77, 85, 86 -> snow
        in 95..99 -> storm
        else -> cloud
    }

    /** Progreso fijo para las capturas (null = animación normal). */
    var freeze: Float? = null

    fun DrawScope.drawIcon(map: List<String>, side: Float = size.minDimension, x0: Float = 0f, y0: Float = 0f, alpha: Float = 1f) {
        val c = side / maxOf(map.size, map.maxOf { it.length }).toFloat()
        for (r in map.indices) for (k in map[r].indices) {
            val col = when (map[r][k]) {
                'Y' -> Color(0xFFFCD34D)
                'L' -> Color(0xFFFEF3C7)
                'W' -> Color(0xFFE5E7EB)
                'G' -> Color(0xFF9CA3AF)
                'B' -> Color(0xFF60A5FA)
                else -> null
            } ?: continue
            drawRect(col, Offset(x0 + k * c, y0 + r * c), Size(c * 0.92f, c * 0.92f), alpha = alpha)
        }
    }
}

@Composable
fun cellPx(dp: Dp): Float = with(LocalDensity.current) { dp.toPx() }
