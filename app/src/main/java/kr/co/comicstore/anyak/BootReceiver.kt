package kr.co.comicstore.anyak

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 폰을 다시 켜면 걸어둔 알람이 사라진다.
 * 그래서 부팅 직후에 다시 걸어준다. 시계 앱도 똑같이 한다.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Timer.restoreAfterBoot(ctx)
        }
    }
}
