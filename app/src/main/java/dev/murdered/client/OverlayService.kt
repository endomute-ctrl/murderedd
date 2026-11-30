package dev.murdered.client

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var watermarkView: TextView
    private lateinit var menuOverlay: FrameLayout
    private var isMenuOpen = false

    external fun setViewModelOffset(x: Float, y: Float, z: Float)
    external fun setFullbright(enabled: Boolean)

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createWatermark()
        createMenu()
    }

    private fun createWatermark() {
        watermarkView = TextView(this).apply {
            text = "murderedclient | 60 FPS | 10 ms"
            setTextColor(Color.WHITE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT
            setPadding(40, 15, 40, 15)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#99000000"))
                cornerRadius = 50f
            }
            setOnClickListener { toggleMenu() }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 80
        }

        windowManager.addView(watermarkView, params)
    }

    private fun createMenu() {
        // Фуллскрин фон
        menuOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#E6101010"))
            visibility = View.GONE
        }

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 120, 60, 60)
        }

        // Заголовок меню
        val header = TextView(this).apply {
            text = "Murdered Client"
            setTextColor(Color.WHITE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, 0, 0, 60)
        }
        mainLayout.addView(header)

        // Вкладки
        val tabsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 60)
        }
        
        val tabVisuals = TextView(this).apply {
            text = "Visuals"
            setTextColor(Color.parseColor("#8A2BE2"))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(0, 0, 60, 0)
        }
        val tabHud = TextView(this).apply {
            text = "HUD"
            setTextColor(Color.GRAY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(0, 0, 60, 0)
        }
        val tabUtils = TextView(this).apply {
            text = "Utilities"
            setTextColor(Color.GRAY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
        }
        tabsLayout.addView(tabVisuals)
        tabsLayout.addView(tabHud)
        tabsLayout.addView(tabUtils)
        mainLayout.addView(tabsLayout)

        // Контент (Модули)
        val modulesLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // View Model
        val btnViewModel = Button(this).apply {
            text = "View Model"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E1E1E"))
                cornerRadius = 30f
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(0, 0, 0, 20)
            layoutParams = params
            setOnClickListener { setViewModelOffset(0.1f, -0.2f, 0.0f) }
        }
        modulesLayout.addView(btnViewModel)

        // Fullbright
        val btnFullbright = Button(this).apply {
            text = "Fullbright"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E1E1E"))
                cornerRadius = 30f
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(0, 0, 0, 20)
            layoutParams = params
            setOnClickListener { setFullbright(true) }
        }
        modulesLayout.addView(btnFullbright)

        mainLayout.addView(modulesLayout)
        menuOverlay.addView(mainLayout)

        // Крестик закрытия
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 26f)
            setPadding(60, 60, 60, 60)
            setOnClickListener { toggleMenu() }
        }
        val closeParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
        }
        menuOverlay.addView(closeBtn, closeParams)

        val menuParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(menuOverlay, menuParams)
    }

    private fun toggleMenu() {
        isMenuOpen = !isMenuOpen
        menuOverlay.visibility = if (isMenuOpen) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::watermarkView.isInitialized) windowManager.removeView(watermarkView)
        if (::menuOverlay.isInitialized) windowManager.removeView(menuOverlay)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}