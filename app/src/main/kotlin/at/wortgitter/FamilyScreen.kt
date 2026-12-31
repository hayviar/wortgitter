package at.wortgitter

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

/** Practice for one level, the prefixes, and all verb families to look up. */
@Composable
fun FamilyScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf("") }
    val language = vm.language.ordinal
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeFamilies) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.families, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(vm.familyScroll).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Level.entries.forEach { l -> FilterChip(vm.grammarLevel == l, { vm.chooseGrammarLevel(l) }, { Text("$l") }) }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SignalYellow).clickable { vm.newGrammarRound(null) }.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Full(s.prepositionsStart, MaterialTheme.typography.headlineSmall, Ink)
                Full(s.prepositionsStartText, MaterialTheme.typography.bodyMedium, Ink)
            }
            val (done, all) = vm.familyProgress()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Progress(done, all) }
                Text("$done/$all", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            Full(s.prepositionsOverview, MaterialTheme.typography.titleMedium)
            Fold(s.familyPrefixes, open == "~", { open = if (open == "~") "" else "~" }) {
                Full(GrammarRules.text("FAM_SPLIT", vm.language), MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
                vm.families.prefixes.forEach { p ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${p.text}-", Modifier.width(72.dp), colors.primary, style = MaterialTheme.typography.titleSmall)
                        Text(p.meanings[language], Modifier.weight(1f), textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider()
                Full(GrammarRules.text("FAM_FIXED", vm.language), MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
                Full(GrammarRules.text("FAM_BOTH", vm.language), MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
            }
            vm.families.all.forEach { f -> key(f.base) { Fold(f.base, open == f.base, { open = if (open == f.base) "" else f.base }, "${f.verbs.size}") { FamilyRows(vm, f, s, speak) } } }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** A panel that shows its content after a tap on the title. */
@Composable
private fun Fold(title: String, open: Boolean, toggle: () -> Unit, note: String = "", content: @Composable ColumnScope.() -> Unit) = Panel {
    PartTitle(title, open, note, toggle)
    if (open) content()
}

@Composable
internal fun PartTitle(title: String, open: Boolean, note: String, toggle: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { toggle() }.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), textAlign = atStart(), style = MaterialTheme.typography.titleMedium)
        Text(note, Modifier.padding(horizontal = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
    }

/** The verbs of a family. A tap on one shows its forms and an example for each meaning. [current] is the word whose card is open. */
@Composable
internal fun FamilyRows(vm: GameViewModel, f: Family, s: Strings, speak: (String) -> Unit, current: String = "") {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable(f.base) { mutableStateOf("") }
    // For the word whose card is open, the card shows one meaning only, so further ones are listed here.
    f.verbs.filter { (verb, all) -> verb != current || all.size > 1 }.entries.forEachIndexed { row, (verb, all) ->
        if (row > 0) HorizontalDivider(color = colors.outlineVariant)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { open = if (open == verb) "" else verb }.padding(vertical = 6.dp), Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(marked("[${all[0].prefix}]${f.base}"), Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
                    if (open != verb) all.forEachIndexed { i, m -> Meaning(number(i, all) + m.meanings[vm.language.ordinal], MaterialTheme.typography.bodyMedium) }
                }
                Text("${all.minOf { it.level }}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
            if (open == verb) all.forEachIndexed { i, m ->
                Meaning(number(i, all) + m.meanings[vm.language.ordinal], MaterialTheme.typography.bodyMedium)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (m.use.isNotEmpty()) Text(m.use, Modifier.fillMaxWidth(), colors.primary, style = MaterialTheme.typography.bodyMedium)
                    Text(m.forms, Modifier.fillMaxWidth(), colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Text(marked(m.marked), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
                }
                Meaning(m.sentences[vm.language.ordinal], MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
                if (vm.canSpeak) OutlinedButton({ speak("$verb. ${m.sentence}") }) { Text(s.listen) }
            }
        }
    }
}

private fun number(i: Int, all: List<Member>) = if (all.size > 1) "${i + 1}. " else ""

/** The part in [brackets] stands out. */
@Composable
private fun marked(text: String): AnnotatedString {
    val style = SpanStyle(MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    return buildAnnotatedString {
        append(text.substringBefore("[")); withStyle(style) { append(text.substringAfter("[").substringBefore("]")) }; append(text.substringAfter("]"))
    }
}
