package com.dataguard.app

import android.content.Intent
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor

/**
 * Local VPN that drops traffic for the apps it captures (nothing leaves the phone).
 * Smart mode captures EVERY app except:
 *  - the app on screen and this app
 *  - "notif" apps (WhatsApp and email by default, plus Google Play Services so push alerts arrive)
 *  - "dl" apps, but only for [dlmin] minutes after you leave them, so downloads can finish
 * Manual mode captures only the apps in "blocked".
 */
class BlockerVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private var fg = ""
    private val recent = mutableMapOf<String, Long>()   // dl app -> time you left it
    private val h = Handler(Looper.getMainLooper())

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        if (i?.action == "STOP") {
            h.removeCallbacksAndMessages(null); recent.clear()
            tun?.close(); tun = null; stopSelf(); return START_NOT_STICKY
        }
        if (i?.action == "FG") {
            val now = i.getStringExtra("pkg") ?: ""
            val dl = getSharedPreferences("p", MODE_PRIVATE).getStringSet("dl", emptySet())!!
            if (fg != now && fg in dl) recent[fg] = System.currentTimeMillis()
            recent.remove(now)
            fg = now
        }
        build()
        return START_STICKY
    }

    private fun build() {
        val p = getSharedPreferences("p", MODE_PRIVATE)
        val b = Builder().setSession("Endura")
            .addAddress("10.0.0.2", 32).addRoute("0.0.0.0", 0)
            .addAddress("fd00::2", 128).addRoute("::", 0)
        h.removeCallbacksAndMessages(null)
        if (p.getBoolean("smart", false)) {
            val now = System.currentTimeMillis()
            val limit = p.getInt("dlmin", 30) * 60_000L
            recent.entries.removeAll { now - it.value >= limit }
            val notif = p.getStringSet("notif", emptySet())!!
            val keep = notif + recent.keys + packageName + fg +
                (if (notif.isNotEmpty()) setOf("com.google.android.gms") else emptySet())
            keep.filter { it.isNotBlank() }.forEach { try { b.addDisallowedApplication(it) } catch (_: Exception) {} }
            if (recent.isNotEmpty()) {
                val wait = recent.values.minOrNull()!! + limit - now
                h.postDelayed({ build() }, wait.coerceAtLeast(1000L) + 500L)
            }
        } else {
            val blocked = p.getStringSet("blocked", emptySet())!!
            if (blocked.isEmpty()) { tun?.close(); tun = null; stopSelf(); return }
            blocked.forEach { try { b.addAllowedApplication(it) } catch (_: Exception) {} }
        }
        val fresh = b.establish()   // open the new tunnel first, then close the old one
        tun?.close(); tun = fresh
    }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); tun?.close(); super.onDestroy() }
}
