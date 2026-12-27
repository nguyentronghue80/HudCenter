package com.hudcenter.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.autocast.R
import java.lang.ref.WeakReference

/** Man hinh chao chu xe khi box khoi dong. Cham de dong som. Chi goi tu main thread. */
object Welcome {
    const val DEFAULT_OWNER = "Anh Huệ"
    const val MAX_NAME_LENGTH = 30
    private const val DURATION_MS = 8_000L
    /** Mot so box gui ca BOOT_COMPLETED lan QUICKBOOT_POWERON cho mot lan bat may. */
    private const val REPEAT_GUARD_MS = 120_000L
    private const val TAG = "HudCenterWelcome"

    // Khong dung "anh/chi" de hop voi moi ten chu xe.
    private val WISHES = listOf(
        "Chúc một ngày thật vui và mọi nẻo đường đều bình an!",
        "Thượng lộ bình an, vạn dặm như ý!",
        "Chúc chuyến đi êm ái, đi đến nơi, về đến chốn!",
        "Hôm nay là một ngày đẹp để lên đường. Lái xe thật vui nhé!",
        "Chúc đường thông hè thoáng, lòng luôn thảnh thơi!",
        "Captiva đã sẵn sàng. Chúc hành trình an toàn và nhiều niềm vui!",
        "Bình an trên từng cây số, nụ cười trên mọi chặng đường!",
        "Cứ thong thả mà đi, niềm vui đang chờ phía trước!",
        "Chúc vạn sự hanh thông, đi đâu cũng gặp may mắn!",
        "Thắt dây an toàn, bật bản nhạc yêu thích và lên đường thôi!",
        "Chúc cả nhà một chuyến đi rộn rã tiếng cười!",
        "Đường dài có Captiva đồng hành. Chúc một ngày an lành!"
    )

    private val handler = Handler(Looper.getMainLooper())
    private val closeLater = Runnable { close() }
    private var view: View? = null
    private var manager: WindowManager? = null
    private var bootShownAt = 0L
    /** Nut noi va vong toc do: tam an trong luc chao de khong de len chu. */
    private val floating = mutableListOf<WeakReference<View>>()

    private fun prefs(context: Context) =
        context.getSharedPreferences("welcome", Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean("enabled", true)

    fun setEnabled(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("enabled", value).apply()

    fun owner(context: Context): String =
        prefs(context).getString("owner", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_OWNER

    /** De trong thi tro ve ten mac dinh. */
    fun setOwner(context: Context, value: String) =
        prefs(context).edit().putString("owner", value.trim()).apply()

    /** Khong doc cai dat, nen dich vu toc do goi duoc ca truoc khi mo khoa may. */
    @JvmStatic
    fun hideDuringWelcome(floatingView: View) {
        floating.removeAll { it.get() == null || it.get() === floatingView }
        floating += WeakReference(floatingView)
        floatingView.visibility = if (view != null) View.INVISIBLE else View.VISIBLE
    }

    private fun setFloatingVisibility(value: Int) =
        floating.forEach { it.get()?.visibility = value }

    fun showAtBoot(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (!isEnabled(context) || bootShownAt > 0L && now - bootShownAt < REPEAT_GUARD_MS) return
        if (show(context)) bootShownAt = now
    }

    /**
     * Phan ket noi phai doi man hinh chao dong: cua so phu kin man hinh co the lam
     * dich vu Tro nang khong thay trang Cast ben duoi.
     */
    fun bootWaitMs(context: Context): Long {
        if (!isEnabled(context) || !Settings.canDrawOverlays(context)) return 0L
        // Hai BootReceiver khong co thu tu chac chan: chua hien thi doi du thoi gian.
        if (bootShownAt == 0L) return DURATION_MS + 1_000L
        return (bootShownAt + DURATION_MS + 1_000L - SystemClock.elapsedRealtime())
            .coerceAtLeast(0L)
    }

    /** @return false neu thieu quyen hoac Android khong cho hien. */
    fun show(base: Context): Boolean {
        val context = base.applicationContext
        if (!Settings.canDrawOverlays(context)) return false
        close()
        val wm = context.getSystemService(WindowManager::class.java)
        // Kich thuoc that, ke ca phan duoi thanh trang thai va thanh dieu huong.
        val screen = Point()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealSize(screen)
        val params = WindowManager.LayoutParams(
            screen.x, screen.y,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        return try {
            val created = build(context)
            wm.addView(created, params)
            view = created
            manager = wm
            setFloatingVisibility(View.INVISIBLE)
            handler.postDelayed(closeLater, DURATION_MS)
            true
        } catch (error: RuntimeException) {
            Log.e(TAG, "Khong hien duoc man hinh chao.", error)
            false
        }
    }

    private fun close() {
        handler.removeCallbacks(closeLater)
        val shown = view ?: return
        view = null
        setFloatingVisibility(View.VISIBLE)
        try {
            manager?.removeViewImmediate(shown)
        } catch (_: RuntimeException) {
            // Cua so da bi he thong thu hoi.
        }
    }

    private fun nextWish(context: Context): String {
        val last = prefs(context).getInt("lastWish", -1)
        val next = WISHES.indices.filter { it != last }.random()
        prefs(context).edit().putInt("lastWish", next).apply()
        return WISHES[next]
    }

    private fun build(context: Context): View {
        val metrics = context.resources.displayMetrics
        val wide = context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT
        val unit = minOf(metrics.widthPixels, metrics.heightPixels) / 100f
        val pad = (unit * 6).toInt()

        fun image(res: Int, scale: ImageView.ScaleType) = ImageView(context).apply {
            setImageResource(res)
            scaleType = scale
        }

        fun text(value: String, size: Float, color: Int) = TextView(context).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_PX, unit * size)
            setTextColor(color)
            setShadowLayer(unit, 0f, unit / 4, Color.argb(170, 0, 0, 0))
            gravity = if (wide) Gravity.START else Gravity.CENTER_HORIZONTAL
        }

        val name = text(owner(context), 13f, Color.WHITE).apply {
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL or
                if (wide) Gravity.START else Gravity.CENTER_HORIZONTAL
            // Ten dai tu thu nho cho vua mot dong.
            setAutoSizeTextTypeUniformWithConfiguration(
                (unit * 4).toInt().coerceAtLeast(1),
                (unit * 13).toInt().coerceAtLeast(2),
                1, TypedValue.COMPLEX_UNIT_PX
            )
        }
        val words = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, if (wide) 0 else pad, if (wide) pad else 0)
            addView(text("Xin chào", 5f, Color.rgb(255, 205, 150)).apply {
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            })
            addView(name, LinearLayout.LayoutParams(MATCH_PARENT, (unit * 19).toInt()))
            addView(text(nextWish(context), 5f, Color.WHITE))
        }

        val lights = image(R.drawable.welcome_lights, ImageView.ScaleType.FIT_END)
        val car = FrameLayout(context).apply {
            addView(image(R.drawable.welcome_car, ImageView.ScaleType.FIT_END))
            addView(lights)
        }

        val row = LinearLayout(context).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            setPadding(0, 0, 0, pad / 2)
            fun half(weight: Float) = if (wide) {
                LinearLayout.LayoutParams(0, MATCH_PARENT, weight)
            } else {
                LinearLayout.LayoutParams(MATCH_PARENT, 0, weight)
            }
            addView(words, half(1f))
            addView(car, half(if (wide) 1.5f else 1f))
        }

        words.alpha = 0f
        words.translationX = -unit * 6
        words.animate().alpha(1f).translationX(0f).setStartDelay(1_300L).setDuration(700L)
        car.alpha = 0f
        car.translationY = unit * 5
        car.animate().alpha(1f).translationY(0f).setDuration(900L)
        // Den nhay mot nhip roi sang han, nhu khi mo khoa xe.
        lights.alpha = 0f
        lights.animate().alpha(1f).setStartDelay(900L).setDuration(140L).withEndAction {
            lights.animate().alpha(.15f).setStartDelay(60L).setDuration(140L).withEndAction {
                lights.animate().alpha(1f).setStartDelay(0L).setDuration(500L)
            }
        }

        return FrameLayout(context).apply {
            addView(
                image(R.drawable.welcome_bg, ImageView.ScaleType.CENTER_CROP),
                FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            )
            addView(row, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            setOnClickListener { close() }
        }
    }
}
