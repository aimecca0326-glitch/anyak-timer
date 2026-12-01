package kr.co.comicstore.anyak

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 알람 소리·진동을 내는 곳.
 *
 * 예전에는 소리를 "알람 화면"에서 냈다. 그런데 유튜브처럼 다른 앱을 보고 있으면
 * 안드로이드가 알람 화면을 띄우지 않고 위에서 내려오는 알림만 보여준다.
 * 그러면 화면이 안 열려서 소리도 안 났다 (진동만 옴).
 *
 * 그래서 소리를 화면과 떼어 여기(포그라운드 서비스)에서 낸다.
 * 화면이 열리든 말든, 무슨 앱을 보고 있든 소리가 난다. 시계 앱과 같은 방식.
 */
class AlarmService : Service() {

    companion object {
        /** 지금 울리는 중인지 — 알람 화면이 스스로 닫힐 때 쓴다 */
        @Volatile var ringing = false

        /** 아무도 안 끄면 이만큼 뒤에 저절로 멈춘다 */
        private const val AUTO_STOP_MS = 5 * 60_000L

        fun start(ctx: Context) {
            val i = Intent(ctx, AlarmService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
            else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, AlarmService::class.java))
        }
    }

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focus: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Timer.createChannels(this)
        val noti = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(Timer.NOTI_ALARM, noti, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(Timer.NOTI_ALARM, noti)
        }

        if (!ringing) {
            ringing = true
            startSound()
            startVibration()
            handler.postDelayed(autoStop, AUTO_STOP_MS)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ringing = false
        handler.removeCallbacks(autoStop)
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        try { vibrator?.cancel() } catch (_: Exception) {}
        releaseFocus()
        super.onDestroy()
    }

    /* ---------------- 알림 ---------------- */

    private fun buildNotification(): Notification {
        val full = Intent(this, AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val fullPending = PendingIntent.getActivity(
            this, 10, full,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getBroadcast(
            this, 11,
            Intent(this, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val againPending = PendingIntent.getBroadcast(
            this, 12,
            Intent(this, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_AGAIN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        /*
          화면이 꺼져 있거나 잠겨 있으면 → 알람 화면이 바로 올라온다
          다른 앱을 쓰는 중이면       → 위에서 알림이 내려오고, 거기 「끄기」 단추로 끈다
        */
        return Notification.Builder(this, Timer.CHANNEL_ALARM)
            .setContentTitle(getString(R.string.alarm_title))
            .setContentText(getString(R.string.alarm_body))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullPending, true)
            .setContentIntent(fullPending)
            .addAction(Notification.Action.Builder(null, getString(R.string.alarm_stop_short), stopPending).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.alarm_again), againPending).build())
            .build()
    }

    /* ---------------- 소리 ---------------- */

    private fun startSound() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)            // 알람 전용 통로 — 무음·방해금지도 뚫음
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        requestFocus(attrs)

        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            player = MediaPlayer().apply {
                setDataSource(this@AlarmService, uri)
                setAudioAttributes(attrs)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            // 소리를 못 내도 진동과 알림은 그대로 간다
        }
    }

    /**
     * 소리 차지하기 — 울리는 동안 유튜브 같은 다른 앱 소리를 잠깐 멈추게 한다.
     * 알람을 끄면 돌려준다 (유튜브가 알아서 다시 재생하기도 하고 멈춰 있기도 하다).
     */
    private fun requestFocus(attrs: AudioAttributes) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { }
            .build()
        focus = req
        try { am.requestAudioFocus(req) } catch (_: Exception) {}
    }

    private fun releaseFocus() {
        val req = focus ?: return
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try { am.abandonAudioFocusRequest(req) } catch (_: Exception) {}
        focus = null
    }

    /* ---------------- 진동 ---------------- */

    private fun startVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 300, 600, 300, 600, 900)
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            @Suppress("DEPRECATION")
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
        } catch (_: Exception) {
        }
    }
}
