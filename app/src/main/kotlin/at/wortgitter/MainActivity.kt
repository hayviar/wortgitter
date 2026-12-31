package at.wortgitter

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.let { t ->
                vm.canSpeak = listOf(Locale.forLanguageTag("de-AT"), Locale.GERMANY).any { t.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
            }
        }
        vm.canRecognise = recogniseIntent("").resolveActivity(packageManager) != null
        if (savedInstanceState == null) openWord(intent)
        setContent { WortgitterApp(vm) { text -> if (vm.canSpeak) tts?.run { setSpeechRate(if (vm.slow) 0.5f else 0.85f); speak(text, TextToSpeech.QUEUE_FLUSH, null, "word") } } }
    }

    override fun onStart() { super.onStart(); vm.checkConfirmation() }

    override fun onStop() {
        super.onStop(); vm.sync()
        if (vm.loaded) WordWidget.remember(this, vm.activeDays)
        applicationContext.let { c -> thread { runCatching { WordWidget.refresh(c) } } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); openWord(intent) }

    /** The widget was tapped. */
    private fun openWord(i: Intent?) { if (vm.ready) i?.getStringExtra(WordWidget.WORD)?.let(vm::word)?.let(vm::openCard) }

    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}
