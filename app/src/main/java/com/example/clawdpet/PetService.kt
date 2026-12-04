package com.example.clawdpet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager

class PetService : Service(), PetHost {

    companion object {
        @Volatile
        var running = false
        const val ACTION_FEED = "com.example.clawdpet.FEED"
    }

    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private var view: PetView? = null
    private var chat: ChatPanel? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (chat == null) chat = ChatPanel(this, wm)
        startFg()
        if (intent?.action == ACTION_FEED && view != null) {
            view?.feed()
            return START_STICKY
        }
        try {
            showPet()
            running = true
        } catch (e: Exception) {
            running = false
            stopSelf()
        }
        return START_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("pet", "Питомец", NotificationManager.IMPORTANCE_MIN)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val feedPi = PendingIntent.getService(
            this, 1,
            Intent(this, PetService::class.java).setAction(ACTION_FEED),
            PendingIntent.FLAG_IMMUTABLE
        )
        val feedAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_add),
            "Покормить",
            feedPi
        ).build()
        val n = Notification.Builder(this, "pet")
            .setContentTitle("Питомец живёт на экране")
            .setContentText("Нажми, чтобы открыть настройки")
            .setSmallIcon(android.R.drawable.star_on)
            .setContentIntent(pi)
            .setOngoing(true)
            .addAction(feedAction)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun showPet() {
        removePet()
        val prefs = getSharedPreferences("pet", MODE_PRIVATE)
        val dens = resources.displayMetrics.density
        val sizes = floatArrayOf(3f, 4f, 5f)
        val spr = Sprites.create(prefs.getInt("character", 0), prefs.getInt("color", 0))
        val px = (sizes[prefs.getInt("size", 1).coerceIn(0, 2)] * dens * spr.scale).toInt().coerceAtLeast(2)
        val gravityOn = prefs.getInt("gravity", 0) == 0
        val v = PetView(this, px, spr, gravityOn, this)
        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = prefs.getInt("x", 100)
        lp.y = prefs.getInt("y", 500)
        wm.addView(v, lp)
        view = v
    }

    private fun removePet() {
        view?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }
        view = null
    }

    override fun onDestroy() {
        chat?.close()
        removePet()
        running = false
        super.onDestroy()
    }

    // --- PetHost ---
    override fun pos(): IntArray = intArrayOf(lp.x, lp.y)

    override fun move(x: Int, y: Int) {
        lp.x = x
        lp.y = y
        view?.let {
            try { wm.updateViewLayout(it, lp) } catch (_: Exception) {}
        }
    }

    override fun openChat() { chat?.toggle() }

    override fun screenW(): Int = resources.displayMetrics.widthPixels
    override fun screenH(): Int = resources.displayMetrics.heightPixels

    override fun savePos() {
        getSharedPreferences("pet", MODE_PRIVATE).edit()
            .putInt("x", lp.x).putInt("y", lp.y).apply()
    }
}
