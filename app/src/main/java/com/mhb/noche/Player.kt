package com.mhb.noche

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Estado compartido con la interfaz. what = "radio:N" o id de naturaleza. */
object PlayerState {
    var what by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var sleepEnd by mutableLongStateOf(0L)
    var station by mutableIntStateOf(0)

    fun label(what: String?): String = when {
        what == null -> ""
        what.startsWith("radio:") -> Radios.list[what.removePrefix("radio:").toInt()].label
        else -> Nature.label(what)
    }

    fun play(ctx: Context, what: String, minutes: Int = 0) {
        ContextCompat.startForegroundService(
            ctx, Intent(ctx, PlayerService::class.java)
                .setAction(PlayerService.PLAY).putExtra("what", what).putExtra("min", minutes)
        )
    }

    fun stop(ctx: Context) {
        if (what == null) return
        ctx.startService(Intent(ctx, PlayerService::class.java).setAction(PlayerService.STOP))
    }
}

class PlayerService : Service() {
    companion object {
        const val PLAY = "com.mhb.noche.PLAY"
        const val STOP = "com.mhb.noche.PSTOP"
        private const val CH = "radio"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val h = Handler(Looper.getMainLooper())
    private var exo: ExoPlayer? = null
    private var synth: NatureSynth? = null
    private var vol = 1f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PLAY -> {
                val what = intent.getStringExtra("what") ?: return START_NOT_STICKY
                val min = intent.getIntExtra("min", 0)
                foreground(PlayerState.label(what))
                start(what, min)
            }
            else -> shutdown()
        }
        return START_NOT_STICKY
    }

    private fun foreground(title: String) {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CH, "Rádio", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            this, 10, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 11, Intent(this, PlayerService::class.java).setAction(STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Parar", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(8, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(8, n)
    }

    private fun releaseSources() {
        runCatching { exo?.release() }
        exo = null
        synth?.stop()
        synth = null
    }

    private fun start(what: String, min: Int) {
        releaseSources()
        h.removeCallbacksAndMessages(null)
        vol = 1f
        PlayerState.what = what
        PlayerState.sleepEnd = if (min > 0) System.currentTimeMillis() + min * 60_000L else 0L
        if (what.startsWith("radio:")) {
            val i = what.removePrefix("radio:").toInt()
            PlayerState.loading = true
            scope.launch { playRadio(i, retry = true) }
        } else {
            synth = NatureSynth(what, alarm = false).also { it.start(1f) }
        }
        h.post(tick)
    }

    private suspend fun playRadio(i: Int, retry: Boolean) {
        val url = Radios.url(this, i, fresh = !retry)
        if (url == null) {
            PlayerState.loading = false
            shutdown()
            return
        }
        val p = ExoPlayer.Builder(this).build()
        exo = p
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) PlayerState.loading = false
            }

            override fun onPlayerError(error: PlaybackException) {
                runCatching { p.release() }
                if (exo === p) exo = null
                // el stream guardado puede haber cambiado: se busca de nuevo una vez
                if (retry) scope.launch { playRadio(i, retry = false) }
                else { PlayerState.loading = false; shutdown() }
            }
        })
        p.setMediaItem(MediaItem.fromUri(url))
        p.volume = vol
        p.prepare()
        p.play()
    }

    /** Temporizador: fundido en el último minuto. */
    private val tick = object : Runnable {
        override fun run() {
            val end = PlayerState.sleepEnd
            if (end > 0) {
                val left = end - System.currentTimeMillis()
                if (left <= 0) { shutdown(); return }
                vol = (left / 60_000f).coerceIn(0f, 1f)
                exo?.volume = vol
                synth?.setVolume(vol)
            }
            h.postDelayed(this, 1000)
        }
    }

    private fun shutdown() {
        h.removeCallbacksAndMessages(null)
        releaseSources()
        PlayerState.what = null
        PlayerState.loading = false
        PlayerState.sleepEnd = 0L
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        releaseSources()
        PlayerState.what = null
        PlayerState.sleepEnd = 0L
        scope.cancel()
        super.onDestroy()
    }
}
