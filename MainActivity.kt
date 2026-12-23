package com.dataguard.app

import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("p", MODE_PRIVATE) }
    private val BG = Color.parseColor("#0E0716")
    private val CARD = Color.parseColor("#1A1029")
    private val LINE = Color.parseColor("#3A2A55")
    private val INK = Color.parseColor("#F6EEFF")
    private val MUTED = Color.parseColor("#BBAACF")
    private val ACCENT = Color.parseColor("#D9A7FF")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        supportActionBar?.hide()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        if (!prefs.contains("notif")) prefs.edit().putStringSet("notif", setOf(
            "com.whatsapp", "com.whatsapp.w4b", "com.google.android.gm", "com.microsoft.office.outlook",
            "com.yahoo.mobile.client.android.mail", "com.samsung.android.email.provider")).apply()
    }

    override fun onResume() {
        super.onResume(); render()
        if (!prefs.getBoolean("guide", false)) { prefs.edit().putBoolean("guide", true).apply(); showGuide() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(r: Int, c: Int, d: Intent?) {
        super.onActivityResult(r, c, d)
        if (r == 7) {
            if (c == RESULT_OK) startService(vpn()) else { prefs.edit().putBoolean("smart", false).apply(); render() }
        }
    }

    private fun vpn() = Intent(this, BlockerVpnService::class.java)
    private fun watcher() = Intent(this, WatcherService::class.java)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---------- small style helpers ----------
    private fun bg(color: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat(); if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false, serif: Boolean = false) =
        TextView(this).apply {
            text = t; textSize = size; setTextColor(color)
            typeface = if (serif) Typeface.SERIF else if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun card(parent: LinearLayout): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = glass(22)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        parent.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        return c
    }

    private fun goldBtn(t: String, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setTextColor(BG); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        background = bg(ACCENT, 24); stateListAnimator = null; setPadding(dp(22), 0, dp(22), 0)
        setOnClickListener { f() }
    }

    private fun chip(t: String, filled: Boolean) = tv(t, 13f, if (filled) BG else ACCENT, true).apply {
        background = if (filled) bg(ACCENT, 14) else bg(Color.TRANSPARENT, 14, ACCENT)
        setPadding(dp(14), dp(6), dp(14), dp(6))
    }

    private fun sw(on: Boolean, f: (Boolean) -> Unit) = Switch(this).apply {
        isChecked = on
        val st = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(st, intArrayOf(ACCENT, MUTED))
        trackTintList = ColorStateList(st, intArrayOf(0x66D9A7FF, 0x44BBAACF))
        setOnCheckedChangeListener { _, v -> f(v) }
    }

    private fun row(parent: LinearLayout, title: String, sub: String, trailing: View, click: (() -> Unit)? = null) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(62)
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(tv(title, 16f, INK)); addView(tv(sub, 13f, MUTED))
            }
            addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(12) })
            addView(trailing)
            if (click != null) { isClickable = true; setOnClickListener { click() } }
        }
        parent.addView(r)
    }

    private fun divider(parent: LinearLayout) {
        parent.addView(View(this).apply { setBackgroundColor(LINE) }, LinearLayout.LayoutParams(-1, dp(1)))
    }

    private fun showGold(b: AlertDialog.Builder) {
        val d = b.create(); d.show()
        d.window?.setBackgroundDrawable(glass(24, 0xF21A1029.toInt()))
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)
            .forEach { d.getButton(it)?.setTextColor(ACCENT) }
    }

    private fun dialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    /** Glass card: translucent fill with a soft glowing orchid edge. */
    private fun glass(r: Int, fill: Int = 0x14FFFFFF, pattern: Drawable? = null): LayerDrawable {
        fun ring(w: Int, a: Int, rad: Int) = GradientDrawable().apply {
            setColor(Color.TRANSPARENT); cornerRadius = dp(rad).toFloat(); setStroke(dp(w), a)
        }
        val core = GradientDrawable().apply {
            setColor(fill); cornerRadius = dp(r).toFloat(); setStroke(dp(1), 0xCCE9CBFF.toInt())
        }
        val layers = mutableListOf<Drawable>(ring(6, 0x1AD9A7FF, r + 3), ring(3, 0x38D9A7FF, r + 2), core)
        if (pattern != null) layers.add(pattern)
        return LayerDrawable(layers.toTypedArray()).apply {
            setLayerInset(1, dp(1), dp(1), dp(1), dp(1)); setLayerInset(2, dp(3), dp(3), dp(3), dp(3))
            if (pattern != null) setLayerInset(3, dp(3), dp(3), dp(3), dp(3))
        }
    }

    /** Midnight plum background with soft colour glows and a faint lattice, so the glass has something to sit on. */
    private fun pageBg(): Drawable {
        fun orb(cx: Float, cy: Float, rgb: Int) = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT; setGradientCenter(cx, cy)
            gradientRadius = dp(340).toFloat(); colors = intArrayOf(0x55000000 or rgb, rgb)
        }
        val base = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1D1030.toInt(), 0xFF0C0613.toInt()))
        return LayerDrawable(arrayOf(base, orb(0.95f, 0.04f, 0xB26CFF), orb(0.05f, 0.55f, 0xF2789F),
            orb(0.9f, 0.96f, 0x6C7CFF), PatternDrawable(0, dp(34).toFloat(), 0f, 16)))
    }

    private fun mb(b: Long) = if (b >= 1_000_000_000L) "%.2f GB".format(b / 1e9) else "%d MB".format(b / 1_000_000)

    /** Launcher apps that are neither allowed for notifications or downloads nor Endura itself. */
    private fun heldBack(): Int {
        val all = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.toSet()
        val keep = prefs.getStringSet("notif", emptySet())!! + prefs.getStringSet("dl", emptySet())!! + packageName
        return (all - keep).size
    }

    // ---------- the screen ----------
    private fun render() {
        val left = Usage.remaining(this)
        val total = prefs.getFloat("total", 0f)
        val usageOk = (getSystemService(APP_OPS_SERVICE) as AppOpsManager)
            .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(32), dp(20), dp(36)) }
        setContentView(ScrollView(this).apply {
            background = pageBg()
            isFillViewport = true; addView(root)
        })
        window.statusBarColor = BG; window.navigationBarColor = BG

        root.addView(tv("Endura", 14f, ACCENT, true))
        root.addView(tv("Your data, made to last.", 26f, INK, serif = true).apply { setPadding(0, dp(6), 0, dp(6)) })

        // Hero: data left
        val hero = card(root)
        hero.background = glass(22, pattern = PatternDrawable(1, dp(26).toFloat(), dp(22).toFloat(), 46))
        hero.setPadding(dp(20), dp(16), dp(20), dp(16))
        val days = Usage.daysLeft(this)
        hero.addView(tv("Your data should last about", 14f, MUTED))
        val big = LinearLayout(this).apply { gravity = Gravity.BOTTOM }
        big.addView(tv(if (days == null) "—" else if (days >= 99f) "99+" else "%.1f".format(days), 56f, INK, serif = true))
        big.addView(tv(" days", 18f, MUTED).apply { setPadding(0, 0, 0, dp(12)) })
        hero.addView(big)
        hero.addView(tv(if (days == null) "Use your phone for a few hours and Endura will work out your pace."
            else "at your recent pace", 13f, MUTED))
        hero.addView(tv(if (left < 0) "Set your balance below"
            else "%.2f GB left  ·  %s used today".format(left, mb(Usage.todayBytes(this))), 15f, INK)
            .apply { setPadding(0, dp(14), 0, 0) })
        val frac = if (total > 0f && left >= 0f) (left / total).coerceIn(0f, 1f) else 0f
        val bar = LinearLayout(this).apply {
            background = bg(LINE, 6)
            addView(View(context).apply { background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFFF2B8C6.toInt(), 0xFFD9A7FF.toInt())).apply { cornerRadius = dp(6).toFloat() } }, LinearLayout.LayoutParams(0, dp(6), frac))
            addView(View(context), LinearLayout.LayoutParams(0, dp(6), 1f - frac))
        }
        hero.addView(bar, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(10); bottomMargin = dp(18) })
        val input = EditText(this).apply {
            hint = "New balance in GB"; setHintTextColor(MUTED); setTextColor(INK); textSize = 16f
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            background = bg(0x22FFFFFF, 16, LINE); setPadding(dp(16), 0, dp(16), 0)
        }
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        line.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        line.addView(goldBtn("Update") {
            val g = input.text.toString().toFloatOrNull()
            if (g != null) { Usage.setBalance(this, g); render() }
        }, LinearLayout.LayoutParams(-2, dp(48)).apply { leftMargin = dp(10) })
        hero.addView(line)
        hero.addView(tv(if (prefs.getBoolean("smart", false)) "●  Endura is stretching your data"
            else "○  Switch on Stretch mode to make your data last.", 13f, ACCENT, true)
            .apply { setPadding(0, dp(16), 0, 0) })

        // Smart protection
        val smart = card(root)
        row(smart, "Stretch mode", "Make every gigabyte go further",
            sw(prefs.getBoolean("smart", false)) { on ->
                prefs.edit().putBoolean("smart", on).apply()
                if (on) {
                    startForegroundService(watcher())
                    val i = VpnService.prepare(this)
                    if (i != null) startActivityForResult(i, 7) else startService(vpn())
                } else startService(vpn().setAction("STOP"))
            })

        // Allowed in the background
        val allowed = card(root)
        allowed.addView(tv("Stay connected", 15f, ACCENT, true))
        row(allowed, "Notifications", "Keep your alerts coming",
            chip("${prefs.getStringSet("notif", emptySet())!!.size} apps", false)) {
            chooseApps("notif", "Apps that can get notifications")
        }
        divider(allowed)
        row(allowed, "Downloads", "Let downloads finish",
            chip("${prefs.getStringSet("dl", emptySet())!!.size} apps", false)) {
            chooseApps("dl", "Keep downloading after I leave")
        }
        divider(allowed)
        row(allowed, "Download time limit", "How long they may keep going",
            chip("${prefs.getInt("dlmin", 30)} min", false)) {
            val n = when (prefs.getInt("dlmin", 30)) { 15 -> 30; 30 -> 60; 60 -> 120; else -> 15 }
            prefs.edit().putInt("dlmin", n).apply(); render()
        }

        // Setup
        val setup = card(root)
        setup.addView(tv("Setup", 15f, ACCENT, true))
        row(setup, "Usage access", "Lets Endura see which app is on screen",
            chip(if (usageOk) "On" else "Turn on", usageOk)) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        divider(setup)
        val overlayOk = Settings.canDrawOverlays(this)
        row(setup, "Pop-ups over apps", "Shows the data cost cards",
            chip(if (overlayOk) "On" else "Turn on", overlayOk)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        divider(setup)
        row(setup, "Data cost pop-ups", "Know the cost before you watch",
            sw(prefs.getBoolean("watch", false)) { on ->
                prefs.edit().putBoolean("watch", on).apply()
                if (on) startForegroundService(watcher()) else stopService(watcher())
            })
        divider(setup)
        row(setup, "Play Store updates", "Turn off auto-update to save data", chip("Open", false)) {
            Toast.makeText(this, "Menu > Settings > Network preferences > Auto-update apps > Don't auto-update apps", Toast.LENGTH_LONG).show()
            packageManager.getLaunchIntentForPackage("com.android.vending")?.let { startActivity(it) }
        }

        root.addView(tv("Setup guide", 15f, ACCENT, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(22), 0, dp(8)); setOnClickListener { showGuide() }
        })
    }

    private fun showGuide() {
        showGold(dialog().setTitle("Set up in 8 steps")
            .setMessage(
                "1. Under Setup, turn on Usage access so Endura can see which app is on screen.\n\n" +
                "2. Turn on Pop-ups over apps for the data cost cards.\n\n" +
                "3. Type your current data balance and tap Update.\n\n" +
                "4. Open Notifications and choose which apps may get alerts in the background. WhatsApp and email are already on.\n\n" +
                "5. Open Downloads and choose apps that should keep downloading after you leave them, such as the Play Store.\n\n" +
                "6. Switch on Data cost pop-ups.\n\n" +
                "7. Switch on Stretch mode and accept the VPN request.\n\n" +
                "8. Tap Play Store updates and turn off auto-update.")
            .setPositiveButton("Got it", null)
            .setNeutralButton("Open usage access") { _, _ -> startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
    }

    private fun chooseApps(key: String, title: String) {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != packageName }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        val sel = prefs.getStringSet(key, emptySet())!!.toMutableSet()
        showGold(dialog().setTitle(title)
            .setMultiChoiceItems(
                apps.map { it.second }.toTypedArray(),
                BooleanArray(apps.size) { apps[it].first in sel }
            ) { _, i, on -> if (on) sel.add(apps[i].first) else sel.remove(apps[i].first) }
            .setPositiveButton("Save") { _, _ ->
                prefs.edit().putStringSet(key, sel).apply(); render()
                if (prefs.getBoolean("smart", false)) startService(vpn())
            }
            .setNegativeButton("Cancel", null))
    }
}
