package com.mhb.noche

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w868dp-h411dp-land-xhdpi")
class Capturas {
    private val day = LocalDate.of(2026, 12, 11)

    @Before
    fun setup() {
        PixelWeather.freeze = 0.5f
        val ctx = RuntimeEnvironment.getApplication()
        AlarmStore.save(ctx, AlarmCfg(7, 0, true, 0b0011111, "passaros", 3))
        ctx.prefs().edit()
            .putString("note", "Comprar pilhas\nRegar as plantas")
            .putStringSet("done", setOf("1-${t(0, 9, 0)}", "2-${t(0, 12, 30)}"))
            .apply()
    }

    private fun t(d: Long, h: Int, m: Int) =
        day.plusDays(d).atTime(h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun ev(id: Long, d: Long, h: Int, m: Int, title: String, cal: String = "wcirley@gmail.com", color: Int = 0xFF22D3EE.toInt()) =
        Ev(id, t(d, h, m), t(d, h, m) + 3600_000L, title, false, cal, color, day.plusDays(d), day.plusDays(d))

    @Composable
    private fun Screen(night: Boolean = false, content: @Composable () -> Unit) {
        MaterialTheme(colorScheme = darkColorScheme(primary = CYAN, surface = PANEL, background = BG)) {
            Box(Modifier.fillMaxSize().background(BG).nightFilter(night)) { content() }
        }
    }

    @Test
    fun relogio() {
        PlayerState.what = null
        PlayerState.sleepEnd = 0L
        captureRoboImage("capturas/1-relogio.png") {
            Screen {
                ClockPage(
                    LocalDateTime.of(2026, 12, 11, 14, 35), Weather(22, 0, true, 25, 16, 64, 15), false,
                    AlarmStore.load(RuntimeEnvironment.getApplication()), {}, {}, {}
                )
            }
        }
    }

    @Test
    fun relogioNoite() {
        PlayerState.what = "chuva"
        PlayerState.sleepEnd = LocalDateTime.of(2026, 12, 11, 23, 48).atZone(ZoneId.systemDefault())
            .toInstant().toEpochMilli() + 27 * 60_000L
        captureRoboImage("capturas/3-relogio-noite.png") {
            Screen(night = true) {
                ClockPage(
                    LocalDateTime.of(2026, 12, 11, 23, 48), Weather(14, 0, false, 25, 16, 80, 5, 11, 61, 70, 19, 10), true,
                    AlarmStore.load(RuntimeEnvironment.getApplication()), {}, {}, {}
                )
            }
        }
    }

    @Test
    fun agenda() {
        val evs = listOf(
            ev(1, 0, 9, 0, "Reunião de equipe"),
            ev(2, 0, 12, 30, "Almoço com Carlos"),
            ev(3, 0, 15, 0, "Enviar relatório", "Urgente", 0xFFFBBF24.toInt()),
            ev(4, 0, 18, 30, "Academia"),
            ev(5, 1, 10, 0, "Supermercado e compras"),
            ev(6, 1, 14, 0, "Limpar e organizar a casa"),
            ev(7, 1, 19, 30, "Jantar em família", "Pessoal", 0xFFFB923C.toInt()),
            ev(8, 2, 9, 30, "Correr no parque"),
            ev(9, 2, 15, 0, "Ver o jogo"),
            ev(10, 2, 20, 0, "Planejar a semana", "Estudos", 0xFF4ADE80.toInt()),
        )
        captureRoboImage("capturas/2-agenda.png") {
            Screen { AgendaPage(day, evs) {} }
        }
    }

    @Test
    fun alarme() {
        captureRoboImage("capturas/4-alarme.png") {
            Screen { AlarmPanel(AlarmCfg(7, 0, true, 0b0011111, "passaros", 3), {}, {}) }
        }
    }

    @Test
    fun dormir() {
        PlayerState.what = null
        PlayerState.sleepEnd = 0L
        RuntimeEnvironment.getApplication().prefs().edit().putString("sleep_what", "radio:0").putInt("sleep_min", 30).apply()
        captureRoboImage("capturas/5-dormir.png") {
            Screen { SleepPanel({}, { _, _ -> }, {}) }
        }
    }
}
