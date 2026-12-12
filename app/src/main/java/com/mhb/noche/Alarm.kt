package com.mhb.noche

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class AlarmCfg(
    val hour: Int = 7,
    val minute: Int = 30,
    val enabled: Boolean = false,
    /** bit0 = lunes ... bit6 = domingo; 0 = una sola vez */
    val days: Int = 0b0011111,
    /** mar, chuva, floresta, passaros o toque */
    val sound: String = "passaros",
    /** minutos de subida de volumen */
    val ramp: Int = 3,
) {
    fun next(now: Long): Long {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        for (i in 0..7) {
            val d = today.plusDays(i.toLong())
            val t = LocalDateTime.of(d, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
            if (t <= now) continue
            if (days == 0 || (days shr (d.dayOfWeek.value - 1)) and 1 == 1) return t
        }
        return now + 24 * 3600_000L
    }
}

object AlarmStore {
    fun load(ctx: Context): AlarmCfg {
        val p = ctx.prefs()
        return AlarmCfg(
            p.getInt("a_h", 7), p.getInt("a_m", 30), p.getBoolean("a_on", false), p.getInt("a_days", 0b0011111),
            p.getString("a_sound", "passaros") ?: "passaros", p.getInt("a_ramp", 3)
        )
    }

    fun save(ctx: Context, a: AlarmCfg) {
        ctx.prefs().edit().putInt("a_h", a.hour).putInt("a_m", a.minute)
            .putBoolean("a_on", a.enabled).putInt("a_days", a.days)
            .putString("a_sound", a.sound).putInt("a_ramp", a.ramp).apply()
    }
}

object AlarmScheduler {
    private fun firePi(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun showPi(ctx: Context) = PendingIntent.getActivity(
        ctx, 2, Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** true si se pudo programar */
    fun schedule(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(firePi(ctx))
        val a = AlarmStore.load(ctx)
        if (!a.enabled) return true
        return setAt(ctx, a.next(System.currentTimeMillis()))
    }

    fun setAt(ctx: Context, t: Long): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(t, showPi(ctx)), firePi(ctx))
            true
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, firePi(ctx))
            false
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        ContextCompat.startForegroundService(ctx, Intent(ctx, AlarmService::class.java))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        AlarmScheduler.schedule(ctx)
    }
}

class AlarmService : Service() {
    companion object {
        const val STOP = "com.mhb.noche.STOP"
        const val SNOOZE = "com.mhb.noche.SNOOZE"
        private const val CH = "alarma"
        @Volatile var ringing = false
    }

    private var player: MediaPlayer? = null
    private var synth: NatureSynth? = null
    private var rampSec = 180
    private val h = Handler(Looper.getMainLooper())
    private var vol = 0.05f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            STOP -> {
                val a = AlarmStore.load(this)
                if (a.days == 0) AlarmStore.save(this, a.copy(enabled = false))
                AlarmScheduler.schedule(this)
                finishRinging()
            }
            SNOOZE -> {
                AlarmScheduler.setAt(this, System.currentTimeMillis() + 9 * 60_000L)
                finishRinging()
            }
            else -> if (!ringing) startRinging()
        }
        return START_NOT_STICKY
    }

    private fun startRinging() {
        ringing = true
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CH, "Alarme", NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(null, null)
            nm.createNotificationChannel(ch)
        }
        val full = PendingIntent.getActivity(
            this, 3, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        fun action(act: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, AlarmService::class.java).setAction(act),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val a = AlarmStore.load(this)
        val n = Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Alarme %02d:%02d".format(a.hour, a.minute))
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(Notification.Action.Builder(null, "Adiar 9 min", action(SNOOZE, 4)).build())
            .addAction(Notification.Action.Builder(null, "Parar", action(STOP, 5)).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(7, n)
        }
        runCatching { startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        // corta la radio o el sonido para dormir
        runCatching { stopService(Intent(this, PlayerService::class.java)) }
        rampSec = a.ramp.coerceIn(1, 10) * 60
        if (a.sound != "toque") {
            synth = runCatching { NatureSynth(a.sound, alarm = true).also { it.start(vol) } }.getOrNull()
        }
        if (synth == null) play() else startRamp()
        vibrate()
        h.postDelayed({ finishRinging() }, 15 * 60_000L)
    }

    private fun play() {
        val uris = listOfNotNull(
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (u in uris) {
            val ok = runCatching {
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    )
                    setDataSource(this@AlarmService, u)
                    isLooping = true
                    prepare()
                    setVolume(vol, vol)
                    start()
                }
            }.isSuccess
            if (ok) break
        }
        startRamp()
    }

    /** Suavizado: sube el volumen durante rampSec segundos. */
    private fun startRamp() {
        val ramp = object : Runnable {
            override fun run() {
                vol = (vol + 0.95f / rampSec).coerceAtMost(1f)
                runCatching { player?.setVolume(vol, vol) }
                synth?.setVolume(vol)
                if (vol < 1f && ringing) h.postDelayed(this, 1000)
            }
        }
        h.postDelayed(ramp, 1000)
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val v = getSystemService(Vibrator::class.java) ?: return
        runCatching { v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 900), 0)) }
    }

    @Suppress("DEPRECATION")
    private fun finishRinging() {
        ringing = false
        h.removeCallbacksAndMessages(null)
        runCatching { player?.stop(); player?.release() }
        player = null
        synth?.stop()
        synth = null
        runCatching { getSystemService(Vibrator::class.java)?.cancel() }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        if (ringing) finishRinging()
        super.onDestroy()
    }
}
