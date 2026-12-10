package com.juanresolve.ultra.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.juanresolve.ultra.contrib.ContribService

/** Onboarding y ajustes mínimos (PLAN-ULTRA §5.7). */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("contrib", MODE_PRIVATE)
        val density = resources.displayMetrics.density
        val pad = (24 * density).toInt()

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(pad, pad, pad, pad)

        box.addView(title("JuanResolve Ultra"))
        box.addView(body("Ayuda a resolver contenido para otros usuarios. Solo se envían enlaces y datos técnicos del stream. Nunca tu historial."))

        val help = Switch(this)
        help.text = "Ayudar a la comunidad"
        help.isChecked = prefs.getBoolean("help", false)
        help.setOnCheckedChangeListener { _, on ->
            prefs.edit().putBoolean("help", on).apply()
            val intent = Intent(this, ContribService::class.java)
            if (on) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            } else {
                stopService(intent)
            }
        }
        box.addView(help)

        val battery = Button(this)
        battery.text = "Permitir funcionar en segundo plano"
        battery.setOnClickListener { openBattery() }
        box.addView(battery)

        val close = Button(this)
        close.text = "Terminar"
        close.setOnClickListener { finish() }
        box.addView(close)

        setContentView(box)
    }

    private fun title(text: String): TextView {
        val view = TextView(this)
        view.text = text
        view.textSize = 24f
        return view
    }

    private fun body(text: String): TextView {
        val view = TextView(this)
        view.text = text
        return view
    }

    private fun openBattery() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e2: Exception) {
                // sin ajustes del sistema
            }
        }
    }
}
