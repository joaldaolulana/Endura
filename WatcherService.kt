package com.dataguard.app

import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.net.TrafficStats
import android.os.*
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Tracks the balance you enter minus mobile data used since then. Counts ALL mobile data on the phone. */
object Usage {
    private fun p(c: Context) = c.getSharedPreferences("p", Context.MODE_PRIVATE)
    private fun cur() = TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes()

    private val dayFmt = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)

    /** Adds mobile data used since the last check to today's total; closes out yesterday when the date changes. */
    private fun roll(s: android.content.SharedPreferences, delta: Long, smart: Boolean) {
        val k = dayFmt.format(java.util.Date())
        var db = s.getLong("db", 0); var ds = s.getLong("ds", 0)
        val dk = s.getString("dk", k)!!
        val e = s.edit()
        if (dk != k) {
            val h = (s.getString("hist", "")!!.split(";").filter { it.isNotBlank() } +
                "$dk:$db:${if (db > 0) ds * 100 / db else 0}").takeLast(14).joinToString(";")
            e.putString("hist", h); db = 0; ds = 0
        }
        db += delta; if (smart) ds += delta
        e.putString("dk", k).putLong("db", db).putLong("ds", ds).apply()
    }

    fun todayBytes(c: Context) = p(c).getLong("db", 0)

    /** Average daily use over the last 3 finished days, or today's use scaled up to a full day. */
    private fun paceBytes(c: Context): Long {
        val s = p(c)
        val done = s.getString("hist", "")!!.split(";").mapNotNull { it.split(":").getOrNull(1)?.toLongOrNull() }
            .filter { it > 0 }.takeLast(3)
        if (done.isNotEmpty()) return done.sum() / done.size
        val cal = java.util.Calendar.getInstance()
        val frac = ((cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)) / 1440f).coerceAtLeast(0.2f)
        return (s.getLong("db", 0) / frac).toLong()
    }

    /** Days your balance should last at your recent pace, or null if there is not enough data yet. */
    fun daysLeft(c: Context): Float? {
        val left = remaining(c); val pace = paceBytes(c)
        return if (left < 0 || pace < 20_000_000L) null else left * 1e9f / pace
    }

    fun setBalance(c: Context, gb: Float) =
        p(c).edit().putFloat("bal", gb).putFloat("total", gb).putLong("base", cur()).putLong("seen", cur()).apply()

    fun remaining(c: Context): Float {
        val s = p(c); val now = cur()
        var bal = s.getFloat("bal", -1f); if (bal < 0) return -1f
        var base = s.getLong("base", 0); val seen = s.getLong("seen", 0)
        if (now < seen) { // phone restarted: counter reset
            bal = (bal - (seen - base) / 1e9f).coerceAtLeast(0f); base = 0
            s.edit().putFloat("bal", bal).putLong("base", 0).apply()
        }
        roll(s, if (now >= seen) now - seen else now, s.getBoolean("smart", false))
        s.edit().putLong("seen", now).apply()
        return (bal - (now - base) / 1e9f).coerceAtLeast(0f)
    }
}

class WatcherService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var last = ""
    private var box: View? = null

    // package -> (name, rough MB per hour, note). These are estimates; edit freely.
    private val heavy = mapOf(
        "com.google.android.youtube" to Triple("YouTube", 700, "720p video"),
        "com.zhiliaoapp.musically" to Triple("TikTok", 600, "typical use"),
        "com.ss.android.ugc.trill" to Triple("TikTok", 600, "typical use"),
        "com.instagram.android" to Triple("Instagram", 450, "reels and videos"),
        "com.facebook.katana" to Triple("Facebook", 450, "with video autoplay"),
        "com.netflix.mediaclient" to Triple("Netflix", 1000, "standard quality"),
        "com.android.vending" to Triple("Play Store", 0, "")
    )

    private val tick = object : Runnable { override fun run() { check(); h.postDelayed(this, 2000) } }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("g", "Endura", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "g").setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Endura is making your data last").build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        h.removeCallbacks(tick); h.post(tick)
        return START_STICKY
    }

    private fun check() {
        Usage.remaining(this)
        val um = getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val ev = um.queryEvents(now - 4000, now); val e = UsageEvents.Event(); var pkg: String? = null
        while (ev.hasNextEvent()) { ev.getNextEvent(e); if (e.eventType == 1) pkg = e.packageName } // 1 = app moved to foreground
        if (pkg == null || pkg == last || pkg == "com.android.systemui") return
        last = pkg
        if (getSharedPreferences("p", MODE_PRIVATE).getBoolean("smart", false))
            startService(Intent(this, BlockerVpnService::class.java).setAction("FG").putExtra("pkg", pkg))
        val a = heavy[pkg] ?: return
        if (!Settings.canDrawOverlays(this)) return
        val left = Usage.remaining(this)
        val gbh = a.second / 1000f
        val msg = when {
            left < 0 -> "Set your data balance in Endura first."
            a.second == 0 -> "Downloads and updates here can be large.\nYou have %.2f GB. Check the size on the app page before you tap Install.".format(left)
            else -> "${a.first} uses about %.2f GB per hour (${a.third}).\nYou have %.2f GB now.\nAfter 30 min: %.2f GB left\nAfter 1 hour: %.2f GB left"
                .format(gbh, left, (left - gbh / 2).coerceAtLeast(0f), (left - gbh).coerceAtLeast(0f))
        }
        show(msg)
    }

    private fun show(msg: String) {
        dismiss()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val lines = msg.split("\n")
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), dp(16))
            background = android.graphics.drawable.LayerDrawable(arrayOf(
                GradientDrawable().apply { setColor(0xF21A1029.toInt()); cornerRadius = dp(22).toFloat(); setStroke(dp(1), 0x66D9A7FF) },
                PatternDrawable(1, dp(24).toFloat(), dp(22).toFloat(), 40)))
            setPadding(dp(22), dp(18), dp(22), dp(16))
            addView(TextView(context).apply {
                text = lines.first(); setTextColor(0xFFD9A7FF.toInt()); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            })
            lines.drop(1).forEach { l ->
                addView(TextView(context).apply { text = l; setTextColor(0xFFF6EEFF.toInt()); textSize = 15f; setPadding(0, dp(6), 0, 0) })
            }
            addView(Button(context).apply {
                text = "Got it"; isAllCaps = false; setTextColor(0xFF0E0716.toInt()); typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply { setColor(0xFFD9A7FF.toInt()); cornerRadius = dp(24).toFloat() }
                stateListAnimator = null; setOnClickListener { dismiss() }
            }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(14) })
        }
        val v = FrameLayout(this).apply { setPadding(dp(14), 0, dp(14), 0); addView(card) }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP; y = dp(48) }
        getSystemService(WindowManager::class.java).addView(v, lp)
        box = v
        h.postDelayed({ dismiss() }, 10000)
    }

    private fun dismiss() {
        box?.let { try { getSystemService(WindowManager::class.java).removeView(it) } catch (_: Exception) {} }
        box = null
    }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); dismiss(); super.onDestroy() }
}
