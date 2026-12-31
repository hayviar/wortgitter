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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

/** Asks without showing right or wrong; the result lists the answers. */
@Composable
fun LevelTestScreen(vm: GameViewModel, t: LevelTest, s: Strings) {
    val q = t.question
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = if (isSmall()) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeLevelTest) { Icon(Icons.Filled.Close, s.back) }
            Text(s.levelTest, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (q != null) Text("${t.results.size + 1}/${t.questions.size}", Modifier.padding(end = 8.dp), quiet, style = MaterialTheme.typography.labelMedium)
        }
        if (q == null) { LevelResult(vm, t, s); return@Column }
        Progress(t.results.size, t.questions.size)
        key(t.results.size) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
                if (t.results.isEmpty()) Full(s.levelTestText, MaterialTheme.typography.bodyMedium, quiet)
                q.word?.let { w ->
                    val meaning = w.kind == QuestionKind.MEANING
                    Full(if (meaning) s.whatMeans else s.whichFits, MaterialTheme.typography.titleMedium)
                    if (meaning) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Sign(signColor(w.word.article), Modifier.fillMaxWidth()) { Text(named(w.word), style = MaterialTheme.typography.headlineMedium) }
                    } else Asked(w.word.gapSentence, w.word.sentenceIn(vm.language))
                    w.options.forEach { o -> Answer(if (meaning) o.translation(vm.language) else o.text) { vm.answerLevelTest(o == w.word) } }
                }
                q.grammar?.let { g ->
                    Full(s.grammarTasks.getValue(g.item.topic), MaterialTheme.typography.titleMedium)
                    Asked(g.item.question, vm.grammarMeaning(g.item))
                    g.options.forEach { o -> Answer(o) { vm.answerLevelTest(o == g.item.right) } }
                }
            }
        }
        OutlinedButton({ vm.answerLevelTest(false) }, Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 52.dp)) { Text(s.dontKnow) }
    }
}

@Composable
private fun Asked(sentence: String, meaning: String?) = Panel {
    Full(sentence, MaterialTheme.typography.titleLarge)
    meaning?.let { Full(it, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun Answer(text: String, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
    Alignment.CenterStart,
) { Text(text, Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall) }

@Composable
private fun ColumnScope.LevelResult(vm: GameViewModel, t: LevelTest, s: Strings) {
    val colors = MaterialTheme.colorScheme
    val level = t.recommended
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        Full(s.levelRecommended(level), MaterialTheme.typography.headlineSmall)
        Full(s.levelTexts.getValue(level))
        Full(s.levelTestNote, MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
        Level.entries.forEach { l ->
            val results = t.results(l)
            if (results.isNotEmpty()) {
                // The invisible mark keeps the Arabic line right to left, although it begins with "A1".
                Full((if (LocalLayoutDirection.current == LayoutDirection.Rtl) "\u200F" else "") + "$l: ${s.roundResult(results.count { it }, results.size)}", MaterialTheme.typography.titleMedium)
                t.questions.zip(t.results).filter { it.first.level == l }.forEach { (q, right) ->
                    Row(Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Icon(if (right) Icons.Filled.Check else Icons.Filled.Close, if (right) s.right else s.wrong, Modifier.background(if (right) Right else Wrong, RoundedCornerShape(6.dp)).padding(3.dp), Color.White)
                        Column(Modifier.weight(1f)) {
                            val word = q.word
                            Text(if (word == null) q.grammar!!.item.answered else if (word.kind == QuestionKind.MEANING) named(word.word) else word.word.fullSentence,
                                Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
                            if (word?.kind == QuestionKind.MEANING) Meaning(word.word.translation(vm.language), MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
        OutlinedButton(vm::closeLevelTest, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.levelChoose, textAlign = TextAlign.Center) }
        Button({ vm.useLevel(level) }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.levelUse(level), textAlign = TextAlign.Center) }
    }
}
