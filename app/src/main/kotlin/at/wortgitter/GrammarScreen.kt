package at.wortgitter

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import at.wortgitter.core.*

data class GrammarRound(val level: Level, val topic: GrammarTopic?, val questions: List<GrammarQuestion>, val index: Int = 0, val picked: String? = null, val results: List<Boolean> = emptyList()) {
    val question: GrammarQuestion? get() = questions.getOrNull(index)
}

@Composable
internal fun Progress(done: Int, all: Int) = LinearProgressIndicator({ done.toFloat() / all }, Modifier.fillMaxWidth().clearAndSetSemantics {},
    trackColor = MaterialTheme.colorScheme.outlineVariant, drawStopIndicator = {})

/** Level, topics and how much of each is known. */
@Composable
fun GrammarScreen(vm: GameViewModel, s: Strings) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeGrammar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.grammar, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Level.entries.forEach { l -> FilterChip(vm.grammarLevel == l, { vm.chooseGrammarLevel(l) }, { Text("$l") }) }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SignalYellow).clickable { vm.newGrammarRound(null) }.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Full(s.grammarMixed, MaterialTheme.typography.headlineSmall, Ink)
                Full(s.grammarMixedText, MaterialTheme.typography.bodyMedium, Ink)
            }
            vm.grammarTopics().forEach { t ->
                val done = vm.grammarKnown(t); val all = vm.grammarTotal(t)
                Panel(Modifier.clip(RoundedCornerShape(12.dp)).clickable { if (t == GrammarTopic.PREPOSITION) vm.openPrepositions() else vm.newGrammarRound(t) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.grammarTopics.getValue(t), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("$done/$all", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                    Progress(done, all)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun GrammarRoundScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val r = vm.grammarRound ?: return
    val q = r.question
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = if (isSmall()) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeGrammarRound) { Icon(Icons.Filled.Close, s.back) }
            Text(if (vm.dialectOpen) s.dialect else "${if (vm.familiesOpen) s.families else if (vm.prepositionsOpen) s.prepositions else s.grammar} ${r.level}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (q != null) Text("${r.index + 1}/${r.questions.size}", Modifier.padding(end = 8.dp), colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        if (q == null) { GrammarResult(vm, r, s); return@Column }
        Progress(r.results.size, r.questions.size)
        key(r.index) {
            val item = q.item; val picked = r.picked
            val scroll = rememberScrollState()
            LaunchedEffect(picked) { if (picked != null) { withFrameNanos {}; scroll.animateScrollTo(scroll.maxValue) } }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 6.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
                Full(s.grammarTasks.getValue(item.topic), MaterialTheme.typography.titleMedium)
                Panel {
                    Full(item.question, MaterialTheme.typography.titleLarge)
                    vm.grammarMeaning(item)?.let { Full(it, MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant) }
                }
                q.options.forEach { o ->
                    val bg = when { picked == null -> null; o == item.right -> Right; o == picked -> Wrong; else -> null }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg ?: colors.surfaceContainer).border(1.dp, bg ?: colors.outlineVariant, RoundedCornerShape(12.dp))
                            .clickable(enabled = picked == null) { vm.pickGrammar(o) }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                    ) {
                        Text(o, Modifier.weight(1f), if (bg != null) Color.White else colors.onSurface, textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
                        if (bg != null) Icon(if (bg == Right) Icons.Filled.Check else Icons.Filled.Close, null, tint = Color.White)
                    }
                }
                if (picked != null) Panel {
                    Full(if (picked == item.right) s.correct else s.solution(item.right), MaterialTheme.typography.titleMedium)
                    Full(GrammarRules.text(item.rule, vm.language))
                    if (item.detail.isNotEmpty()) Text(item.detail, Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (vm.canSpeak && !vm.dialectOpen) OutlinedButton({ speak(spokenAnswer(item)) }) { Text(s.listen) }
                        ReportButton(vm, "grammar: ${item.key}", s)
                    }
                }
            }
            if (picked != null) Button(vm::nextGrammar, Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 52.dp)) { Text(s.next) }
        }
    }
}

/** "die Äpfel", "er geht" or the whole sentence, without arrows and slashes. */
internal fun spokenAnswer(i: GrammarItem) = when (i.topic) {
    GrammarTopic.CASES, GrammarTopic.ARTICLE, GrammarTopic.PREPOSITION, GrammarTopic.FAMILY_PREFIX -> i.answered
    GrammarTopic.FAMILY_MEANING -> i.question.substringBefore("\n")
    GrammarTopic.PLURAL -> "die ${i.right}"
    GrammarTopic.COMPARISON -> i.right
    else -> "er ${i.right}"
}

@Composable
private fun ColumnScope.GrammarResult(vm: GameViewModel, r: GrammarRound, s: Strings) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        Full(s.roundResult(r.results.count { it }, r.results.size), MaterialTheme.typography.headlineSmall)
        Full(s.grammarDone, MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
        r.questions.zip(r.results).forEach { (q, right) ->
            Row(Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(if (right) Icons.Filled.Check else Icons.Filled.Close, if (right) s.right else s.wrong, Modifier.background(if (right) Right else Wrong, RoundedCornerShape(6.dp)).padding(3.dp), Color.White)
                Text(q.item.answered, Modifier.weight(1f), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
    Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
        OutlinedButton(vm::closeGrammarRound, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(if (vm.prepositionsOpen || vm.familiesOpen || vm.dialectOpen) s.back else s.toTopics, textAlign = TextAlign.Center) }
        Button({ vm.newGrammarRound(r.topic) }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.anotherRound, textAlign = TextAlign.Center) }
    }
}
