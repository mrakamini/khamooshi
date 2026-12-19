package ir.khamooshi.app.sound

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ir.khamooshi.app.R
import ir.khamooshi.app.report.Notifier
import ir.khamooshi.app.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plays a calm sound with a slow fade-in, and fades out at the end of the timer.
 * It steps aside for calls and other audio (audio focus), so calls always work.
 */
class SleepSoundService : Service() {

    @Volatile private var kind = SleepSoundKind.RAIN
    @Volatile private var stopAtElapsed = 0L // 0 = no timer
    @Volatile private var paused = false
    @Volatile private var quit = false
    private var thread: Thread? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> paused = false
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> paused = true
            AudioManager.AUDIOFOCUS_LOSS -> stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        kind = intent?.getStringExtra(EXTRA_KIND)?.let { runCatching { SleepSoundKind.valueOf(it) }.getOrNull() }
            ?: SleepSoundKind.RAIN
        val minutes = intent?.getIntExtra(EXTRA_TIMER, 0) ?: 0
        stopAtElapsed = if (minutes > 0) SystemClock.elapsedRealtime() + minutes * 60_000L else 0L
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "could not go foreground", t)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!requestFocus()) {
            stopSelf()
            return START_NOT_STICKY
        }
        _playing.value = kind
        if (thread == null) {
            quit = false
            thread = Thread(::play, "sleep-sound").apply { start() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        quit = true
        thread?.join(500)
        thread = null
        focusRequest?.let { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        _playing.value = null
        super.onDestroy()
    }

    private fun requestFocus(): Boolean {
        val am = getSystemService(AudioManager::class.java) ?: return false
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(ATTRIBUTES)
            .setOnAudioFocusChangeListener(focusListener)
            .setWillPauseWhenDucked(true)
            .build()
            .also { focusRequest = it }
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun play() {
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            track = AudioTrack.Builder()
                .setAudioAttributes(ATTRIBUTES)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf * 2, BLOCK * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            var current = kind
            var gen = NoiseGenerator(current, RATE, seed = SystemClock.elapsedRealtime().toInt())
            val samples = FloatArray(BLOCK)
            val pcm = ShortArray(BLOCK)
            var gain = 0f
            val fadeInStep = 1f / (FADE_IN_S * RATE)
            track.play()
            while (!quit) {
                if (paused) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                    gain = 0f
                    Thread.sleep(200)
                    continue
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                if (kind != current) {
                    current = kind
                    gen = NoiseGenerator(current, RATE, seed = SystemClock.elapsedRealtime().toInt())
                    gain = 0f
                }
                // Fade out over the last 30 seconds of the timer.
                val stopAt = stopAtElapsed
                val outFactor = if (stopAt == 0L) 1f else {
                    val left = stopAt - SystemClock.elapsedRealtime()
                    if (left <= 0) break
                    (left / (FADE_OUT_S * 1000f)).coerceAtMost(1f)
                }
                gen.fill(samples)
                for (i in 0 until BLOCK) {
                    if (gain < 1f) gain = (gain + fadeInStep).coerceAtMost(1f)
                    pcm[i] = (samples[i] * gain * outFactor * VOLUME * Short.MAX_VALUE).toInt().toShort()
                }
                track.write(pcm, 0, BLOCK)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "playback failed", t)
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
            if (!quit) ContextCompat.getMainExecutor(this).execute { stopSelf() }
        }
    }

    private fun notification(): Notification {
        Notifier.ensureChannels(this)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, SleepSoundService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, Notifier.CHANNEL_LOCK)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle("صدای ${kind.label}")
            .setContentText("آروم پخش می‌شه تا راحت‌تر خوابت ببره.")
            .setContentIntent(open)
            .addAction(0, "قطع صدا", stop)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val TAG = "SleepSoundService"
        private const val NOTIFICATION_ID = 2
        private const val ACTION_STOP = "ir.khamooshi.app.action.STOP_SOUND"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_TIMER = "timer"
        private const val RATE = 22_050
        private const val BLOCK = 1_024
        private const val FADE_IN_S = 20f
        private const val FADE_OUT_S = 30f
        private const val VOLUME = 0.7f

        private val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        private val _playing = MutableStateFlow<SleepSoundKind?>(null)

        /** The sound playing now, or null. */
        val playing: StateFlow<SleepSoundKind?> = _playing.asStateFlow()

        /** Starts or switches the sound. Returns false if Android did not allow it right now. */
        fun start(context: Context, kind: SleepSoundKind, timerMinutes: Int): Boolean = try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, SleepSoundService::class.java)
                    .putExtra(EXTRA_KIND, kind.name)
                    .putExtra(EXTRA_TIMER, timerMinutes),
            )
            true
        } catch (t: Throwable) {
            Log.w(TAG, "could not start sound", t)
            false
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, SleepSoundService::class.java)) }
        }
    }
}
