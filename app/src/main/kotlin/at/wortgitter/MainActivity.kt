package at.wortgitter

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()
    private var tts: TextToSpeech? = null
    private var canSpeak = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.let { t ->
                canSpeak = listOf(Locale.forLanguageTag("de-AT"), Locale.GERMANY).any { t.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
                t.setSpeechRate(0.85f)
            }
        }
        setContent { WortgitterApp(vm) { text -> if (canSpeak) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "word") } }
    }

    override fun onStart() { super.onStart(); vm.checkConfirmation() }

    override fun onStop() { super.onStop(); vm.sync() }

    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}
