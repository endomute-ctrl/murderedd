package dev.murdered.client

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.util.TypedValue
import android.view.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val CH_ID = "murdered_overlay"
private const val PING_HOST = "1.1.1.1"
private const val MC_PACKAGE = "com.mojang.minecraftpe"

private const val K_CROSS = "crosshair"
private const val K_VIG = "vignette"
private const val K_BRIGHT = "fullbright"
private const val K_AUTOHIDE = "autohide"
private const val K_AWAKE = "awake"
private const val K_HUD = "hud"
private const val K_FPS = "fps"
private const val K_PING = "ping"

// Menu colours
private val ACCENT = Color.parseColor("#1E3A8A")
private val TRACK_OFF = Color.parseColor("#2A2A30")
private val GRAY = Color.parseColor("#8E8E96")
private val CARD_TOP = Color.parseColor("#050608")
private val CARD_BOTTOM = Color.parseColor("#0B1630")

private fun heavy(): Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
private fun bold(): Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadScheduledExecutor()

    @Volatile private var pingMs = -1
    private var fps = 0
    private var frames = 0
    private var fpsStart = 0L
    private var fpsRunning = false
    private var lastFg: String? = null
    private var gameActive = true
    private var started = false

    private var hud: TextView? = null
    private var bubble: MBubble? = null
    private var menu: View? = null
    private var crosshair: CrosshairView? = null
    private var vignette: VignetteView? = null
    private var bright: BrightView? = null

    private val state = ConcurrentHashMap<String, Boolean>(
        mapOf(
            K_CROSS to false, K_VIG to false, K_BRIGHT to false,
            K_AUTOHIDE to true, K_AWAKE to false,
            K_HUD to true, K_FPS to true, K_PING to true
        )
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
        if (!started) {
            started = true
            addHud()
            addCrosshair()
            addVignette()
            addBright()
            addBubble()
            io.scheduleAtFixedRate({ ioTick() }, 0, 1, TimeUnit.SECONDS)
            io.scheduleAtFixedRate({ pingOnce() }, 0, 5, TimeUnit.SECONDS)
            main.post(hudTick)
            refresh()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        started = false
        setFpsCounting(false)
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
        removeMenuView()
        listOf<View?>(hud, bubble, crosshair, vignette, bright).forEach { v ->
            v?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        }
        hud = null; bubble = null; crosshair = null; vignette = null; bright = null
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

    // ---------- Foreground detection ----------

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun updateForeground() {
        if (!hasUsageAccess()) return
        try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val from = if (lastFg == null) now - 86_400_000L else now - 3_000L
            val events = usm.queryEvents(from, now)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) lastFg = e.packageName
            }
        } catch (_: Exception) {}
    }

    private fun computeGameActive(): Boolean {
        if (state[K_AUTOHIDE] != true || !hasUsageAccess()) return true
        val fg = lastFg ?: return true
        return fg == MC_PACKAGE || fg == packageName
    }

    private fun ioTick() {
        updateForeground()
        val active = computeGameActive()
        main.post {
            if (active != gameActive) {
                gameActive = active
                refresh()
            }
        }
    }

    // ---------- Data ----------

    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!fpsRunning) return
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

    private fun setFpsCounting(on: Boolean) {
        if (on == fpsRunning) return
        fpsRunning = on
        if (on) {
            fpsStart = 0L
            frames = 0
            Choreographer.getInstance().postFrameCallback(frameCb)
        } else {
            Choreographer.getInstance().removeFrameCallback(frameCb)
            fps = 0
        }
    }

    private fun pingOnce() {
        if (state[K_PING] != true) return
        pingMs = try {
            val t0 = System.nanoTime()
            Socket().use { it.connect(InetSocketAddress(PING_HOST, 443), 2000) }
            ((System.nanoTime() - t0) / 1_000_000).toInt()
        } catch (_: Exception) {
            -1
        }
    }

    private fun updateHudText() {
        val tv = hud ?: return
        val fpsText = if (state[K_FPS] == true) "${if (fps > 0) fps.toString() else "--"} fps" else null
        val pingText = if (state[K_PING] == true) "${if (pingMs >= 0) pingMs.toString() else "--"} ms" else null
        tv.text = listOfNotNull("murderedclient", fpsText, pingText).joinToString("  |  ")
    }

    private val hudTick = object : Runnable {
        override fun run() {
            updateHudText()
            main.postDelayed(this, 1000)
        }
    }

    // ---------- Views ----------

    private fun refresh() {
        if (!gameActive) removeMenuView()
        val menuOpen = menu != null
        hud?.visibility = if (gameActive && state[K_HUD] == true) View.VISIBLE else View.GONE
        bubble?.visibility = if (gameActive && !menuOpen) View.VISIBLE else View.GONE
        crosshair?.visibility = if (gameActive && state[K_CROSS] == true) View.VISIBLE else View.GONE
        vignette?.visibility = if (gameActive && state[K_VIG] == true) View.VISIBLE else View.GONE
        bright?.visibility = if (gameActive && state[K_BRIGHT] == true) View.VISIBLE else View.GONE
        val awake = state[K_AWAKE] == true
        hud?.keepScreenOn = awake
        bubble?.keepScreenOn = awake
        setFpsCounting(gameActive && state[K_HUD] == true && state[K_FPS] == true)
        updateHudText()
    }

    private fun addHud() {
        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = heavy()
            letterSpacing = 0.04f
            setPadding(dpi(12f), dpi(6f), dpi(12f), dpi(6f))
            background = GradientDrawable().apply {
                cornerRadius = dp(12f)
                setColor(Color.argb(160, 0, 0, 0))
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

    private fun addCrosshair() {
        val v = CrosshairView(this).apply { visibility = View.GONE }
        val lp = overlayParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            Gravity.CENTER
        )
        crosshair = v
        wm.addView(v, lp)
    }

    private fun addVignette() {
        val v = VignetteView(this).apply { visibility = View.GONE }
        val lp = overlayParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            Gravity.CENTER
        )
        vignette = v
        wm.addView(v, lp)
    }

    private fun addBright() {
        val v = BrightView(this).apply { visibility = View.GONE }
        val lp = overlayParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            Gravity.CENTER
        )
        bright = v
        wm.addView(v, lp)
    }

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
        if (menu != null || !gameActive) return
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
            dimAmount = 0.45f
            if (Build.VERSION.SDK_INT >= 31) blurBehindRadius = 40
        }
        menu = root
        wm.addView(root, lp)
        refresh()
    }

    private fun removeMenuView() {
        menu?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        menu = null
    }

    private fun closeMenu() {
        removeMenuView()
        refresh()
    }

    private fun buildMenu(): View {
        val root = FrameLayout(this)
        root.setOnClickListener { closeMenu() }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(22f), dpi(20f), dpi(22f), dpi(20f))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(CARD_TOP, CARD_BOTTOM)
            ).apply {
                cornerRadius = dp(32f)
                setStroke(dpi(1f), Color.argb(40, 255, 255, 255))
            }
            isClickable = true
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@OverlayService).apply {
                text = "Murdered Client"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                typeface = heavy()
                letterSpacing = 0.02f
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@OverlayService).apply {
                text = "×"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                setPadding(dpi(8f), 0, 0, 0)
                setOnClickListener { closeMenu() }
            })
        }

        val tabNames = listOf("Visual", "Utilities", "HUD")
        val tabViews = ArrayList<TextView>()
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(18f)
                setColor(Color.parseColor("#000000"))
            }
            setPadding(dpi(4f), dpi(4f), dpi(4f), dpi(4f))
        }
        val body = FrameLayout(this)

        fun showTab(i: Int) {
            tabViews.forEachIndexed { k, tv ->
                val on = k == i
                tv.setTextColor(if (on) Color.WHITE else GRAY)
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(14f)
                    setColor(if (on) ACCENT else Color.TRANSPARENT)
                }
            }
            body.removeAllViews()
            val content = when (i) {
                0 -> visualPage()
                1 -> utilitiesPage()
                else -> hudPage()
            }
            body.addView(content, FrameLayout.LayoutParams(-1, -1))
        }

        tabNames.forEachIndexed { i, name ->
            val tv = TextView(this).apply {
                text = name
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = heavy()
                setPadding(0, dpi(11f), 0, dpi(11f))
                setOnClickListener { showTab(i) }
            }
            tabViews += tv
            tabRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        card.addView(header)
        card.addView(tabRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(18f) })
        card.addView(body, LinearLayout.LayoutParams(-1, dpi(300f)).apply { topMargin = dpi(14f) })

        root.addView(card, FrameLayout.LayoutParams(dp(360f).toInt(), -2, Gravity.CENTER))
        showTab(0)
        return root
    }

    // ---------- Tab pages ----------

    private fun page(build: LinearLayout.() -> Unit): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dpi(4f), 0, dpi(4f))
        }
        col.build()
        return ScrollView(this).apply { addView(col) }
    }

    private fun visualPage(): View = page {
        addView(row("Fullbright", K_BRIGHT))
        addView(row("Crosshair", K_CROSS))
        addView(row("Vignette", K_VIG))
    }

    private fun utilitiesPage(): View = page {
        addView(row("Auto-hide outside game", K_AUTOHIDE) { on ->
            if (on && !hasUsageAccess()) {
                Toast.makeText(
                    this@OverlayService,
                    "Разреши «Доступ к использованию» для Murdered Client",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        })
        addView(row("Keep screen awake", K_AWAKE))
    }

    private fun hudPage(): View = page {
        addView(row("Show HUD", K_HUD))
        addView(row("FPS", K_FPS))
        addView(row("Ping", K_PING))
        addView(TextView(this@OverlayService).apply {
            text = "Disable overlay"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = heavy()
            background = GradientDrawable().apply {
                cornerRadius = dp(50f)
                setColor(ACCENT)
            }
            setOnClickListener { stopSelf() }
        }, LinearLayout.LayoutParams(-1, dpi(48f)).apply { topMargin = dpi(20f) })
    }

    private fun row(label: String, key: String, after: (Boolean) -> Unit = {}): View {
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(4f), dpi(13f), dpi(4f), dpi(13f))
        }
        line.addView(TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = bold()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(TextView(this).apply {
            text = "···"
            setTextColor(GRAY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, 0, dpi(16f), 0)
        })
        line.addView(ToggleView(this, state[key] == true) { on ->
            state[key] = on
            after(on)
            refresh()
        }, LinearLayout.LayoutParams(dpi(46f), dpi(26f)))
        return line
    }
}

/** Navy pill toggle: navy track when on, dark grey when off, white knob. */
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
        trackPaint.color = if (on) ACCENT else TRACK_OFF
        c.drawRoundRect(RectF(0f, 0f, w, h), r, r, trackPaint)
        val kx = if (on) w - r else r
        knobPaint.color = Color.WHITE
        c.drawCircle(kx, h / 2f, r - h * 0.12f, knobPaint)
    }
}

/** Small white crosshair drawn at the screen centre. */
private class CrosshairView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val gap = 4f * d
        val len = 9f * d
        val th = 1.5f * d
        c.drawRect(cx - th / 2, cy - gap - len, cx + th / 2, cy - gap, p)
        c.drawRect(cx - th / 2, cy + gap, cx + th / 2, cy + gap + len, p)
        c.drawRect(cx - gap - len, cy - th / 2, cx - gap, cy + th / 2, p)
        c.drawRect(cx + gap, cy - th / 2, cx + gap + len, cy + th / 2, p)
    }
}

/** Dark edges around the screen. Transparent in the centre. */
private class VignetteView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.shader = RadialGradient(
            w / 2f, h / 2f, maxOf(w, h) * 0.7f,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(170, 0, 0, 0)),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, p)
    }
}

/**
 * Fullbright filter: a single flat screen-blend layer that lifts dark tones.
 * It only redraws when shown, with no blur and no per-frame work.
 */
private class BrightView(c: Context) : View(c) {
    private val p = Paint().apply {
        color = Color.argb(70, 255, 255, 255)
        if (Build.VERSION.SDK_INT >= 29) blendMode = BlendMode.SCREEN
    }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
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