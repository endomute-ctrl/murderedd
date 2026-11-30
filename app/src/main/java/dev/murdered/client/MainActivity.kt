package dev.murdered.client

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.TypedValue
import android.view.*
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val MC_PACKAGE = "com.mojang.minecraftpe"
private const val TARGET_VERSION = "26.50"

class MainActivity : Activity() {
    private var launching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        setContentView(buildUi())
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() { super.onResume(); launching = false }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun dpi(v: Float) = dp(v).toInt()

    private fun installedVersion(): String? = try {
        packageManager.getPackageInfo(MC_PACKAGE, 0).versionName
    } catch (_: Exception) { null }

    private fun buildUi(): View {
        val root = FrameLayout(this)
        root.addView(BackgroundView(this), FrameLayout.LayoutParams(-1, -1))

        // Header: avatar + name
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(10f), dpi(10f), dpi(22f), dpi(10f))
            background = GlassDrawable(dp(40f))
            addView(AvatarView(context), LinearLayout.LayoutParams(dpi(48f), dpi(48f)))
            addView(TextView(context).apply {
                text = "Murdered Client"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = 0.02f
                setPadding(dpi(14f), 0, 0, 0)
            })
        }
        root.addView(header, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            setMargins(dpi(28f), dpi(24f), 0, 0)
        })

        // Version chip
        val inst = installedVersion()
        val ok = inst != null && inst.startsWith(TARGET_VERSION)
        val chipText = when {
            inst == null -> "Minecraft not installed"
            ok -> "Minecraft Bedrock $TARGET_VERSION"
            else -> "Target $TARGET_VERSION · installed $inst"
        }
        val dot = Color.parseColor(if (ok) "#34D399" else "#FBBF24")
        val chip = TextView(this).apply {
            text = chipText
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dpi(34f), dpi(12f), dpi(20f), dpi(12f))
            background = GlassDrawable(dp(30f), dot)
        }
        root.addView(chip, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            setMargins(0, dpi(30f), dpi(28f), 0)
        })

        // Launch button
        val label = TextView(this).apply {
            text = "Launch"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.06f
            setShadowLayer(dp(8f), 0f, 0f, Color.argb(120, 255, 255, 255))
        }
        val button = FrameLayout(this).apply {
            background = GlassDrawable(dp(44f), Color.parseColor("#FF2D55"), strong = true)
            addView(label, FrameLayout.LayoutParams(-1, -1))
            isClickable = true
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(3f)).start()
                }
                false
            }
            setOnClickListener { launchMinecraft() }
        }
        root.addView(button, FrameLayout.LayoutParams(dpi(260f), dpi(88f), Gravity.CENTER))

        // Intro: fade + settle
        listOf(header, chip, button).forEachIndexed { i, v ->
            v.alpha = 0f; v.scaleX = 1.08f; v.scaleY = 1.08f
            v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(150L + i * 110L).setDuration(520).start()
        }
        return root
    }

    private fun launchMinecraft() {
        if (launching) return
        val intent = packageManager.getLaunchIntentForPackage(MC_PACKAGE)
        if (intent == null) {
            Toast.makeText(this, "Minecraft Bedrock is not installed", Toast.LENGTH_SHORT).show()
            return
        }
        launching = true
        window.decorView.postDelayed({
            startActivity(intent)
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }, 180)
    }
}

/** Slow drifting colour orbs; soft-blurred on API 31+. */
class BackgroundView(c: Context) : View(c) {
    private class Orb(val x: Float, val y: Float, val r: Float, val color: Int, val ph: Float)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private val orbs = arrayOf(
        Orb(0.18f, 0.30f, 0.55f, Color.parseColor("#FF2D55"), 0f),
        Orb(0.82f, 0.25f, 0.50f, Color.parseColor("#7C3AED"), 2.1f),
        Orb(0.55f, 0.85f, 0.60f, Color.parseColor("#0EA5E9"), 4.2f),
        Orb(0.40f, 0.55f, 0.30f, Color.parseColor("#F472B6"), 5.5f),
    )
    private val anim = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 26000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    init {
        if (android.os.Build.VERSION.SDK_INT >= 31)
            setRenderEffect(RenderEffect.createBlurEffect(70f, 70f, Shader.TileMode.CLAMP))
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.parseColor("#07050C"))
        val m = max(width, height).toFloat()
        for (o in orbs) {
            val cx = width * (o.x + 0.12f * sin(t + o.ph))
            val cy = height * (o.y + 0.15f * cos(t + o.ph * 1.3f))
            val r = m * o.r
            val rgb = o.color and 0xFFFFFF
            p.shader = RadialGradient(cx, cy, r, intArrayOf(rgb or (0xB8 shl 24), rgb), null, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, p)
        }
    }
}

/** Liquid-glass surface: translucent gradient fill, top specular, tinted rim light. */
class GlassDrawable(private val radius: Float, private val tint: Int = Color.WHITE, private val strong: Boolean = false) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tintFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spec = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val r = RectF()

    override fun onBoundsChange(b: Rect) {
        r.set(b); r.inset(2f, 2f)
        val w = if (strong) 1.35f else 1f
        fun a(v: Int) = (v * w).toInt().coerceAtMost(255)
        fill.shader = LinearGradient(0f, r.top, 0f, r.bottom,
            Color.argb(a(64), 255, 255, 255), Color.argb(a(20), 255, 255, 255), Shader.TileMode.CLAMP)
        val t = tint and 0xFFFFFF
        tintFill.shader = LinearGradient(0f, r.top, 0f, r.bottom,
            t or ((if (strong) 0x70 else 0x28) shl 24), t or ((if (strong) 0x30 else 0x0C) shl 24), Shader.TileMode.CLAMP)
        spec.shader = LinearGradient(0f, r.top, 0f, r.top + r.height() * 0.55f,
            Color.argb(110, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        rim.strokeWidth = 2.5f
        rim.shader = LinearGradient(r.left, r.top, r.right, r.bottom,
            intArrayOf(Color.argb(230, 255, 255, 255), Color.argb(25, 255, 255, 255), Color.argb(140, 255, 255, 255)),
            null, Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        c.drawRoundRect(r, radius, radius, fill)
        c.drawRoundRect(r, radius, radius, tintFill)
        c.save()
        c.clipRect(r.left, r.top, r.right, r.top + r.height() * 0.5f)
        c.drawRoundRect(r, radius, radius, spec)
        c.restore()
        c.drawRoundRect(r, radius, radius, rim)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Avatar: crimson-violet orb with glass ring and monogram. */
class AvatarView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val rad = minOf(cx, cy) - 2f
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
            Color.parseColor("#FF2D55"), Color.parseColor("#6D28D9"), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rad, p)
        p.shader = RadialGradient(cx - rad * 0.3f, cy - rad * 0.4f, rad,
            Color.argb(150, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rad, p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.argb(200, 255, 255, 255)
        c.drawCircle(cx, cy, rad, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL); p.textSize = rad * 1.15f
        c.drawText("M", cx, cy - (p.descent() + p.ascent()) / 2f, p)
    }
}