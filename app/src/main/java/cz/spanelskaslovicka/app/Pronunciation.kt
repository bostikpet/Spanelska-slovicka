package cz.spanelskaslovicka.app

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import org.json.JSONObject

internal data class SpeechSettings(val region: String, val slow: Boolean, val automatic: Boolean) {
    constructor(p: JSONObject) : this(p.optString("speechRegion","es-ES"),
        p.optBoolean("speechSlow",false), p.optBoolean("speechAuto",false))
}

// Keep the original Spanish profile key so updates retain the selected voice.
internal val Language.voiceKey get() = if (id == "es") "speechRegion" else "voice:$id"

internal fun Language.speechSettings(profile: JSONObject) = SpeechSettings(
    profile.optString(voiceKey).takeIf { it in voices } ?: voices.first(),
    profile.optBoolean("speechSlow",false),profile.optBoolean("speechAuto",false)
)

internal fun spokenSpanish(raw: String): String = raw
    .replace("(se)", "se").replace("(pre)", "pre")
    .replace(Regex("""\([^)]*\)|\[[^]]*]|\s*\+\s*inf\.?|\b(?:m|f|adj|adv|intr|tr|pl|sing)\.(?=\s|$)"""), " ")
    .replace("/", ", ").replace(Regex("""\s+""")," ").trim(' ',',')

internal fun offlineVoice(voices: Collection<Voice>, region: String, engine: String? = null): Voice? =
    voices.filter { voice ->
        val locale = voice.locale
        val country = locale.country.ifBlank {
            // eSpeak NG names its Spanish (Spain) resource "es", and Latin America "es-419".
            if (voice.name.contains("(Spain)",true) ||
                (engine == "com.reecedunn.espeak" && voice.name == "es")) "ES" else ""
        }
        val tag = if (locale.language == "es" && locale.country.isBlank() && country == "ES")
            "es-ES" else locale.toLanguageTag()
        tag.equals(region,ignoreCase = true) &&
            !voice.isNetworkConnectionRequired &&
            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty() &&
            TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS !in voice.features.orEmpty()
    }.maxByOrNull { it.quality }

// Only the latest request may run after asynchronous engine initialization.
internal class Pronunciation(context: Context, private val engineName: String? = null) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var sequence = 0L
    private var pending: ((TextToSpeech?) -> Unit)? = null
    private var completion: ((Boolean) -> Unit)? = null
    private val timeout = Runnable { initialized(false) }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(id: String) {}
        override fun onDone(id: String) = finish(id,true)
        override fun onError(id: String) = finish(id,false)
    }

    private fun finish(id: String, ok: Boolean) {
        main.post {
            if (id == sequence.toString()) {
                val callback = completion
                completion = null
                callback?.invoke(ok)
            }
        }
    }

    private fun initialized(ok: Boolean) {
        main.removeCallbacks(timeout)
        val current = engine
        ready = ok && current != null
        if (!ready) {
            engine = null
            runCatching { current?.shutdown() }
        }
        val callback = pending
        pending = null
        callback?.invoke(engine)
    }

    private fun connect(callback: (TextToSpeech?) -> Unit) {
        if (ready) return callback(engine)
        pending = callback
        if (engine != null) return
        main.postDelayed(timeout,8000)
        var instance: TextToSpeech? = null
        try {
            instance = TextToSpeech(app, { status ->
                main.post {
                    if (instance != null && instance === engine)
                        initialized(status == TextToSpeech.SUCCESS)
                }
            },engineName)
            engine = instance
        } catch (_: RuntimeException) { initialized(false) }
    }

    fun available(tags: List<String> = listOf("es-ES","es-MX"), result: (List<String>) -> Unit) {
        stop()
        connect { tts ->
            val voices = runCatching { tts?.voices }.getOrNull().orEmpty()
            result(tags.filter { offlineVoice(voices,it,engineName ?: tts?.defaultEngine) != null })
        }
    }

    fun play(text: String, settings: SpeechSettings, result: (Boolean) -> Unit) {
        stop()
        val id = sequence.toString()
        val clean = if (settings.region.substringBefore('-') == "es") spokenSpanish(text)
            else text.replace(" / ", ", ").trim()
        completion = result
        connect { tts ->
            val started = runCatching {
                val voice = offlineVoice(tts?.voices.orEmpty(),settings.region,engineName ?: tts?.defaultEngine)
                if (clean.isBlank() || voice == null || tts == null) return@runCatching false
                val params = Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS,"true")
                }
                tts.setVoice(voice) == TextToSpeech.SUCCESS && tts.voice?.name == voice.name &&
                    tts.setSpeechRate(if (settings.slow) 0.72f else 1f) == TextToSpeech.SUCCESS &&
                    tts.setOnUtteranceProgressListener(listener) == TextToSpeech.SUCCESS &&
                    tts.speak(clean,TextToSpeech.QUEUE_FLUSH,params,id) == TextToSpeech.SUCCESS
            }.getOrDefault(false)
            if (!started) finish(id,false)
        }
    }

    fun stop() {
        sequence++
        pending = null
        completion = null
        if (ready) runCatching { engine?.stop() }
    }

    fun close() {
        stop()
        main.removeCallbacks(timeout)
        val old = engine
        engine = null
        ready = false
        runCatching { old?.shutdown() }
    }
}
