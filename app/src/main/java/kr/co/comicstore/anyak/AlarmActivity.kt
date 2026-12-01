package kr.co.comicstore.anyak

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import kr.co.comicstore.anyak.databinding.ActivityAlarmBinding

/**
 * 시간이 다 됐을 때 잠금화면을 덮고 뜨는 알람 화면.
 * 소리·진동은 여기서 내지 않는다 — AlarmService 가 낸다.
 * 이 화면은 끄기 / 다시 시작 단추만 맡는다.
 */
class AlarmActivity : AppCompatActivity() {

    private lateinit var ui: ActivityAlarmBinding
    private val handler = Handler(Looper.getMainLooper())

    /** 알림의 「끄기」로 껐으면 이 화면도 스스로 닫힌다 */
    private val watch = object : Runnable {
        override fun run() {
            if (!AlarmService.ringing) { finish(); return }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        ui = ActivityAlarmBinding.inflate(layoutInflater)
        setContentView(ui.root)

        ui.stop.setOnClickListener {
            AlarmService.stop(this)
            finish()
        }

        ui.snooze.setOnClickListener {
            AlarmService.stop(this)
            Timer.start(this, Timer.savedSeconds(this))
            finish()
        }

        // 뒤로가기로는 못 끄게 — 단추를 눌러야 꺼진다 (안드로이드 16 방식)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { }
        })

        // 서비스가 막 시작되는 중일 수 있으니 잠깐 기다렸다가 지켜본다
        handler.postDelayed(watch, 2000)
    }

    override fun onDestroy() {
        handler.removeCallbacks(watch)
        super.onDestroy()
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

}
