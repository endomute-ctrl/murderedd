package dev.murdered.client

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val CH_ID = "murdered_overlay"
private const val PING_HOST = "1.1.1.1"
private val GRAY = Color.parseColor("#8E8E96")
private val DIM = Color.parseColor("#9A9AA3")

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadScheduledExecutor()

    @Volatile private var running = false
    @Volatile private var pingMs = -1
    private var fps = 0
    private var frames = 0
    private var fpsStart = 0L

    private var hud: TextView? = null
    private var bubble: MBubble? = null
    private var menu: View? = null
    private var hudEnabled = true

    // Visual module toggles: placeholders, not wired to anything yet
    private val visualState = linkedMapOf(
        "Animations" to true,
        "Armor Color" to false,
        "Atmosphere" to false,
        "Block Overlay" to false,
        "Crosshair" to true,
        "Custom Hand" to false,
        "Body Glow" to false,
        "Arrow Nametag" to false
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_STICKY
        running = true
        addHud()
        addBubble()
        Choreographer.getInstance().postFrameCallback(frameCb)
        io.scheduleAtFixedRate({ pingTick() }, 0, 2, TimeUnit.SECONDS)
        main.post(hudTick)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCb)
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
        listOf<View?>(hud, bubble, menu).forEach { v ->
            v?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        }
        hud = null; bubble = null; menu = null
        super.onDestroy()
    }

    private fun dp(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun dpi(v: Float): Int = dp(v).toInt()

    private fun overlayParams(w: Int, h: Int, flags: Int, grav: Int) =
        WindowManager.LayoutParams(
            w, h,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = grav }

    private fun startAsForeground() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CH_ID, "Murdered overlay", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif: Notification = Notification.Builder(this, CH_ID)
            .setContentTitle("Murdered Client")
            .setContentText("Оверлей активен")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notif)
        }
    }

    // ---------- Data sources ----------

    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (fpsStart == 0L) fpsStart = frameTimeNanos
            frames++
            if (frameTimeNanos - fpsStart >= 1_000_000_000L) {
                fps = frames
                frames = 0
                fpsStart = frameTimeNanos
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun pingTick() {
        pingMs = try {
            val t0 = System.nanoTime()
            Socket().use { it.connect(InetSocketAddress(PING_HOST, 443), 2000) }
            ((System.nanoTime() - t0) / 1_000_000).toInt()
        } catch (_: Exception) {
            -1
        }
    }

    private val hudTick = object : Runnable {
        override fun run() {
            if (!running) return
            val fpsText = if (fps > 0) fps.toString() else "--"
            val pingText = if (pingMs >= 0) "$pingMs ms" else "-- ms"
            hud?.text = "murderedvisual  |  $fpsText FPS  |  $pingText"
            main.postDelayed(this, 500)
        }
    }

    // ---------- HUD ----------

    private fun addHud() {
        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.04f
            setPadding(dpi(12f), dpi(6f), dpi(12f), dpi(6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12f)
                setColor(Color.argb(150, 0, 0, 0))
            }
        }
        val lp = overlayParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { y = dpi(8f) }
        hud = tv
        wm.addView(tv, lp)
    }

    // ---------- Floating M bubble ----------

    private fun addBubble() {
        val b = MBubble(this)
        val lp = overlayParams(
            dpi(56f), dpi(56f),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            Gravity.TOP or Gravity.START
        ).apply { x = dpi(12f); y = dpi(180f) }

        b.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x; startY = lp.y
                        touchX = e.rawX; touchY = e.rawY
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - touchX
                        val dy = e.rawY - touchY
                        if (abs(dx) > dp(6f) || abs(dy) > dp(6f)) moved = true
                        if (moved) {
                            lp.x = startX + dx.toInt()
                            lp.y = startY + dy.toInt()
                            wm.updateViewLayout(v, lp)
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) openMenu()
                }
                return true
            }
        })
        bubble = b
        wm.addView(b, lp)
    }

    // ---------- Menu ----------

    private fun openMenu() {
        if (menu != null) return
        bubble?.visibility = View.GONE
        val root = buildMenu()
        val lp = overlayParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_BLUR_BEHIND or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            Gravity.CENTER
        ).apply {
            dimAmount = 0.25f
            if (Build.VERSION.SDK_INT >= 31) blurBehindRadius = 45
        }
        menu = root
        wm.addView(root, lp)
    }

    private fun closeMenu() {
        menu?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        menu = null
        bubble?.visibility = View.VISIBLE
    }

    private fun buildMenu(): View {
        val root = FrameLayout(this)
        root.setOnClickListener { closeMenu() }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(18f), dpi(16f), dpi(18f), dpi(16f))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#000000"), Color.parseColor("#2A2A2E"), Color.parseColor("#4A4A52"))
            ).apply {
                cornerRadius = dp(22f)
                setStroke(dpi(1f), Color.argb(60, 255, 255, 255))
            }
            isClickable = true
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@OverlayService).apply {
                text = "Murdered Client"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                letterSpacing = 0.08f
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@OverlayService).apply {
                text = "×"
                setTextColor(GRAY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setPadding(dpi(8f), 0, 0, 0)
                setOnClickListener { closeMenu() }
            })
        }

        val tabNames = listOf("Visual", "Utilities", "HUD")
        val tabViews = ArrayList<TextView>()
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(14f)
                setColor(Color.argb(60, 0, 0, 0))
            }
            setPadding(dpi(4f), dpi(4f), dpi(4f), dpi(4f))
        }
        val body = FrameLayout(this)

        fun showTab(i: Int) {
            tabViews.forEachIndexed { k, tv ->
                val on = k == i
                tv.setTextColor(if (on) Color.BLACK else GRAY)
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(10f)
                    setColor(if (on) Color.WHITE else Color.TRANSPARENT)
                }
            }
            body.removeAllViews()
            val content = when (i) {
                0 -> visualList()
                1 -> utilitiesList()
                else -> hudList()
            }
            body.addView(content, FrameLayout.LayoutParams(-1, dpi(230f)))
        }

        tabNames.forEachIndexed { i, name ->
            val tv = TextView(this).apply {
                text = name
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(0, dpi(9f), 0, dpi(9f))
                setOnClickListener { showTab(i) }
            }
            tabViews += tv
            tabRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        card.addView(header)
        card.addView(tabRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(14f) })
        card.addView(body, LinearLayout.LayoutParams(-1, dpi(230f)).apply { topMargin = dpi(10f) })

        root.addView(card, FrameLayout.LayoutParams(dp(330f).toInt(), -2, Gravity.CENTER))
        showTab(0)
        return root
    }

    // ---------- Tab content ----------

    private fun page(build: LinearLayout.() -> Unit): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dpi(4f), 0, dpi(4f))
        }
        col.build()
        return ScrollView(this).apply { addView(col) }
    }

    private fun visualList(): View = page {
        visualState.forEach { (name, on) ->
            addView(row(name, on) { visualState[name] = it })
        }
    }

    private fun utilitiesList(): View = page {
        listOf("Coordinates", "Auto Sprint", "Fullbright").forEach { name ->
            addView(row(name, false) {})
        }
    }

    private fun hudList(): View = page {
        addView(row("Показывать HUD", hudEnabled) { on ->
            hudEnabled = on
            hud?.visibility = if (on) View.VISIBLE else View.INVISIBLE
        })
        addView(TextView(this@OverlayService).apply {
            text = "Выключить оверлей"
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = GradientDrawable().apply {
                cornerRadius = dp(50f)
                setColor(Color.WHITE)
            }
            setOnClickListener { this@OverlayService.stopSelf() }
        }, LinearLayout.LayoutParams(-1, dpi(44f)).apply { topMargin = dpi(18f) })
    }

    private fun row(name: String, on: Boolean, onChange: (Boolean) -> Unit): View {
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(4f), dpi(10f), dpi(4f), dpi(10f))
        }
        line.addView(TextView(this).apply {
            text = name
            setTextColor(if (on) Color.WHITE else DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(TextView(this).apply {
            text = "···"
            setTextColor(GRAY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, 0, dpi(14f), 0)
        })
        line.addView(ToggleView(this, on, onChange), LinearLayout.LayoutParams(dpi(44f), dpi(24f)))
        return line
    }
}

/** Black/white pill toggle. Track white when on, grey when off. */
private class ToggleView(c: Context, var on: Boolean, private val onChange: (Boolean) -> Unit) : View(c) {
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isClickable = true
        setOnClickListener {
            on = !on
            onChange(on)
            invalidate()
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2f
        trackPaint.color = if (on) Color.WHITE else Color.parseColor("#3A3A42")
        c.drawRoundRect(RectF(0f, 0f, w, h), r, r, trackPaint)
        val kx = if (on) w - r else r
        knobPaint.color = if (on) Color.BLACK else Color.parseColor("#9A9AA3")
        c.drawCircle(kx, h / 2f, r - h * 0.12f, knobPaint)
    }
}

/** Round black bubble with a white grey-gradient "M" drawn from the logo shape. */
private class MBubble(c: Context) : View(c) {
    private val pts = floatArrayOf(
        288f, 560f, 365f, 560f, 533f, 755f, 700f, 560f, 777f, 560f,
        777f, 908f, 697f, 908f, 697f, 675f, 533f, 866f, 369f, 675f,
        369f, 908f, 288f, 908f
    )
    private val path = Path()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val mPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val s = minOf(w * 0.5f / 489f, h * 0.5f / 348f)
        val ox = w / 2f - 489f * s / 2f
        val oy = h / 2f - 348f * s / 2f
        path.reset()
        var i = 0
        while (i < pts.size) {
            val x = ox + (pts[i] - 288f) * s
            val y = oy + (pts[i + 1] - 560f) * s
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            i += 2
        }
        path.close()
        mPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            Color.WHITE, Color.parseColor("#9CA3AF"), Shader.TileMode.CLAMP
        )
        ringPaint.strokeWidth = resources.displayMetrics.density * 1.5f
        ringPaint.color = Color.argb(90, 255, 255, 255)
    }

    override fun onDraw(c: Canvas) {
        val r = width / 2f
        bgPaint.shader = RadialGradient(
            r, r, r,
            intArrayOf(Color.parseColor("#1A1A1F"), Color.parseColor("#000000")),
            null, Shader.TileMode.CLAMP
        )
        c.drawCircle(r, r, r - 2f, bgPaint)
        c.drawCircle(r, r, r - 2f, ringPaint)
        c.drawPath(path, mPaint)
    }
}