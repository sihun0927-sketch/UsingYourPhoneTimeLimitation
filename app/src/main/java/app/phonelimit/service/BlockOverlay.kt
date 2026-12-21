package app.phonelimit.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 차단 화면. 아래 앱을 종료하지 않고 덮기만 한다. 메인 스레드에서만 부른다. */
class BlockOverlay(context: Context) {
    private val context = context.applicationContext
    private val windows = this.context.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var shownResetAt: Instant? = null

    /** 이미 떠 있으면 [resetAt]이 달라졌을 때만 다시 그린다. */
    fun show(resetAt: Instant) {
        if (view != null && shownResetAt == resetAt) return
        hide()
        view = createView(resetAt).also { windows.addView(it, layoutParams()) }
        shownResetAt = resetAt
    }

    fun hide() {
        view?.let(windows::removeView)
        view = null
        shownResetAt = null
    }

    private fun createView(resetAt: Instant): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.BLACK)
        addView(textView("오늘의 사용 시간을 모두 썼습니다", 24f))
        val time = TIME_FORMAT.format(resetAt.atZone(ZoneId.systemDefault()))
        addView(textView("${time}에 다시 쓸 수 있습니다", 18f))
        addView(
            Button(context).apply {
                text = "홈으로"
                setOnClickListener { goHome() }
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
    }

    private fun textView(content: String, size: Float) = TextView(context).apply {
        text = content
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(0, 0, 0, (16 * resources.displayMetrics.density).toInt())
    }

    private fun goHome() {
        context.startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        // 포커스를 받지 않아 뒤로 동작을 가로채지 않는다. 터치는 전체 화면이라 모두 받는다.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.OPAQUE,
    ).apply {
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private companion object {
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
