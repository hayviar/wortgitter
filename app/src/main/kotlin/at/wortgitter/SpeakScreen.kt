package at.wortgitter

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

/** Saying words aloud. [heard] is the best guess of the speech recognition for the word on screen; "" if it understood nothing. */
data class SpeakRound(val words: List<Word>, val index: Int = 0, val heard: String? = null, val right: Boolean = false, val results: List<Boolean> = emptyList(),
    /** The learner repeats the example sentences. [parts] are the words of the sentence and whether each was understood. */
    val sentences: Boolean = false, val parts: List<Pair<String, Boolean>> = emptyList()) {
    val word: Word? get() = words.getOrNull(index)
}

/** The phone's own dialog records and recognises. So the app needs no microphone permission and gets only the text. */
fun recogniseIntent(prompt: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-AT").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5).putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)

@Composable
fun SpeakScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val r = vm.speakRound ?: return
    val w = r.word
    val target = if (w == null) "" else if (r.sentences) w.fullSentence else named(w)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) vm.heard(it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty())
        else if (it.resultCode != Activity.RESULT_CANCELED) vm.heard(emptyList())
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = if (isSmall()) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeSpeaking) { Icon(Icons.Filled.Close, s.back) }
            Text(s.speaking, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (w != null) Text("${r.index + 1}/${r.words.size}", Modifier.padding(end = 8.dp), quiet, style = MaterialTheme.typography.labelMedium)
        }
        if (w == null) { SpeakResult(vm, r, s); return@Column }
        LinearProgressIndicator({ r.index.toFloat() / r.words.size }, Modifier.fillMaxWidth().clearAndSetSemantics {}, trackColor = MaterialTheme.colorScheme.outlineVariant, drawStopIndicator = {})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
            if (r.index == 0 && r.heard == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!r.sentences, { if (r.sentences) vm.newSpeaking(false) }, { Text(s.speakWords) })
                FilterChip(r.sentences, { if (!r.sentences) vm.newSpeaking(true) }, { Text(s.speakSentences) })
            }
            Full(if (r.sentences) s.saySentence else s.sayWord, MaterialTheme.typography.titleMedium)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Sign(signColor(w.article), Modifier.fillMaxWidth()) { Text(target, style = if (r.sentences) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium) }
            }
            Meaning(if (r.sentences) w.sentenceIn(vm.language) else w.translation(vm.language), MaterialTheme.typography.titleSmall)
            if (!r.sentences) Full(w.fullSentence, color = quiet)
            if (vm.canSpeak) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ speak(target) }, Modifier.heightIn(min = 48.dp)) { Text(s.listen) }
                OutlinedButton({ vm.slow = true; speak(target); vm.slow = false }, Modifier.heightIn(min = 48.dp)) { Text(s.listenSlowly) }
            }
            r.heard?.let { heard ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(if (r.right) Icons.Filled.Check else Icons.Filled.Close, null, Modifier.background(if (r.right) Right else Wrong, RoundedCornerShape(6.dp)).padding(3.dp), Color.White)
                        Full(if (r.right) s.correct else if (r.sentences) s.sentenceNotUnderstood else s.notUnderstood, MaterialTheme.typography.titleMedium)
                    }
                    if (r.parts.any { !it.second } && r.parts.any { it.second }) {
                        Full(s.missedWords)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                r.parts.filter { !it.second }.forEach { (t, _) ->
                                    val one = t.trim { !it.isLetterOrDigit() }
                                    if (vm.canSpeak) OutlinedButton({ vm.slow = true; speak(one); vm.slow = false }) { Text(one) } else Text(one, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    if (heard.isNotEmpty()) Full(s.phoneHeard(heard))
                }
            }
            Full(s.speakNote, MaterialTheme.typography.bodySmall, quiet)
        }
        Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
            if (!r.right) Button({ speak(""); runCatching { launcher.launch(recogniseIntent(target)) }.onFailure { vm.heard(emptyList()) } }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(if (r.heard == null) s.speakNow else s.speakAgain, textAlign = TextAlign.Center) }
            if (r.right) Button(vm::nextSpeaking, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.next) }
            else OutlinedButton(vm::nextSpeaking, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.skip, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun ColumnScope.SpeakResult(vm: GameViewModel, r: SpeakRound, s: Strings) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        Full((if (r.sentences) s.sentenceResult else s.speakResult)(r.results.count { it }, r.results.size), MaterialTheme.typography.headlineSmall)
        r.words.zip(r.results).forEach { (w, right) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainer).clickable { vm.openCard(w) }.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(if (right) Icons.Filled.Check else Icons.Filled.Close, if (right) s.right else s.wrong, Modifier.background(if (right) Right else Wrong, RoundedCornerShape(6.dp)).padding(3.dp), Color.White)
                Column(Modifier.weight(1f)) {
                    Text(if (r.sentences) w.fullSentence else named(w), Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
                    Meaning(if (r.sentences) w.sentenceIn(vm.language) else w.translation(vm.language), MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
                }
            }
        }
    }
    Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
        OutlinedButton(vm::closeSpeaking, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.toHome, textAlign = TextAlign.Center) }
        Button({ vm.newSpeaking() }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.anotherRound, textAlign = TextAlign.Center) }
    }
}
