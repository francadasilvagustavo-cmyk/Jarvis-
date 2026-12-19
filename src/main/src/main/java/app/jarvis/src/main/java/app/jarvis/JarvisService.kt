package app.jarvis

import ai.picovoice.porcupine.*
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.*
import android.speech.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class JarvisService : Service(), TextToSpeech.OnInitListener {
    private var pm: PorcupineManager? = null
    private var tts: TextToSpeech? = null
    private val h = Handler(Looper.getMainLooper())

    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("j", "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "j").setContentTitle("Jarvis ouvindo")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        tts = TextToSpeech(this, this)
    }

    override fun onInit(s: Int) {
        tts?.language = Locale("pt", "BR")
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { h.post { startWake() } }
            @Deprecated("x") override fun onError(id: String?) { h.post { startWake() } }
        })
        startWake()
    }

    private fun p(k: String) = getSharedPreferences("c", 0).getString(k, "") ?: ""

    private fun startWake() {
        try {
            pm = PorcupineManager.Builder().setAccessKey(p("pv")).setKeyword(Porcupine.BuiltInKeyword.JARVIS)
                .build(this, PorcupineManagerCallback { h.post { onWake() } })
            pm?.start()
        } catch (e: Exception) { say("Erro no detector: ${e.message}") }
    }

    private fun onWake() {
        pm?.stop(); pm?.delete(); pm = null
        ToneGenerator(AudioManager.STREAM_MUSIC, 80).startTone(ToneGenerator.TONE_PROP_BEEP)
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle) {
                r.destroy()
                val t = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t == null) startWake() else think(t)
            }
            override fun onError(e: Int) { r.destroy(); startWake() }
            override fun onReadyForSpeech(b: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(b: Bundle?) {}
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, "free_form")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR"))
    }

    private fun think(q: String) = Thread {
        val a = try { gemini(q) } catch (e: Exception) { "Erro: ${e.message}" }
        h.post { say(a) }
    }.start()

    private fun say(a: String) { tts?.speak(a, TextToSpeech.QUEUE_FLUSH, null, "u") }

    private fun gemini(q: String): String {
        val u = URL("https://generativelanguage.googleapis.com/v1beta/models/${p("model")}:generateContent?key=${p("gk")}")
        val c = u.openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.setRequestProperty("Content-Type", "application/json"); c.doOutput = true
        val sys = "Você é o Jarvis, assistente por voz. Responda em português do Brasil, em no máximo 3 frases curtas, sem markdown."
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", q)))))
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode >= 300) return "Erro ${c.responseCode} da IA"
        val s = c.inputStream.bufferedReader().readText()
        return JSONObject(s).getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0).getString("text")
    }

    override fun onDestroy() { pm?.delete(); tts?.shutdown(); super.onDestroy() }
}
