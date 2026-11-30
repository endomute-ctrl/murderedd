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
private const val K_AUTOHIDE = "autohide"
private const val K_AWAKE = "awake"
private const val K_HUD = "hud"
private const val K_FPS = "fps"
private const val K_PING = "ping"

// Menu accent colour. Replace with the colour you choose.
private val ACCENT = Color.WHITE
private val GRAY = Color.parseColor("#8E8E96")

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

    private val state = ConcurrentHashMap<String, Boolean>(