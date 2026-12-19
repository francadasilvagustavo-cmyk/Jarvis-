package app.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val sp = getSharedPreferences("c", 0)
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        fun field(k: String, h: String, def: String = ""): EditText =
            EditText(this).apply { hint = h; setText(sp.getString(k, def)); setSingleLine(); l.addView(this) }
        val g = field("gk", "Chave Gemini")
        val v = field("pv", "Chave Picovoice")
        val m = field("model", "Modelo", "gemini-flash-latest")
        l.addView(Button(this).apply {
            text = "Ligar Jarvis"
            setOnClickListener {
                sp.edit().putString("gk", g.text.toString().trim()).putString("pv", v.text.toString().trim())
                    .putString("model", m.text.toString().trim()).apply()
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        })
        l.addView(Button(this).apply {
            text = "Desligar"
            setOnClickListener { stopService(Intent(this@MainActivity, JarvisService::class.java)) }
        })
        setContentView(l)
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            startForegroundService(Intent(this, JarvisService::class.java))
    }
}
