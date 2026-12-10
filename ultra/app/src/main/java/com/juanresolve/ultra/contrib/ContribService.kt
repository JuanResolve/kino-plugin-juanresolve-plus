package com.juanresolve.ultra.contrib

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Contribución en primer plano (PLAN-ULTRA §5.6).
 * Registra el dispositivo y consulta jobs. Los providers pesados todavía no
 * están portados, así que no reclama jobs: solo mantiene el registro vivo.
 */
class ContribService : Service() {

    private var thread: Thread? = null
    @Volatile
    private var running = true

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, notification())
        if (thread == null) {
            val worker = Thread { loop() }
            worker.isDaemon = true
            thread = worker
            worker.start()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    private fun loop() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString("id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("id", it).apply()
        }
        register(id)
        while (running) {
            try {
                Thread.sleep(60000)
            } catch (e: InterruptedException) {
                break
            }
            if (!running) break
            WorkerClient.get("/v1/contrib/jobs?contributor_id=$id")
        }
    }

    private fun register(id: String) {
        val body = JSONObject()
            .put("contributor_id", id)
            .put("version", "1.0.0")
            .put("capabilities", JSONArray())
        WorkerClient.post("/v1/contrib/register", body)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL, "Ayuda a la comunidad", NotificationManager.IMPORTANCE_MIN)
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    @Suppress("DEPRECATION")
    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL)
        } else {
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("JuanResolve Ultra")
            .setContentText("Ayudando a la comunidad")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "contrib"
        private const val NOTIFICATION_ID = 2010
        private const val PREFS = "contrib"
    }
}
