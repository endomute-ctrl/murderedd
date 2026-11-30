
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
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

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
            letter