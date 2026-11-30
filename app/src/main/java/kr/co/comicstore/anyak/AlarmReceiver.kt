package kr.co.comicstore.anyak

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 시간이 다 됐을 때 OS 가 깨워주는 곳.
 * 앱이 꺼져 있어도 여기까지는 반드시 도달한다.
 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CANCEL = "kr.co.comicstore.anyak.CANCEL"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        // 진행 중 알림의 "취소" 를 누른 경우
        if (intent.action == ACTION_CANCEL) {
            Timer.cancel(ctx)
            return
        }

        Timer.finish(ctx)
        Timer.createChannels(ctx)

        val full = Intent(ctx, AlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val fullPending = PendingIntent.getActivity(
            ctx, 10, full,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        /*
          전체화면 알림(full screen intent).
          화면이 꺼져 있거나 잠겨 있으면 알람 화면이 바로 올라오고,
          폰을 쓰는 중이면 위에서 내려오는 알림으로 뜬다. 시계 앱과 같은 방식이다.
        */
        val noti = Notification.Builder(ctx, Timer.CHANNEL_ALARM)
            .setContentTitle(ctx.getString(R.string.alarm_title))
            .setContentText(ctx.getString(R.string.alarm_body))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullPending, true)
            .setContentIntent(fullPending)
            .build()

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(Timer.NOTI_ALARM, noti)

        // 화면이 켜져 있는 상태라면 알람 화면을 바로 띄운다
        try {
            ctx.startActivity(full)
        } catch (e: Exception) {
            // 백그라운드 실행 제한에 걸리면 위의 전체화면 알림이 대신 처리한다
        }
    }
}
