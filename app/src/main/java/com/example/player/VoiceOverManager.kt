package com.example.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.security.VoiceOverProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class VoiceOverLanguageOption(
    val code: String,
    val label: String,
    val locale: Locale
)

object VoiceOverLanguageCatalog {
    val supportedLanguages = listOf(
        VoiceOverLanguageOption("bn", "বাংলা (Bengali)", Locale("bn", "BD")),
        VoiceOverLanguageOption("en", "English", Locale.US),
        VoiceOverLanguageOption("ar", "العربية (Arabic)", Locale("ar", "SA")),
        VoiceOverLanguageOption("hi", "हिन्दी (Hindi)", Locale("hi", "IN")),
        VoiceOverLanguageOption("ur", "اردو (Urdu)", Locale("ur", "PK")),
        VoiceOverLanguageOption("id", "Bahasa Indonesia", Locale("id", "ID"))
    )

    fun localeForCode(code: String): Locale {
        return supportedLanguages.firstOrNull { it.code == code }?.locale ?: Locale("bn", "BD")
    }

    fun displayNameForCode(code: String): String {
        return supportedLanguages.firstOrNull { it.code == code }?.label ?: code
    }
}

/**
 * Handles subtitle-driven Voice-Over Translation using Android TextToSpeech.
 * Defaults to 100% offline local engine; temporary online translation via Google Translate
 * executes ONLY when explicitly consented by the user for the active session.
 */
class VoiceOverManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var lastSpokenCue: String = ""
    private var currentOriginalVolRatio: Float = 0.30f

    // In-memory LRU-like translation cache (strictly bounded)
    private val translationCache = ConcurrentHashMap<String, String>()

    // Offline phrase lookup for common movie/tutorial cues when network is unavailable
    private val offlineBnDictionary = mapOf(
        "hello" to "হ্যালো",
        "thank you" to "ধন্যবাদ",
        "welcome" to "স্বাগতম",
        "yes" to "হ্যাঁ",
        "no" to "না",
        "please" to "দয়া করে",
        "good morning" to "সুপ্রভাত",
        "good night" to "শুভ রাত্রি",
        "sorry" to "দুঃখিত",
        "what is this" to "এটা কী",
        "let's go" to "চলো যাই",
        "wait" to "অপেক্ষা করুন"
    )

    fun initialize() {
        if (tts != null) return
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    PlaybackAudioBridge.setPlayerVolume(currentOriginalVolRatio)
                }

                override fun onDone(utteranceId: String?) {
                    PlaybackAudioBridge.setPlayerVolume(1.0f)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    PlaybackAudioBridge.setPlayerVolume(1.0f)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    PlaybackAudioBridge.setPlayerVolume(1.0f)
                }
            })
        }
    }

    fun getAvailableVoices(): List<String> {
        val engine = tts
        if (!isTtsReady || engine == null) return listOf("System")
        val voices = runCatching {
            engine.voices?.map { it.name }?.take(12).orEmpty()
        }.getOrDefault(emptyList())
        return listOf("System") + voices
    }

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun processSubtitleCue(
        cueText: String?,
        targetLangCode: String,
        provider: VoiceOverProvider,
        onlineSessionApproved: Boolean,
        voiceName: String,
        originalVolPct: Int,
        translationVolPct: Int,
        speechRate: Float
    ): String? {
        val cleaned = cueText?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned == lastSpokenCue) return null
        lastSpokenCue = cleaned
        currentOriginalVolRatio = (originalVolPct / 100f).coerceIn(0f, 1f)

        val translated = translateText(
            text = cleaned,
            targetLangCode = targetLangCode,
            provider = provider,
            onlineSessionApproved = onlineSessionApproved
        )
        speakText(
            text = translated,
            targetLangCode = targetLangCode,
            voiceName = voiceName,
            translationVolPct = translationVolPct,
            speechRate = speechRate
        )
        return translated
    }

    suspend fun translateText(
        text: String,
        targetLangCode: String,
        provider: VoiceOverProvider,
        onlineSessionApproved: Boolean
    ): String {
        val cacheKey = "$targetLangCode:$provider:$text"
        translationCache[cacheKey]?.let { return it }

        val result = if (provider == VoiceOverProvider.GOOGLE_TRANSLATE &&
            onlineSessionApproved &&
            isNetworkConnected()
        ) {
            fetchOnlineTranslation(text, targetLangCode) ?: translateOfflineFallback(text, targetLangCode)
        } else {
            translateOfflineFallback(text, targetLangCode)
        }

        if (translationCache.size > 400) {
            translationCache.clear()
        }
        translationCache[cacheKey] = result
        return result
    }

    private fun translateOfflineFallback(text: String, targetLangCode: String): String {
        if (targetLangCode == "bn") {
            val normalized = text.lowercase(Locale.US).trim().trimEnd('.', '!', '?')
            offlineBnDictionary[normalized]?.let { return it }
        }
        return text
    }

    private suspend fun fetchOnlineTranslation(text: String, targetLangCode: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(text.take(500), "UTF-8")
                val url = URL(
                    "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLangCode&dt=t&q=$encoded"
                )
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3000
                    readTimeout = 3000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                    val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                        reader.readText().take(8192)
                    }
                    val root = JSONArray(body)
                    val segments = root.getJSONArray(0)
                    val sb = StringBuilder()
                    for (i in 0 until segments.length()) {
                        val seg = segments.getJSONArray(i)
                        sb.append(seg.optString(0))
                    }
                    sb.toString().trim().takeIf { it.isNotEmpty() }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    fun speakText(
        text: String,
        targetLangCode: String,
        voiceName: String,
        translationVolPct: Int,
        speechRate: Float
    ) {
        val engine = tts ?: return
        if (!isTtsReady || text.isBlank()) return

        runCatching {
            val locale = VoiceOverLanguageCatalog.localeForCode(targetLangCode)
            engine.language = locale
            if (voiceName != "System") {
                engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
            }
            engine.setSpeechRate(speechRate.coerceIn(0.8f, 2.0f))

            val params = Bundle().apply {
                putFloat(
                    TextToSpeech.Engine.KEY_PARAM_VOLUME,
                    (translationVolPct / 100f).coerceIn(0f, 1f)
                )
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "vo_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        lastSpokenCue = ""
        runCatching { tts?.stop() }
        PlaybackAudioBridge.setPlayerVolume(1.0f)
    }

    fun release() {
        stopSpeaking()
        runCatching {
            tts?.shutdown()
        }
        tts = null
        isTtsReady = false
    }
}
