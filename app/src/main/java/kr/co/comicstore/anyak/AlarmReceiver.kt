package kr.co.comicstore.anyak

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 시간이 다 됐을 때 OS 가 깨워주는 곳.
 * 앱이 꺼져 있어도 여기까지는 반드시 도달한다.
 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CANCEL = "kr.co.comicstore.anyak.CANCEL"   // 돌아가는 중 취소
        const val ACTION_STOP = "kr.co.comicstore.anyak.STOP"       // 울리는 알람 끄기
        const val ACTION_AGAIN = "kr.co.comicstore.anyak.AGAIN"     // 끄고 같은 시간으로 다시
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_CANCEL -> { Timer.cancel(ctx); return }
            ACTION_STOP -> { AlarmService.stop(ctx); return }
            ACTION_AGAIN -> {
                AlarmService.stop(ctx)
                Timer.start(ctx, Timer.savedSeconds(ctx))
                return
            }
        }

        // 시간이 다 됨 → 소리·진동·알림은 서비스가 맡는다 (어떤 앱을 보고 있든 소리 남)
        Timer.finish(ctx)
        AlarmService.start(ctx)

        // 화면이 꺼져 있으면 알람 화면이 바로 뜬다.
        // 다른 앱을 쓰는 중이면 안드로이드가 막는데, 그때는 위에서 내려오는 알림이 대신한다.
        try {
            ctx.startActivity(
                Intent(ctx, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            )
        } catch (_: Exception) {
        }
    }
}
