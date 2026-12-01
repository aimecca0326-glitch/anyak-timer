package kr.co.comicstore.anyak

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import kr.co.comicstore.anyak.databinding.ActivityAlarmBinding

/**
 * 시간이 다 됐을 때 뜨는 알람 화면.
 * 잠금화면을 덮고 올라오며, 소리는 "알람 전용" 통로로 낸다.
 * 그래서 유튜브 같은 다른 앱 소리에 묻히지 않고, 무음·방해금지 모드도 뚫는다.
 */
class AlarmActivity : AppCompatActivity() {

    private lateinit var ui: ActivityAlarmBinding
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        ui = ActivityAlarmBinding.inflate(layoutInflater)
        setContentView(ui.root)

        ui.stop.setOnClickListener {
            stopEverything()
            finish()
        }

        ui.snooze.setOnClickListener {
            stopEverything()
            Timer.start(this, Timer.savedSeconds(this))
            finish()
        }

        startSound()
        startVibration()
    }

    /** 화면이 꺼져 있어도 켜고, 잠금화면 위에 뜨게 한다 */
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                .requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun startSound() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return

            player = MediaPlayer().apply {
                setDataSource(this@AlarmActivity, uri)
                // USAGE_ALARM 이 핵심 — 알람 전용 통로로 나간다
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            // 소리를 못 내도 진동과 화면은 그대로 동작한다
        }
    }

    private fun startVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 300, 600, 300, 600, 900)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
        }
    }

    private fun stopEverything() {
        try { player?.stop(); player?.release() } catch (e: Exception) {}
        player = null
        try { vibrator?.cancel() } catch (e: Exception) {}
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(Timer.NOTI_ALARM)
    }

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }

    /** 뒤로가기로는 못 끄게 — 버튼을 눌러야 꺼진다 */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 아무것도 하지 않는다
    }
}
