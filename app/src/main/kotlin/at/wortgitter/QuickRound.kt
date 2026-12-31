package at.wortgitter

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

/** [index] is the question on screen; it equals the number of questions once the round is over. */
data class Round(val questions: List<Question>, val index: Int = 0, val typed: String = "", val picked: Word? = null, val results: List<Boolean> = emptyList()) {
    val question: Question? get() = questions.getOrNull(index)
    val answered: Boolean get() = results.size > index
}

internal val Right = Color(0xFF1E6B45)
internal val Wrong = Color(0xFFB3282D)

internal fun named(w: Word) = listOfNotNull(w.article, w.text).joinToString(" ")

/** The sentence tells words apart that sound the same, such as Rat and Rad. */
internal fun spoken(w: Word) = "${w.text}. ${w.fullSentence}"

@Composable
fun QuickScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val r = vm.round ?: return
    val q = r.question
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = if (isSmall()) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeRound) { Icon(Icons.Filled.Close, s.back) }
            Text(s.quick, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (q != null) Text("${r.index + 1}/${r.questions.size}", Modifier.padding(end = 8.dp), quiet, style = MaterialTheme.typography.labelMedium)
        }
        if (q == null) { RoundResult(vm, r, s); return@Column }
        LinearProgressIndicator({ r.results.size.toFloat() / r.questions.size }, Modifier.fillMaxWidth().clearAndSetSemantics {},
            trackColor = MaterialTheme.colorScheme.outlineVariant, drawStopIndicator = {})
        key(r.index) {
            if (q.kind == QuestionKind.LISTEN) LaunchedEffect(Unit) { speak(spoken(q.word)) }
            val scroll = rememberScrollState()
            LaunchedEffect(r.answered) { if (r.answered) { withFrameNanos {}; scroll.animateScrollTo(scroll.maxValue) } }  // show the explanation on small phones
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 6.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
                when (q.kind) {
                    QuestionKind.LISTEN -> Listening(vm, r, q, s, speak)
                    QuestionKind.MEANING -> {
                        Full(s.whatMeans, MaterialTheme.typography.titleMedium)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Sign(signColor(q.word.article), Modifier.fillMaxWidth()) { Text(named(q.word), style = MaterialTheme.typography.headlineMedium) }
                        }
                        Options(vm, r, q) { it.translation(vm.language) }
                    }
                    QuestionKind.GAP -> {
                        Full(s.whichFits, MaterialTheme.typography.titleMedium)
                        Panel {
                            Full(q.word.gapSentence, MaterialTheme.typography.titleLarge)
                            Meaning(q.word.sentenceIn(vm.language), MaterialTheme.typography.bodyMedium, quiet)
                        }
                        Options(vm, r, q) { it.text }
                    }
                }
                if (r.answered) Feedback(vm, r, q, s, speak)
            }
        }
        when {
            r.answered -> Button(vm::nextQuestion, Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 52.dp)) { Text(s.next) }
            q.kind == QuestionKind.LISTEN -> {
                Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(vm::giveUp, Modifier.weight(1f).heightIn(min = 48.dp)) { Text(s.dontKnow, textAlign = TextAlign.Center) }
                    Button(vm::checkTyped, Modifier.weight(1f).heightIn(min = 48.dp), enabled = r.typed.length == q.word.answer.length) { Text(s.check) }
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Keyboard(vm::typeLetter, vm::eraseLetter) }
            }
        }
    }
}

@Composable
private fun Options(vm: GameViewModel, r: Round, q: Question, label: (Word) -> String) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val colors = MaterialTheme.colorScheme
    q.options.forEach { w ->
        val bg = when { !r.answered -> null; w == q.word -> Right; w == r.picked -> Wrong; else -> null }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg ?: colors.surfaceContainer).border(1.dp, bg ?: colors.outlineVariant, RoundedCornerShape(12.dp))
                .clickable(enabled = !r.answered) { vm.pick(w) }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Text(label(w), Modifier.weight(1f), if (bg != null) Color.White else colors.onSurface, textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
            if (bg != null) Icon(if (bg == Right) Icons.Filled.Check else Icons.Filled.Close, null, tint = Color.White)
        }
    }
}

@Composable
private fun Listening(vm: GameViewModel, r: Round, q: Question, s: Strings, speak: (String) -> Unit) {
    Full(s.listenWrite, MaterialTheme.typography.titleMedium)
    if (!r.answered) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button({ speak(spoken(q.word)) }, Modifier.heightIn(min = 52.dp)) { Text(s.listen) }
        TextButton(vm::withoutSound, Modifier.heightIn(min = 52.dp)) { Text(s.noSound) }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
            q.word.answer.indices.forEach { i ->
                val c = r.typed.getOrNull(i)
                val color = when { !r.answered -> Ink; r.results.last() -> Right; else -> Wrong }
                Box(
                    Modifier.weight(1f, fill = false).widthIn(max = 42.dp).fillMaxWidth().height(44.dp)
                        .background(if (!r.answered && i == r.typed.length) SignalYellow else Color.White, RoundedCornerShape(5.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(5.dp)),
                    Alignment.Center,
                ) { Text(c?.toString().orEmpty(), color = color, style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

@Composable
private fun Feedback(vm: GameViewModel, r: Round, q: Question, s: Strings, speak: (String) -> Unit) = Panel {
    val right = r.results.last()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Full(if (right) s.correct else s.solution(named(q.word)), MaterialTheme.typography.titleMedium)
    if (q.kind != QuestionKind.MEANING) Meaning(q.word.translation(vm.language), MaterialTheme.typography.titleSmall)
    Full(q.word.definition)
    if (q.kind != QuestionKind.GAP) {
        Full(q.word.fullSentence)
        Meaning(q.word.sentenceIn(vm.language), MaterialTheme.typography.bodyMedium, quiet)
    }
    if (vm.canSpeak) OutlinedButton({ speak("${named(q.word)}. ${q.word.fullSentence}") }) { Text(s.listen) }
}

@Composable
private fun ColumnScope.RoundResult(vm: GameViewModel, r: Round, s: Strings) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.roundResult(r.results.count { it }, r.results.size), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            ShareButton(shareText(r, s), s)
        }
        Full(s.roundText, MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
        r.questions.zip(r.results).forEach { (q, right) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainer).clickable { vm.openCard(q.word) }.padding(horizontal = 14.dp, vertical = 10.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Icon(if (right) Icons.Filled.Check else Icons.Filled.Close, if (right) s.right else s.wrong, Modifier.background(if (right) Right else Wrong, RoundedCornerShape(6.dp)).padding(3.dp), Color.White)
                Column(Modifier.weight(1f)) {
                    Text(named(q.word), Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
                    Meaning(q.word.translation(vm.language), MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
                }
            }
        }
    }
    Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
        OutlinedButton(vm::closeRound, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.toHome, textAlign = TextAlign.Center) }
        Button(vm::newRound, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.anotherRound, textAlign = TextAlign.Center) }
    }
}
