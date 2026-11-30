package dev.murdered.client

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.*
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

private const val MC_PACKAGE = "com.mojang.minecraftpe"
private const val TG_URL = "https://t.me/spamblock7"
private const val LOAD_MS = 2800L

class MainActivity : Activity() {
    private var busy = false
    private lateinit var button: TextView
    private lateinit var loadBox: LinearLayout
    private lateinit var percent: TextView
    private lateinit var fill: View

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

    override fun onResume() {
        super.onResume()
        busy = false
        resetUi()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun dpi(v: Float) = dp(v).toInt()

    private fun buildUi(): View {
        val root = FrameLayout(this)
        root.addView(BackgroundView(this), FrameLayout.LayoutParams(-1, -1))

        val title = TextView(this).apply {
            text = "Murdered Client"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = 0.2f
        }
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            setMargins(0, dpi(40f), 0, 0)
        })

        val center = FrameLayout(this)

        button = TextView(this).apply {
            text = "LAUNCH"
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.3f
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(50f)
                setColor(Color.WHITE)
            }
            isClickable = true
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(3f)).start()
                }
                false
            }
            setOnClickListener { launchMinecraft() }
        }
        center.addView(button, FrameLayout.LayoutParams(dpi(260f), dpi(60f), Gravity.CENTER))

        percent = TextView(this).apply {
            text = "0%"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = 0.05f
        }
        val label = TextView(this).apply {
            text = "Загрузка клиента"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            letterSpacing = 0.08f
        }
        fill = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2f)
                setColor(Color.WHITE)
            }
            pivotX = 0f
            scaleX = 0f
        }
        val track = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2f)
                setColor(Color.parseColor("#26FFFFFF"))
            }
            addView(fill, FrameLayout.LayoutParams(-1, -1))
        }
        loadBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            addView(percent, LinearLayout.LayoutParams(-2, -2))
            addView(label, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(4f) })
            addView(track, LinearLayout.LayoutParams(dpi(260f), dpi(4f)).apply { topMargin = dpi(14f) })
        }
        center.addView(loadBox, FrameLayout.LayoutParams(dpi(300f), -2, Gravity.CENTER))

        root.addView(center, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        // Footer: Telegram icon + author, whole row opens the channel
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            addView(TelegramIcon(this@MainActivity), LinearLayout.LayoutParams(dpi(26f), dpi(26f)))
            addView(TextView(this@MainActivity).apply {
                text = "создатель : @spamblock7"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                letterSpacing = 0.03f
                setPadding(dpi(10f), 0, 0, 0)
            })
            setOnClickListener {
                try {
                    this@MainActivity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TG_URL)))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Не удалось открыть Telegram", Toast.LENGTH_SHORT).show()
                }
            }
        }
        root.addView(footer, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            setMargins(0, 0, 0, dpi(24f))
        })

        listOf(title, center, footer).forEachIndexed { i, v ->
            v.alpha = 0f; v.scaleX = 1.06f; v.scaleY = 1.06f
            v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(150L + i * 120L).setDuration(560).start()
        }
        return root
    }

    private fun resetUi() {
        button.visibility = View.VISIBLE
        button.alpha = 1f
        loadBox.visibility = View.GONE
        fill.scaleX = 0f
        percent.text = "0%"
    }

    private fun launchMinecraft() {
        if (busy) return
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Разреши «Отображение поверх других приложений» и нажми LAUNCH снова", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val gameIntent = packageManager.getLaunchIntentForPackage(MC_PACKAGE)
        if (gameIntent == null) {
            Toast.makeText(this, "Minecraft Bedrock не установлен", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true

        button.animate().alpha(0f).setDuration(200).withEndAction {
            button.visibility = View.GONE
            loadBox.alpha = 0f
            loadBox.visibility = View.VISIBLE
            loadBox.animate().alpha(1f).setDuration(200).start()

            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = LOAD_MS
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    val f = it.animatedValue as Float
                    fill.scaleX = f
                    percent.text = "${(f * 100).toInt()}%"
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        window.decorView.postDelayed({
                            this@MainActivity.startForegroundService(Intent(this@MainActivity, OverlayService::class.java))
                            this@MainActivity.startActivity(gameIntent)
                            this@MainActivity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                        }, 300)
                    }
                })
                start()
            }
        }.start()
    }
}

/** Near-black base with soft grey light blooms. */
class BackgroundView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawColor(Color.parseColor("#0A0A0C"))
        val m = maxOf(w, h)
        blob(c, w * 0.22f, h * 0.22f, m * 0.45f, 0x2AFFFFFF)
        blob(c, w * 0.78f, h * 0.18f, m * 0.40f, 0x14FFFFFF)
        blob(c, w * 0.55f, h * 0.85f, m * 0.50f, 0x22FFFFFF)
        blob(c, w * 0.10f, h * 0.90f, m * 0.35f, 0x10FFFFFF)
    }

    private fun blob(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        p.shader = RadialGradient(cx, cy, r, intArrayOf(color, color and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, p)
    }
}

/** Telegram paper-plane icon. */
class TelegramIcon(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val s = width.toFloat()
        p.color = Color.parseColor("#229ED9")
        c.drawCircle(s / 2f, s / 2f, s / 2f, p)
        val plane = Path().apply {
            moveTo(s * 0.22f, s * 0.48f)
            lineTo(s * 0.74f, s * 0.28f)
            lineTo(s * 0.64f, s * 0.74f)
            lineTo(s * 0.48f, s * 0.62f)
            lineTo(s * 0.40f, s * 0.70f)
            lineTo(s * 0.41f, s * 0.56f)
            lineTo(s * 0.66f, s * 0.36f)
            lineTo(s * 0.38f, s * 0.53f)
            close()
        }
        p.color = Color.WHITE
        c.drawPath(plane, p)
    }
}