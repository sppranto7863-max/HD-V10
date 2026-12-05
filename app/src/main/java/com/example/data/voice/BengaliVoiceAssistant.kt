package com.example.data.voice

import android.content.Context
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceStatus(
    val isReady: Boolean = false,
    val bengaliSupported: Boolean = false,
    val isSpeaking: Boolean = false,
    val selectedVoiceName: String = "Natural Female Bengali",
    val pitchLabel: String = "উঁচু",
    val voiceCount: Int = 0,
    val lastSpokenText: String = "",
    val statusNote: String = "Initializing Natural Female Bengali Voice..."
)

/**
 * HD Trading Pro Bot V8.1 — Natural, Expressive Human-Like Female Bengali Voice Assistant.
 * - Selects the highest-quality neural/network Bengali female voice (bn-BD / bn-IN).
 * - Uses natural conversational Bengali phrasing, gentle breathing pauses, and warm intonation.
 * - Includes anti-repeat cooldown so the same alert never spams the user.
 */
class BengaliVoiceAssistant(context: Context) {

    companion object {
        private const val TAG = "BengaliVoiceV81"
        private const val REPEAT_COOLDOWN_MS = 15_000L

        private val FEMALE_ID = Regex("x-[a-z]{2,3}f-")
        private val MALE_ID = Regex("x-[a-z]{2,3}m-")
        // V10: gentler pitch steps - big pitch jumps are what made the voice sound robotic/chipmunk
        private val PITCHES = floatArrayOf(1.00f, 1.12f, 1.28f)
        private val PITCH_LABELS = listOf("স্বাভাবিক", "উঁচু", "অনেক উঁচু")

        const val PHRASE_SCAN_STARTED = "আচ্ছা, আমি এখন চার্টটা ভালোভাবে দেখে নিচ্ছি... একটু অপেক্ষা করো।"
        const val PHRASE_OBSERVING = "হুম, ক্যান্ডেল আর ট্রেন্ডের মুভমেন্ট খেয়াল করছি... তাড়াহুড়ো করো না।"
        const val PHRASE_WAITING = "মার্কেট এখনো পুরোপুরি পরিষ্কার না, তাই বর্তমানে অপেক্ষা করা ভালো।"
        const val PHRASE_VALID_SETUP = "দারুণ! সব লজিক মিলেছে, একটা ভালো সেটআপ পাওয়া গেছে। মানি ম্যানেজমেন্ট মেনে এন্ট্রি নিতে পারো।"
        const val PHRASE_NO_SETUP = "এখন নিরাপদ কোনো সেটআপ নেই, মার্কেট অস্থির... মূলধন বাঁচাতে আপাতত অপেক্ষা করো।"

        // V8.1 Next Candle & Market Status Natural Phrases
        const val PHRASE_NEXT_CANDLE_RUNNING = "আচ্ছা, পরবর্তী ক্যান্ডেল বিশ্লেষণ চলছে... একটু অপেক্ষা করো।"
        const val PHRASE_UP_LIKELY = "হুম, আপ ক্যান্ডেলের সম্ভাবনা বেশ বেশি দেখা যাচ্ছে।"
        const val PHRASE_DOWN_LIKELY = "ডাউন ক্যান্ডেলের সম্ভাবনা বেশি দেখাচ্ছে, একটু সাবধানে খেয়াল করো।"
        const val PHRASE_NO_MARKET_DATA = "দুঃখিত, এই মুহূর্তে মার্কেট ডেটা পাওয়া যাচ্ছে না।"
        const val PHRASE_CANDLE_CLOSED = "বর্তমান ক্যান্ডেল বন্ধ হয়েছে।"
        const val PHRASE_FINAL_DONE = "নতুন ক্যান্ডেলের ফাইনাল বিশ্লেষণ সম্পন্ন হয়েছে।"
    }

    private val _status = MutableStateFlow(VoiceStatus())
    val status: StateFlow<VoiceStatus> = _status.asStateFlow()

    private val voicePrefs = context.applicationContext
        .getSharedPreferences("hd95_voice", Context.MODE_PRIVATE)
    private var bengaliVoices: List<Voice> = emptyList()
    private var voiceIndex = 0
    private var pitchLevel = 1

    private var tts: TextToSpeech? = null
    private var voiceEnabled: Boolean = true
    private var lastSpokenKey: String = ""
    private var lastSpokenTimeMs: Long = 0L

    init {
        tts = TextToSpeech(context.applicationContext) { initStatus ->
            if (initStatus == TextToSpeech.SUCCESS) {
                val engine = tts
                val bnBd = Locale("bn", "BD")
                val bnIn = Locale("bn", "IN")

                var supported = false
                var chosenVoiceLabel = "Natural Female Bengali"

                if (engine != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    val allVoices = runCatching { engine.voices }.getOrNull().orEmpty()
                    val bnList = allVoices.filter { v ->
                        v.locale.language.equals("bn", ignoreCase = true)
                    }
                    val sortedVoices = bnList.sortedByDescending { v -> scoreFemaleNaturalness(v) }
                    bengaliVoices = sortedVoices
                    val savedName = voicePrefs.getString("voice_name", null)
                    val bestFemale = sortedVoices.firstOrNull { it.name == savedName }
                        ?: sortedVoices.firstOrNull()

                    if (bestFemale != null) {
                        engine.voice = bestFemale
                        voiceIndex = sortedVoices.indexOf(bestFemale).coerceAtLeast(0)
                        supported = true
                        chosenVoiceLabel = bestFemale.name
                    }
                }

                if (!supported && engine != null) {
                    val resBd = engine.setLanguage(bnBd)
                    if (resBd >= TextToSpeech.LANG_AVAILABLE) {
                        supported = true
                        chosenVoiceLabel = "bn-BD Natural Female"
                    } else {
                        val resIn = engine.setLanguage(bnIn)
                        if (resIn >= TextToSpeech.LANG_AVAILABLE) {
                            supported = true
                            chosenVoiceLabel = "bn-IN Natural Female"
                        }
                    }
                }

                // Feminine pitch (saved by the user, otherwise higher when the voice is not clearly female)
                val lowName = chosenVoiceLabel.lowercase(Locale.US)
                val explicitFemale = lowName.contains("female") || FEMALE_ID.containsMatchIn(lowName)
                pitchLevel = voicePrefs.getInt("pitch_level", if (explicitFemale) 0 else 1).coerceIn(0, 2)
                engine?.setPitch(PITCHES[pitchLevel])
                engine?.setSpeechRate(0.95f)

                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _status.value = _status.value.copy(isSpeaking = true)
                    }

                    override fun onDone(utteranceId: String?) {
                        _status.value = _status.value.copy(isSpeaking = false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _status.value = _status.value.copy(isSpeaking = false)
                    }
                })

                _status.value = _status.value.copy(
                    isReady = true,
                    bengaliSupported = supported,
                    selectedVoiceName = chosenVoiceLabel,
                    pitchLabel = PITCH_LABELS[pitchLevel],
                    voiceCount = bengaliVoices.size,
                    statusNote = if (supported && explicitFemale)
                        "Natural Female Bengali Voice Ready ($chosenVoiceLabel)"
                    else if (supported)
                        "Bengali voice ready ($chosenVoiceLabel). For a female voice: Phone Settings > Text-to-speech > Google > Install voice data > Bengali, then use CHANGE VOICE here."
                    else
                        "Bengali TTS pack not installed. Phone Settings > Text-to-speech > Google > Install voice data > Bengali."
                )
            } else {
                Log.w(TAG, "TextToSpeech init failed with status $initStatus")
                _status.value = _status.value.copy(
                    isReady = false,
                    bengaliSupported = false,
                    statusNote = "TTS engine unavailable (text transcript active)"
                )
            }
        }
    }

    private fun scoreFemaleNaturalness(v: Voice): Int {
        var score = 0
        val n = v.name.lowercase(Locale.US)
        val feats = v.features.joinToString(" ").lowercase(Locale.US)
        // NOTE: "female" contains the text "male" - check it first, otherwise female voices get penalised.
        val explicitFemale = n.contains("female") || n.contains("bnf") || feats.contains("female") ||
            FEMALE_ID.containsMatchIn(n)
        val explicitMale = !explicitFemale &&
            (n.contains("male") || n.contains("bnm") || feats.contains("male") || MALE_ID.containsMatchIn(n))
        if (explicitFemale) score += 70
        if (explicitMale) score -= 90
        // voices whose data pack is not downloaded would fall back to a robotic default
        if (feats.contains("notinstalled")) score -= 200
        if (n.contains("network") || n.contains("neural") || n.contains("wavenet") || n.contains("studio")) score += 35
        if (v.quality >= Voice.QUALITY_HIGH) score += 25
        if (v.locale.country.equals("BD", ignoreCase = true)) score += 15
        return score
    }

    private fun humanizeBengaliText(raw: String): String {
        return raw
            .replace("CONFIRMED UP", "কনফার্মড আপ সিগন্যাল")
            .replace("CONFIRMED DOWN", "কনফার্মড ডাউন সিগন্যাল")
            .replace("STRONG UP (LONG/BUY):", "দারুণ বুলিশ সিগন্যাল! ")
            .replace("UP (LONG/BUY):", "আপ সিগন্যাল পাওয়া গেছে। ")
            .replace("STRONG DOWN (SHORT/SELL):", "শক্তিশালী ডাউন সিগন্যাল! ")
            .replace("DOWN (SHORT/SELL):", "ডাউন সিগন্যাল পাওয়া গেছে। ")
            .replace("WAIT:", "একটু অপেক্ষা করো... ")
            .replace("DATA INVALID", "মার্কেট ডেটা ঠিক নেই")
            .replace("INSUFFICIENT DATA", "পর্যাপ্ত মার্কেট ডেটা নেই")
            .replace("DATA ERROR:", "চার্টটা ঠিকমতো পড়া যাচ্ছে না... ")
            .replace(" + ", ", আর ")
            .replace(" | ", ", ")
            .replace("...", ",")
            .replace(" ,", ",")
            .trim()
            .map { ch -> if (ch in '0'..'9') "০১২৩৪৫৬৭৮৯"[ch - '0'] else ch }
            .joinToString("")
    }

    fun setEnabled(enabled: Boolean) {
        voiceEnabled = enabled
        if (!enabled) stop()
    }

    fun speak(text: String, forceSpeak: Boolean = false) {
        val now = System.currentTimeMillis()
        val key = text.trim()
        if (!forceSpeak && key == lastSpokenKey && (now - lastSpokenTimeMs) < REPEAT_COOLDOWN_MS) {
            return
        }
        lastSpokenKey = key
        lastSpokenTimeMs = now

        val naturalText = humanizeBengaliText(text)
        _status.value = _status.value.copy(lastSpokenText = text)
        if (!voiceEnabled && !forceSpeak) return
        val engine = tts ?: return
        if (_status.value.isReady && _status.value.bengaliSupported) {
            val basePitch = PITCHES[pitchLevel]
            // V10: steady pitch and rate (changing them per sentence made the voice jumpy and robotic)
            engine.setPitch(basePitch)
            engine.setSpeechRate(0.95f)
            engine.speak(naturalText, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    /**
     * V9.5 - natural decision line with real numbers, e.g.
     * "নেক্সট ক্যান্ডেল আপ যাওয়ার সম্ভাবনা বেশি, প্রায় ৬২ শতাংশ।"
     * direction: "UP" / "DOWN" / "WAIT" (WAIT = not confirmed, do not trade)
     */
    fun speakDecision(direction: String, upPct: Int, downPct: Int, expiry: String?, careful: Boolean, weak: Boolean = false) {
        val exp = when (expiry) {
            "1m" -> "এক মিনিটের জন্য"
            "3m" -> "তিন মিনিটের জন্য"
            "5m" -> "পাঁচ মিনিটের জন্য"
            else -> ""
        }
        val carefulTail = if (careful) " তবে ঝুঁকি একটু বেশি, সাবধানে থেকো।" else ""
        val variants: List<String> = when (direction) {
            "UP" -> listOf(
                "হুম, নেক্সট ক্যান্ডেল আপ যাওয়ার সম্ভাবনা বেশি, প্রায় $upPct শতাংশ। আপ নিতে পারো $exp।$carefulTail",
                "আচ্ছা, আপের দিকটাই শক্তিশালী দেখাচ্ছে, আপ $upPct শতাংশ আর ডাউন $downPct শতাংশ। আপ এন্ট্রি নিতে পারো।$carefulTail"
            )
            "DOWN" -> listOf(
                "হুম, নেক্সট ক্যান্ডেল ডাউন যাওয়ার সম্ভাবনা বেশি, প্রায় $downPct শতাংশ। ডাউন নিতে পারো $exp।$carefulTail",
                "আচ্ছা, ডাউনের দিকটাই শক্তিশালী দেখাচ্ছে, ডাউন $downPct শতাংশ আর আপ $upPct শতাংশ। ডাউন এন্ট্রি নিতে পারো।$carefulTail"
            )
            else -> listOf(
                "এখনো পরিষ্কার না। আপ $upPct শতাংশ, ডাউন $downPct শতাংশ, কোনো দিকেই জোরালো নয়। একটু অপেক্ষা করো, জোর করে ট্রেড নিয়ো না।",
                "মার্কেট এখন দোটানায় আছে, আপ $upPct আর ডাউন $downPct শতাংশ। পরের ক্যান্ডেলের জন্য অপেক্ষা করাই ভালো।"
            )
        }
        val weakLine = if (weak && direction != "WAIT") {
            val side = if (direction == "UP") "আপ" else "ডাউন"
            val pct = if (direction == "UP") upPct else downPct
            "সংকেতটা দুর্বল, $side এর দিকে একটু ঝুঁকে আছে, $side $pct শতাংশ। ঝুঁকি আছে, চাইলে অপেক্ষা করতে পারো।"
        } else null
        speak(weakLine ?: variants.random(), forceSpeak = false)
    }

    private fun bnCount(n: Int): String = when (n) {
        1 -> "একটা"
        2 -> "দুটো"
        3 -> "তিনটা"
        else -> n.toString()
    }

    /**
     * V10 - spoken result of the 3-way consensus.
     * direction: "UP" / "DOWN" / "WAIT". confirmed = at least 2 engines agree.
     */
    fun speakConsensus(
        direction: String,
        upPct: Int,
        downPct: Int,
        agree: Int,
        total: Int,
        confirmed: Boolean,
        expiry: String?,
        careful: Boolean
    ) {
        val exp = when (expiry) {
            "1m" -> "এক মিনিটের জন্য"
            "3m" -> "তিন মিনিটের জন্য"
            "5m" -> "পাঁচ মিনিটের জন্য"
            else -> ""
        }
        val carefulTail = if (careful) " তবে ঝুঁকি একটু বেশি, সাবধানে থেকো।" else ""
        val who = if (total >= 3) "${bnCount(total)}র মধ্যে ${bnCount(agree)} মিলেছে" else "দুটো হিসাবই একমত"
        val line = when {
            confirmed && direction == "UP" ->
                "$who। নেক্সট ক্যান্ডেল আপ, আপ $upPct শতাংশ। আপ নিতে পারো $exp।$carefulTail"
            confirmed && direction == "DOWN" ->
                "$who। নেক্সট ক্যান্ডেল ডাউন, ডাউন $downPct শতাংশ। ডাউন নিতে পারো $exp।$carefulTail"
            else ->
                "হিসাবগুলো একমত হয়নি, তাই এখন ট্রেড নিয়ো না। একটু অপেক্ষা করো।"
        }
        speak(line, forceSpeak = false)
    }

    /** 5 seconds before the candle closes (= entry time for the next candle). */
    fun speakCountdown(direction: String) {
        val dirBn = if (direction == "UP") "আপ" else "ডাউন"
        if (voiceEnabled) speak("পাঁচ সেকেন্ড বাকি, $dirBn এন্ট্রির জন্য তৈরি হও।", forceSpeak = true)
    }

    /** Short human reaction after the user taps WIN / LOSS. */
    fun speakResult(won: Boolean, lossStreak: Int) {
        val line = when {
            won -> listOf(
                "দারুণ, জিতেছ! এভাবেই শান্ত থেকে নিয়ম মেনে চালিয়ে যাও।",
                "খুব ভালো! তবে লোভ করো না, পরের সেটআপটাও ভালো করে দেখে নিও।"
            ).random()
            lossStreak >= 3 ->
                "পরপর $lossStreak টা লস হয়ে গেছে। এখন কিছুক্ষণ বিরতি নাও, রিভেঞ্জ ট্রেড একদমই কোরো না।"
            lossStreak == 2 ->
                "দুটো লস হয়ে গেল। এখন খুব সাবধানে, শুধু পরিষ্কার সেটআপ নিও।"
            else -> "এটা লস হয়েছে, মন খারাপ করো না। পরের সেটআপের জন্য ধৈর্য ধরো।"
        }
        if (voiceEnabled) speak(line, forceSpeak = true)
    }

    /** Settings: switch to the next installed Bengali voice and say a sample line. */
    fun cycleVoice(): String {
        val engine = tts ?: return ""
        if (bengaliVoices.isEmpty()) return ""
        voiceIndex = (voiceIndex + 1) % bengaliVoices.size
        val v = bengaliVoices[voiceIndex]
        engine.voice = v
        voicePrefs.edit().putString("voice_name", v.name).apply()
        _status.value = _status.value.copy(selectedVoiceName = v.name)
        speakSample()
        return v.name
    }

    /** Settings: cycle pitch (normal / high / very high) and say a sample line. */
    fun cyclePitch(): String {
        pitchLevel = (pitchLevel + 1) % PITCHES.size
        voicePrefs.edit().putInt("pitch_level", pitchLevel).apply()
        _status.value = _status.value.copy(pitchLabel = PITCH_LABELS[pitchLevel])
        speakSample()
        return PITCH_LABELS[pitchLevel]
    }

    private fun speakSample() {
        speak("হ্যালো, আমি তোমার ট্রেডিং অ্যাসিস্ট্যান্ট। আমার কণ্ঠটা কেমন লাগছে?", forceSpeak = true)
    }

    fun speakScanStarted() = speak(PHRASE_SCAN_STARTED)
    fun speakObserving() = speak(PHRASE_OBSERVING)
    fun speakWaiting() = speak(PHRASE_WAITING)
    fun speakValidSetup() = speak(PHRASE_VALID_SETUP)
    fun speakNoSetup() = speak(PHRASE_NO_SETUP)
    fun speakNextCandleRunning() = speak(PHRASE_NEXT_CANDLE_RUNNING)
    fun speakUpLikely() = speak(PHRASE_UP_LIKELY)
    fun speakDownLikely() = speak(PHRASE_DOWN_LIKELY)
    fun speakNoMarketData() = speak(PHRASE_NO_MARKET_DATA)
    fun speakCandleClosed() = speak(PHRASE_CANDLE_CLOSED)
    fun speakFinalDone() = speak(PHRASE_FINAL_DONE)

    fun stop() {
        tts?.stop()
        _status.value = _status.value.copy(isSpeaking = false)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
