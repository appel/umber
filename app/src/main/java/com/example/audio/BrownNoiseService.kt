package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground mediaPlayback service providing continuous brown noise playback
 * even when the screen turns off or the user switches apps.
 */
class BrownNoiseService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var audioManager: AudioManager
  private lateinit var engine: BrownNoiseEngine

  private var audioFocusRequest: AudioFocusRequest? = null
  private var sleepTimerJob: Job? = null
  private var noisyReceiverRegistered = false
  private var resumeOnFocusGain = false

  private val becomingNoisyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
          pausePlayback()
        }
      }
    }

  private val focusChangeListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      when (focusChange) {
        AudioManager.AUDIOFOCUS_LOSS -> {
          resumeOnFocusGain = false
          pausePlayback()
        }
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
          if (PlaybackRepository.playbackState.value.isPlaying) {
            resumeOnFocusGain = true
            pausePlayback(keepFocusRequest = true)
          }
        }
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
          engine.setDucked(true)
        }
        AudioManager.AUDIOFOCUS_GAIN -> {
          engine.setDucked(false)
          if (resumeOnFocusGain) {
            resumeOnFocusGain = false
            startPlayback()
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    engine =
      BrownNoiseEngine { telemetry ->
        PlaybackRepository.updateTelemetry(telemetry)
      }
    createNotificationChannel()
    observeAudioParameters()
  }

  private fun observeAudioParameters() {
    serviceScope.launch {
      PlaybackRepository.playbackState
        .map { Triple(it.volume, it.isMuted, it.tone) }
        .distinctUntilChanged()
        .collect { (vol, muted, tone) ->
          engine.setVolume(vol)
          engine.setMuted(muted)
          engine.setTone(tone)
        }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_PLAY -> startPlayback()
      ACTION_PAUSE -> pausePlayback()
      ACTION_TOGGLE -> {
        if (PlaybackRepository.playbackState.value.isPlaying) {
          pausePlayback()
        } else {
          startPlayback()
        }
      }
      ACTION_STOP -> stopServiceCompletely()
      ACTION_SET_TIMER -> {
        val minutes = intent.getIntExtra(EXTRA_TIMER_MINUTES, -1)
        configureSleepTimer(if (minutes > 0) minutes else null)
      }
    }
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    sleepTimerJob?.cancel()
    unregisterNoisyReceiver()
    abandonAudioFocus()
    engine.stopImmediately()
    PlaybackRepository.updatePlaying(false)
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun startPlayback() {
    if (!requestAudioFocus()) return

    val state = PlaybackRepository.playbackState.value
    engine.setVolume(state.volume)
    engine.setMuted(state.isMuted)
    engine.setTone(state.tone)
    engine.setDucked(false)

    PlaybackRepository.updatePlaying(true)
    registerNoisyReceiver()

    val notification = buildNotification(isPlaying = true)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }

    engine.start()

    val remaining = PlaybackRepository.playbackState.value.sleepTimerRemainingSeconds
    if (remaining != null && remaining > 0) {
      launchSleepCountdown(remaining)
    }
  }

  private fun pausePlayback(keepFocusRequest: Boolean = false, fadeSeconds: Float = 0.28f) {
    sleepTimerJob?.cancel()
    engine.stopGracefully(fadeSeconds = fadeSeconds)
    PlaybackRepository.updatePlaying(false)
    unregisterNoisyReceiver()
    if (!keepFocusRequest) {
      abandonAudioFocus()
    }
    updateNotification(isPlaying = false)
  }

  private fun stopServiceCompletely() {
    sleepTimerJob?.cancel()
    PlaybackRepository.updateSleepTimer(null, null)
    engine.stopGracefully(fadeSeconds = 0.22f)
    PlaybackRepository.updatePlaying(false)
    unregisterNoisyReceiver()
    abandonAudioFocus()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun configureSleepTimer(minutes: Int?) {
    sleepTimerJob?.cancel()
    if (minutes == null || minutes <= 0) {
      PlaybackRepository.updateSleepTimer(null, null)
      return
    }
    val totalSeconds = minutes * 60
    PlaybackRepository.updateSleepTimer(minutes, totalSeconds)
    if (PlaybackRepository.playbackState.value.isPlaying) {
      launchSleepCountdown(totalSeconds)
    }
  }

  private fun launchSleepCountdown(startSeconds: Int) {
    sleepTimerJob?.cancel()
    sleepTimerJob =
      serviceScope.launch {
        var remaining = startSeconds
        while (remaining > 0 && PlaybackRepository.playbackState.value.isPlaying) {
          delay(1000L)
          remaining -= 1
          PlaybackRepository.updateSleepTimer(
            durationMinutes = PlaybackRepository.playbackState.value.sleepTimerDurationMinutes,
            remainingSeconds = remaining,
          )
        }
        if (remaining <= 0 && PlaybackRepository.playbackState.value.isPlaying) {
          PlaybackRepository.updateSleepTimer(null, null)
          pausePlayback(fadeSeconds = 4.0f)
        }
      }
  }

  private fun requestAudioFocus(): Boolean {
    val result =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val request =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        audioFocusRequest = request
        audioManager.requestAudioFocus(request)
      } else {
        @Suppress("DEPRECATION")
        audioManager.requestAudioFocus(
          focusChangeListener,
          AudioManager.STREAM_MUSIC,
          AudioManager.AUDIOFOCUS_GAIN,
        )
      }
    return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
  }

  private fun abandonAudioFocus() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
      audioFocusRequest = null
    } else {
      @Suppress("DEPRECATION")
      audioManager.abandonAudioFocus(focusChangeListener)
    }
  }

  private fun registerNoisyReceiver() {
    if (noisyReceiverRegistered) return
    val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    ContextCompat.registerReceiver(
      this,
      becomingNoisyReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    noisyReceiverRegistered = true
  }

  private fun unregisterNoisyReceiver() {
    if (!noisyReceiverRegistered) return
    runCatching { unregisterReceiver(becomingNoisyReceiver) }
    noisyReceiverRegistered = false
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.notif_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.notif_channel_desc)
          setShowBadge(false)
          lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
      val manager = getSystemService(NotificationManager::class.java)
      manager.createNotificationChannel(channel)
    }
  }

  private fun updateNotification(isPlaying: Boolean) {
    val manager = getSystemService(NotificationManager::class.java)
    manager.notify(NOTIFICATION_ID, buildNotification(isPlaying))
  }

  private fun buildNotification(isPlaying: Boolean): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val toggleAction = if (isPlaying) ACTION_PAUSE else ACTION_PLAY
    val toggleLabel =
      getString(if (isPlaying) R.string.notif_action_pause else R.string.notif_action_play)
    val togglePendingIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, BrownNoiseService::class.java).setAction(toggleAction),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopPendingIntent =
      PendingIntent.getService(
        this,
        2,
        Intent(this, BrownNoiseService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val statusText =
      getString(if (isPlaying) R.string.notif_text_playing else R.string.notif_text_paused)

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notif_wave)
      .setContentTitle(getString(R.string.notif_title))
      .setContentText(statusText)
      .setContentIntent(contentPendingIntent)
      .setOngoing(isPlaying)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .addAction(0, toggleLabel, togglePendingIntent)
      .addAction(0, getString(R.string.notif_action_stop), stopPendingIntent)
      .build()
  }

  companion object {
    private const val CHANNEL_ID = "umber_brown_noise_playback"
    private const val NOTIFICATION_ID = 1001

    const val ACTION_PLAY = "com.example.umber.action.PLAY"
    const val ACTION_PAUSE = "com.example.umber.action.PAUSE"
    const val ACTION_TOGGLE = "com.example.umber.action.TOGGLE"
    const val ACTION_STOP = "com.example.umber.action.STOP"
    const val ACTION_SET_TIMER = "com.example.umber.action.SET_TIMER"

    const val EXTRA_TIMER_MINUTES = "extra_timer_minutes"

    fun sendPlay(context: Context) {
      val intent = Intent(context, BrownNoiseService::class.java).setAction(ACTION_PLAY)
      ContextCompat.startForegroundService(context, intent)
    }

    fun sendPause(context: Context) {
      val intent = Intent(context, BrownNoiseService::class.java).setAction(ACTION_PAUSE)
      context.startService(intent)
    }

    fun sendSleepTimer(context: Context, minutes: Int?) {
      if (minutes == null || minutes <= 0) {
        PlaybackRepository.updateSleepTimer(null, null)
      } else {
        PlaybackRepository.updateSleepTimer(minutes, minutes * 60)
      }
      if (PlaybackRepository.playbackState.value.isPlaying) {
        val intent =
          Intent(context, BrownNoiseService::class.java)
            .setAction(ACTION_SET_TIMER)
            .putExtra(EXTRA_TIMER_MINUTES, minutes ?: -1)
        context.startService(intent)
      }
    }
  }
}
