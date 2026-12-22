package app.phonelimit.service

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import app.phonelimit.core.Config

/**
 * 밀어내기용 화면. 보이지 않는 채로 PiP 화면이 됐다가 스스로 닫힌다.
 * 안드로이드는 PiP 화면을 한 번에 하나만 두므로, 떠 있던 다른 앱의 PiP 화면이 내려간다.
 */
class PushOutActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var entered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handler.postDelayed(::finishAndRemoveTask, Config.PUSH_OUT_SHOW_MS)
    }

    override fun onResume() {
        super.onResume()
        if (entered) return
        entered = true
        // PiP 화면이 되지 못하면 화면 전체를 차지해 밑의 앱을 누를 수 없으므로 바로 닫는다.
        if (!enterPictureInPictureMode(PictureInPictureParams.Builder().build())) finishAndRemoveTask()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        /** 앱이 화면에 없어도 띄울 수 있는 것은 다른 앱 위에 표시 권한이 있어서다. */
        fun start(context: Context) {
            context.startActivity(
                Intent(context, PushOutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
