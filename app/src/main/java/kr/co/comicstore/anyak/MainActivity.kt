package kr.co.comicstore.anyak

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kr.co.comicstore.anyak.databinding.ActivityMainBinding

/**
 * 화면은 이것 하나뿐이다.
 * 큰 숫자와 버튼 하나. 설정은 분만 바꾼다.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var ui: ActivityMainBinding
    private val tick = Handler(Looper.getMainLooper())

    /** 화면에 보이는 동안만 1초마다 숫자를 새로 그린다 */
    private val refresh = object : Runnable {
        override fun run() {
            render()
            tick.postDelayed(this, 250)
        }
    }

    private val askNotify =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)

        Timer.createChannels(this)
        askNotificationPermission()

        ui.main.setOnClickListener {
            if (Timer.endAt(this) > 0L) {
                Timer.cancel(this)
            } else {
                if (!canScheduleExactAlarm()) {
                    askExactAlarmPermission()
                    return@setOnClickListener
                }
                Timer.start(this, Timer.savedMinutes(this))
            }
            render()
        }

        ui.settings.setOnClickListener { showMinutesDialog() }

        render()
    }

    override fun onResume() {
        super.onResume()
        tick.post(refresh)
    }

    override fun onPause() {
        tick.removeCallbacks(refresh)
        super.onPause()
    }

    /* ---------------- 화면 그리기 ---------------- */

    private fun render() {
        val endAt = Timer.endAt(this)
        val minutes = Timer.savedMinutes(this)

        if (endAt == 0L) {
            ui.time.text = String.format("%d:00", minutes)
            ui.sub.setText(R.string.ready)
            ui.main.setText(R.string.start)
            ui.hint.setText(R.string.hint_idle)
        } else {
            val left = endAt - System.currentTimeMillis()
            ui.time.text = mmss(left)
            ui.sub.setText(R.string.left)
            ui.main.setText(R.string.cancel)
            ui.hint.setText(R.string.hint_running)
        }
    }

    private fun mmss(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format("%d:%02d", s / 60, s % 60)
    }

    /* ---------------- 설정 ---------------- */

    private fun showMinutesDialog() {
        val choices = arrayOf("1분", "3분", "5분", "10분", "15분", "20분", "30분")
        val values = intArrayOf(1, 3, 5, 10, 15, 20, 30)
        val now = Timer.savedMinutes(this)
        val checked = values.indexOf(now).let { if (it < 0) 2 else it }

        AlertDialog.Builder(this)
            .setTitle(R.string.pick_minutes)
            .setSingleChoiceItems(choices, checked) { dialog, which ->
                Timer.saveMinutes(this, values[which])
                render()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    /* ---------------- 권한 ---------------- */

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun canScheduleExactAlarm(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    /**
     * 정확한 알람 권한이 없으면 설정 화면으로 보낸다.
     * 이 권한이 있어야 절전 모드에서도 제 시각에 울린다.
     */
    private fun askExactAlarmPermission() {
        AlertDialog.Builder(this)
            .setTitle(R.string.need_exact_title)
            .setMessage(R.string.need_exact_body)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(Uri.parse("package:$packageName"))
                    )
                }
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }
}
