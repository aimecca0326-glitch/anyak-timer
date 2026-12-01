package kr.co.comicstore.anyak

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * 타이머의 핵심.
 *
 * 중요한 점은 "시간을 우리가 재지 않는다"는 것이다.
 * 안드로이드 OS 에게 "이 시각에 깨워달라"고 등록만 해두고 손을 뗀다.
 * 그래서 앱이 꺼져 있어도, 화면이 꺼져 있어도, 최근앱에서 밀어내도 울린다.
 * 기본 시계 앱이 쓰는 방식과 같다.
 */
object Timer {

    const val CHANNEL_RUNNING = "anyak_running"   // 진행 중 표시용 (소리 없음)
    const val CHANNEL_ALARM = "anyak_alarm2"      // 시간 됐을 때 (소리·진동은 서비스가 냄)

    const val NOTI_RUNNING = 1
    const val NOTI_ALARM = 2

    private const val PREFS = "anyak"
    private const val KEY_END_AT = "endAt"
    private const val KEY_SECONDS = "seconds"
    private const val KEY_OLD_MINUTES = "minutes"   // 예전 판이 쓰던 값

    /** 타이머 시작 — 지정한 초 뒤에 울리도록 OS 에 등록한다 */
    fun start(ctx: Context, seconds: Int) {
        val secs = seconds.coerceAtLeast(1)
        val endAt = System.currentTimeMillis() + secs * 1000L
        saveEndAt(ctx, endAt, secs)
        scheduleAlarm(ctx, endAt)
        showRunningNotification(ctx, endAt)
    }

    /** 타이머 취소 — 등록해둔 알람과 알림을 모두 지운다 */
    fun cancel(ctx: Context) {
        alarmManager(ctx).cancel(alarmIntent(ctx))
        clearEndAt(ctx)
        notificationManager(ctx).apply {
            cancel(NOTI_RUNNING)
            cancel(NOTI_ALARM)
        }
    }

    /** 알람이 울린 뒤 정리 (진행 중 표시만 지움) */
    fun finish(ctx: Context) {
        clearEndAt(ctx)
        notificationManager(ctx).cancel(NOTI_RUNNING)
    }

    /** 지금 타이머가 돌고 있으면 끝나는 시각, 아니면 0 */
    fun endAt(ctx: Context): Long {
        val saved = prefs(ctx).getLong(KEY_END_AT, 0L)
        return if (saved > System.currentTimeMillis()) saved else 0L
    }

    /** 마지막에 쓴 시간(초). 처음엔 5분 */
    fun savedSeconds(ctx: Context): Int {
        val p = prefs(ctx)
        if (p.contains(KEY_SECONDS)) return p.getInt(KEY_SECONDS, 300)
        return p.getInt(KEY_OLD_MINUTES, 5) * 60
    }

    fun saveSeconds(ctx: Context, seconds: Int) {
        prefs(ctx).edit().putInt(KEY_SECONDS, seconds).apply()
    }

    /** 폰을 다시 켠 뒤 호출 — 아직 시간이 남았으면 알람을 다시 건다 */
    fun restoreAfterBoot(ctx: Context) {
        val endAt = endAt(ctx)
        if (endAt == 0L) return
        scheduleAlarm(ctx, endAt)
        showRunningNotification(ctx, endAt)
    }

    /* ---------------- 안쪽 ---------------- */

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun saveEndAt(ctx: Context, endAt: Long, seconds: Int) {
        prefs(ctx).edit()
            .putLong(KEY_END_AT, endAt)
            .putInt(KEY_SECONDS, seconds)
            .apply()
    }

    private fun clearEndAt(ctx: Context) {
        prefs(ctx).edit().remove(KEY_END_AT).apply()
    }

    private fun alarmManager(ctx: Context) =
        ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun notificationManager(ctx: Context) =
        ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun alarmIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            ctx, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * setAlarmClock 을 쓴다.
     * 이게 가장 강한 등급이라 절전 모드(Doze)에서도 제 시각에 울린다.
     * 대신 상태표시줄에 알람 아이콘이 뜨는데, 그건 정상이다.
     */
    private fun scheduleAlarm(ctx: Context, endAt: Long) {
        val am = alarmManager(ctx)
        val showIntent = PendingIntent.getActivity(
            ctx, 1, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(endAt, showIntent), alarmIntent(ctx))
    }

    /**
     * 진행 중 알림.
     * 숫자를 우리가 1초마다 고쳐 쓰는 게 아니라, 끝나는 시각만 알려주면
     * 안드로이드가 알아서 1초씩 줄여가며 보여준다. (setUsesChronometer)
     */
    private fun showRunningNotification(ctx: Context, endAt: Long) {
        createChannels(ctx)

        val open = PendingIntent.getActivity(
            ctx, 2, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getBroadcast(
            ctx, 3, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val noti = Notification.Builder(ctx, CHANNEL_RUNNING)
            .setContentTitle(ctx.getString(R.string.running_title))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setShowWhen(true)
            .setWhen(endAt)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setContentIntent(open)
            .addAction(
                Notification.Action.Builder(
                    null, ctx.getString(R.string.cancel), stop
                ).build()
            )
            .build()

        notificationManager(ctx).notify(NOTI_RUNNING, noti)
    }

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = notificationManager(ctx)

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RUNNING,
                ctx.getString(R.string.channel_running),
                NotificationManager.IMPORTANCE_LOW      // 조용히, 소리 없음
            ).apply {
                description = ctx.getString(R.string.channel_running_desc)
                setShowBadge(false)
            }
        )

        nm.deleteNotificationChannel("anyak_alarm")    // 예전 판 채널 (진동이 박혀 있음)

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALARM,
                ctx.getString(R.string.channel_alarm),
                NotificationManager.IMPORTANCE_HIGH     // 소리·진동·화면 위로
            ).apply {
                description = ctx.getString(R.string.channel_alarm_desc)
                enableVibration(false)                  // 진동은 서비스가 직접 낸다
                setBypassDnd(true)                      // 방해금지 모드도 뚫는다
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)                    // 소리는 알람 화면에서 직접 낸다
            }
        )
    }
}
