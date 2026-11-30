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

        // Title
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

        // Center stack: launch button and loading state share the same spot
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

        // Telegram icon, bottom centre
        val tg = TelegramIcon(this).apply {
            isClickable = true
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TG_URL)))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Не удалось открыть Telegram", Toast.LENGTH_SHORT).show()
                }
            }
        }
        root.addView(tg, FrameLayout.LayoutParams(dpi(40f), dpi(40f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            setMargins(0, 0, 0, dpi(24f))
        })

        // Intro: fade + settle