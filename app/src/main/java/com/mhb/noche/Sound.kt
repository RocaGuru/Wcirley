package com.mhb.noche

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Sonidos de naturaleza generados en el móvil (sin internet). */
object Nature {
    val ids = listOf("mar", "chuva", "floresta", "passaros")
    fun label(id: String) = when (id) {
        "mar" -> "Mar"
        "chuva" -> "Chuva"
        "floresta" -> "Floresta"
        "passaros" -> "Pássaros"
        "toque" -> "Toque"
        else -> id
    }
}

class NatureSynth(private val type: String, private val alarm: Boolean) {
    @Volatile private var running = false
    @Volatile private var volume = 1f
    private var thread: Thread? = null
    private var track: AudioTrack? = null

    fun start(initialVolume: Float = 1f) {
        volume = initialVolume
        val sr = 22050
        val min = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setBufferSizeInBytes(maxOf(min, 16384))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        running = true
        t.setVolume(volume)
        t.play()
        thread = Thread { runCatching { loop(t, sr) } }.apply { priority = Thread.MAX_PRIORITY; start() }
    }

    fun setVolume(v: Float) {
        volume = v
        runCatching { track?.setVolume(v) }
    }

    fun stop() {
        running = false
        runCatching { thread?.join(300) }
        runCatching { track?.pause(); track?.flush(); track?.stop(); track?.release() }
        track = null
    }

    private fun loop(t: AudioTrack, sr: Int) {
        val buf = FloatArray(1024)
        val rnd = java.util.Random()
        var lp = 0f
        var lp2 = 0f
        var brown = 0f
        var b0 = 0f
        var b1 = 0f
        var b2 = 0f
        var n = 0L
        val birds = type == "floresta" || type == "passaros"
        // pájaros
        var nextChirp = sr * 2
        var chirpLeft = 0
        var chirpLen = 1
        var notes = 0
        var gap = 0
        var ph = 0.0
        var f0 = 0.0
        var f1 = 0.0
        var base = 3000.0
        fun startNote() {
            chirpLen = (sr * (0.05 + rnd.nextDouble() * 0.08)).toInt()
            chirpLeft = chirpLen
            f0 = base * (0.9 + rnd.nextDouble() * 0.2)
            f1 = f0 * (if (rnd.nextBoolean()) 1.1 + rnd.nextDouble() * 0.4 else 0.75 + rnd.nextDouble() * 0.15)
            ph = 0.0
        }
        while (running) {
            for (i in buf.indices) {
                val w = rnd.nextFloat() * 2f - 1f
                val ts = n.toDouble() / sr
                var s: Float
                when (type) {
                    "chuva" -> {
                        lp += 0.45f * (w - lp)
                        lp2 += 0.06f * (w - lp2)
                        val swell = (0.85 + 0.15 * sin(2 * PI * ts / 17.0)).toFloat()
                        s = ((lp - lp2) * 0.8f + lp2 * 0.6f) * swell
                    }
                    "mar" -> {
                        brown = (brown + 0.02f * w) * 0.998f
                        lp += 0.08f * (w - lp)
                        val wave = (0.5 - 0.5 * cos(2 * PI * ts / 8.5)).pow(2.0).toFloat()
                        val wave2 = (0.5 - 0.5 * cos(2 * PI * ts / 13.0 + 1.3)).toFloat()
                        s = brown * 1.5f * (0.3f + 0.7f * wave) + lp * 0.45f * wave * (0.6f + 0.4f * wave2)
                    }
                    else -> {
                        b0 = 0.99765f * b0 + w * 0.0990460f
                        b1 = 0.96300f * b1 + w * 0.2965164f
                        b2 = 0.57000f * b2 + w * 1.0526913f
                        val pink = (b0 + b1 + b2 + w * 0.1848f) * 0.07f
                        val gust = (0.55 + 0.45 * sin(2 * PI * ts / 11.0)).toFloat()
                        s = pink * gust * (if (type == "passaros") 0.45f else 1f)
                    }
                }
                if (birds) {
                    if (chirpLeft > 0) {
                        val p = 1.0 - chirpLeft.toDouble() / chirpLen
                        ph += 2 * PI * (f0 + (f1 - f0) * p) / sr
                        s += (sin(ph) * sin(PI * p)).toFloat() * (if (type == "passaros") 0.22f else 0.13f)
                        chirpLeft--
                        if (chirpLeft == 0) {
                            notes--
                            if (notes > 0) gap = (sr * (0.03 + rnd.nextDouble() * 0.07)).toInt()
                            else nextChirp = (sr * ((if (type == "passaros") 0.6 else 2.5) + rnd.nextDouble() * 3.0)).toInt()
                        }
                    } else if (gap > 0) {
                        gap--
                        if (gap == 0) startNote()
                    } else {
                        nextChirp--
                        if (nextChirp <= 0) {
                            notes = 2 + rnd.nextInt(5)
                            base = 2200.0 + rnd.nextInt(2400)
                            startNote()
                        }
                    }
                }
                buf[i] = s.coerceIn(-1f, 1f)
                n++
            }
            t.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
        }
    }
}

/** Emisoras brasileñas: el stream se busca en radio-browser.info y se guarda. */
object Radios {
    data class Station(val label: String, val search: String)

    val list = listOf(
        Station("Jovem Pan", "Jovem Pan News"),
        Station("CBN", "CBN São Paulo"),
        Station("Antena 1", "Antena 1"),
        Station("Mix FM", "Mix FM"),
    )

    private val servers = listOf(
        "https://de1.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )

    suspend fun url(ctx: Context, i: Int, fresh: Boolean = false): String? = withContext(Dispatchers.IO) {
        val p = ctx.prefs()
        if (!fresh) p.getString("radio_$i", null)?.let { return@withContext it }
        val q = URLEncoder.encode(list[i].search, "UTF-8")
        for (s in servers) {
            val u = runCatching {
                val con = URL("$s/json/stations/search?name=$q&countrycode=BR&hidebroken=true&order=votes&reverse=true&limit=5")
                    .openConnection() as HttpURLConnection
                con.connectTimeout = 8000
                con.readTimeout = 8000
                con.setRequestProperty("User-Agent", "Wcirley/1.0")
                val arr = JSONArray(con.inputStream.bufferedReader().use { it.readText() })
                (0 until arr.length()).map { arr.getJSONObject(it).optString("url_resolved") }
                    .firstOrNull { it.isNotBlank() }
            }.getOrNull()
            if (u != null) {
                p.edit().putString("radio_$i", u).apply()
                return@withContext u
            }
        }
        null
    }
}
