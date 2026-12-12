package com.mhb.noche

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.coroutines.resume

fun Context.prefs() = getSharedPreferences("noche", Context.MODE_PRIVATE)

fun Context.has(perm: String) =
    ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED

// ---------- Tiempo ----------

data class Weather(
    val temp: Int,
    val code: Int,
    val isDay: Boolean,
    val max: Int,
    val min: Int,
    val humidity: Int,
    val rain: Int,
    /** mañana a las 8:00 */
    val tTemp: Int = temp,
    val tCode: Int = code,
    val tRain: Int = rain,
    val tMax: Int = max,
    val tMin: Int = min,
)

fun weatherText(code: Int): String = when (code) {
    0 -> "Céu limpo"
    1 -> "Poucas nuvens"
    2 -> "Parcialmente nublado"
    3 -> "Nublado"
    45, 48 -> "Neblina"
    51, 53, 55, 56, 57 -> "Garoa"
    61, 63, 65, 66, 67 -> "Chuva"
    71, 73, 75, 77 -> "Neve"
    80, 81, 82 -> "Pancadas de chuva"
    85, 86 -> "Pancadas de neve"
    95, 96, 99 -> "Tempestade"
    else -> "—"
}

object WeatherRepo {
    private const val BCN_LAT = 41.3874
    private const val BCN_LON = 2.1686

    suspend fun load(ctx: Context): Weather? = withContext(Dispatchers.IO) {
        val (lat, lon) = location(ctx)
        runCatching {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code,is_day" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&hourly=temperature_2m,weather_code,precipitation_probability" +
                    "&timezone=auto&forecast_days=2"
            )
            val con = url.openConnection() as HttpURLConnection
            con.connectTimeout = 10000
            con.readTimeout = 10000
            val body = con.inputStream.bufferedReader().use { it.readText() }
            con.disconnect()
            val j = JSONObject(body)
            val cur = j.getJSONObject("current")
            val d = j.getJSONObject("daily")
            Weather(
                temp = Math.round(cur.getDouble("temperature_2m")).toInt(),
                code = cur.getInt("weather_code"),
                isDay = cur.optInt("is_day", 1) == 1,
                max = Math.round(d.getJSONArray("temperature_2m_max").getDouble(0)).toInt(),
                min = Math.round(d.getJSONArray("temperature_2m_min").getDouble(0)).toInt(),
                humidity = cur.optInt("relative_humidity_2m", 0),
                rain = d.getJSONArray("precipitation_probability_max").optInt(0, 0),
                tTemp = Math.round(j.getJSONObject("hourly").getJSONArray("temperature_2m").getDouble(32)).toInt(),
                tCode = j.getJSONObject("hourly").getJSONArray("weather_code").getInt(32),
                tRain = j.getJSONObject("hourly").getJSONArray("precipitation_probability").optInt(32, 0),
                tMax = Math.round(d.getJSONArray("temperature_2m_max").getDouble(1)).toInt(),
                tMin = Math.round(d.getJSONArray("temperature_2m_min").getDouble(1)).toInt(),
            )
        }.getOrNull()
    }

    private suspend fun location(ctx: Context): Pair<Double, Double> {
        val p = ctx.prefs()
        val fresh = currentLocation(ctx)
        if (fresh != null) {
            p.edit().putFloat("lat", fresh.latitude.toFloat()).putFloat("lon", fresh.longitude.toFloat()).apply()
            return fresh.latitude to fresh.longitude
        }
        if (p.contains("lat")) return p.getFloat("lat", 0f).toDouble() to p.getFloat("lon", 0f).toDouble()
        return BCN_LAT to BCN_LON
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(ctx: Context): Location? {
        if (!ctx.has(Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val last = runCatching {
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull()
        if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) return last
        if (Build.VERSION.SDK_INT >= 30 && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            val cur = withTimeoutOrNull(10000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    runCatching {
                        lm.getCurrentLocation(
                            LocationManager.NETWORK_PROVIDER, null, ContextCompat.getMainExecutor(ctx)
                        ) { loc -> if (cont.isActive) cont.resume(loc) }
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            }
            if (cur != null) return cur
        }
        return last
    }
}

// ---------- Agenda ----------

data class Ev(
    val id: Long,
    val begin: Long,
    val end: Long,
    val title: String,
    val allDay: Boolean,
    val calendar: String,
    val color: Int,
    val from: LocalDate,
    val to: LocalDate,
) {
    val key get() = "$id-$begin"
}

object CalendarRepo {
    fun load(ctx: Context, today: LocalDate, days: Int): List<Ev> {
        if (!ctx.has(Manifest.permission.READ_CALENDAR)) return emptyList()
        val zone = ZoneId.systemDefault()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, start - 24 * 3600_000L)
            ContentUris.appendId(it, end + 24 * 3600_000L)
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.DISPLAY_COLOR,
        )
        val out = mutableListOf<Ev>()
        runCatching {
            ctx.contentResolver.query(
                uri, proj, "${CalendarContract.Instances.VISIBLE}=1", null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val b = c.getLong(1)
                    val e = c.getLong(2)
                    val allDay = c.getInt(4) == 1
                    val z: ZoneId = if (allDay) ZoneOffset.UTC else zone
                    val from = Instant.ofEpochMilli(b).atZone(z).toLocalDate()
                    val to = Instant.ofEpochMilli(maxOf(b, e - 1)).atZone(z).toLocalDate()
                    if (to < today || from >= today.plusDays(days.toLong())) continue
                    out += Ev(
                        id = c.getLong(0), begin = b, end = e,
                        title = c.getString(3)?.takeIf { it.isNotBlank() } ?: "(Sem título)",
                        allDay = allDay,
                        calendar = c.getString(5) ?: "",
                        color = c.getInt(6),
                        from = from, to = to,
                    )
                }
            }
        }
        return out.sortedWith(compareBy<Ev>({ !it.allDay }, { it.begin }))
    }
}

object Done {
    fun get(ctx: Context): Set<String> = ctx.prefs().getStringSet("done", emptySet())!!.toSet()
    fun toggle(ctx: Context, key: String): Set<String> {
        val s = get(ctx).toMutableSet()
        if (!s.remove(key)) s.add(key)
        // limpia claves antiguas (más de 30 días)
        val limit = System.currentTimeMillis() - 30L * 24 * 3600_000L
        s.removeAll { it.substringAfterLast('-').toLongOrNull()?.let { t -> t < limit } ?: false }
        ctx.prefs().edit().putStringSet("done", s).apply()
        return s
    }
}
