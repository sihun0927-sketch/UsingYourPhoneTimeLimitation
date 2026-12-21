package app.phonelimit.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.phonelimit.data.DataStoreSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 폰을 재부팅하면 서비스를 다시 시작한다. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (DataStoreSettings(context).load().onboardingCompleted()) LimitService.start(context)
            } finally {
                pending.finish()
            }
        }
    }
}
