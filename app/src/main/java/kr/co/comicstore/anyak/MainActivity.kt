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
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kr.co.comicstore.anyak.databinding.ActivityMainBinding

/**
 * 화면은 이것 하나뿐이다.
 * 멈춰 있을 때: 시간·분·초 숫자 바퀴 + 바로 고르는 단추 + 큰 시작 단추
 * 돌아갈 때:   남은 시간을 크게 + 취소 단추
 */
class MainActivity : AppCompatActivity() {

    private lateinit var ui: ActivityMainBinding
    private val tick = Handler(Looper.getMainLooper())

    /** 바로 고르는 단추 (초) */
    private val presets = intArrayOf(5 * 60, 10 * 60, 15 * 60, 30 * 60)

    /** 화면에 보이는 동안만 숫자를 새로 그린다 */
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

        setupPicker(ui.pickH, 99)
        setupPicker(ui.pickM, 59)
        setupPicker(ui.pickS, 59)
        setupPresets()
        showSeconds(Timer.savedSeconds(this))

        ui.main.setOnClickListener {
            if (Timer.endAt(this) > 0L) {
                Timer.cancel(this)
                showSeconds(Timer.savedSeconds(this))
            } else {
                val secs = pickedSeconds()
                if (secs <= 0) {
                    Toast.makeText(this, R.string.need_time, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (!canScheduleExactAlarm()) {
                    askExactAlarmPermission()
                    return@setOnClickListener
                }
                Timer.start(this, secs)
            }
            render()
        }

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

    /* ---------------- 숫자 바퀴 ---------------- */

    private fun setupPicker(p: NumberPicker, max: Int) {
        p.minValue = 0
        p.maxValue = max
        // 글자로 미리 넣어둬야 처음부터 "05" 처럼 두 자리로 보인다
        p.displayedValues = Array(max + 1) { String.format("%02d", it) }
        p.wrapSelectorWheel = true
        p.descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            p.textSize = sp(46f)
            p.textColor = ContextCompat.getColor(this, R.color.fg)
            p.selectionDividerHeight = 0
        }
        p.setOnValueChangedListener { _, _, _ -> markPreset() }
    }

    private fun pickedSeconds(): Int =
        ui.pickH.value * 3600 + ui.pickM.value * 60 + ui.pickS.value

    private fun showSeconds(total: Int) {
        ui.pickH.value = (total / 3600).coerceIn(0, 99)
        ui.pickM.value = (total % 3600) / 60
        ui.pickS.value = total % 60
        markPreset()
    }

    /* ---------------- 바로 고르는 단추 ---------------- */

    private fun setupPresets() {
        val gap = dp(10)
        presets.forEach { secs ->
            val b = Button(this).apply {
                text = hms(secs)
                isAllCaps = false
                textSize = 17f
                setTextColor(ContextCompat.getColor(context, R.color.fg))
                background = ContextCompat.getDrawable(context, R.drawable.chip_bg)
                stateListAnimator = null
                minWidth = dp(112)
                setPadding(dp(18), 0, dp(18), 0)
                tag = secs
                setOnClickListener { showSeconds(secs) }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(56)
            ).apply { marginEnd = gap }
            ui.presets.addView(b, lp)
        }
    }

    /** 지금 바퀴 값과 같은 단추는 테두리 색을 바꿔 표시 */
    private fun markPreset() {
        val now = pickedSeconds()
        for (i in 0 until ui.presets.childCount) {
            val b = ui.presets.getChildAt(i) as Button
            val on = b.tag == now
            b.setTextColor(ContextCompat.getColor(this, if (on) R.color.accent else R.color.fg))
        }
    }

    /* ---------------- 화면 그리기 ---------------- */

    private fun render() {
        val endAt = Timer.endAt(this)

        if (endAt == 0L) {
            if (ui.runArea.visibility == View.VISIBLE) {
                // 방금 끝났거나 취소됨 → 바퀴를 마지막 값으로 되돌린다
                showSeconds(Timer.savedSeconds(this))
            }
            ui.pickArea.visibility = View.VISIBLE
            ui.runArea.visibility = View.GONE
            ui.main.setText(R.string.start)
            ui.main.setBackgroundResource(R.drawable.start_bg)
            ui.main.setTextColor(ContextCompat.getColor(this, R.color.on_accent))
            ui.hint.setText(R.string.hint_idle)
        } else {
            val left = endAt - System.currentTimeMillis()
            ui.pickArea.visibility = View.GONE
            ui.runArea.visibility = View.VISIBLE
            ui.time.text = hms(((left + 999) / 1000).toInt())
            ui.main.setText(R.string.cancel)
            ui.main.setBackgroundResource(R.drawable.cancel_bg)
            ui.main.setTextColor(ContextCompat.getColor(this, R.color.fg))
            ui.hint.setText(R.string.hint_running)
        }
    }

    /** 1시간 넘으면 01:05:00, 아니면 05:00 */
    private fun hms(totalSecs: Int): String {
        val t = totalSecs.coerceAtLeast(0)
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        return if (h > 0) String.format("%02d:%02d:%02d", h, m, s)
        else String.format("%02d:%02d", m, s)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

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
