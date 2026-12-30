package at.wortgitter

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

/** What is opened with [GameViewModel.openReport] to send in a word. It is stored with the reports, like feedback. */
const val DIALECT = "dialect"

/** Practice, the learner's Bundesland, and all words by where they are used. */
@Composable
fun DialectScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val mine = vm.profile.region
    var open by rememberSaveable { mutableStateOf(mine?.code ?: "") }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeDialect) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.dialect, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(vm.dialectScroll).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            RegionButton(mine, s) { vm.chooseRegion(it); open = it?.code ?: "" }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SignalYellow).clickable { vm.newDialectRound() }.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Full(s.prepositionsStart, MaterialTheme.typography.headlineSmall, Ink)
                Full(s.dialectStartText, MaterialTheme.typography.bodyMedium, Ink)
            }
            val (done, all) = vm.dialectProgress()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Progress(done, all) }
                Text("$done/$all", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            Full(s.prepositionsOverview, MaterialTheme.typography.titleMedium)
            @Composable fun part(id: String, title: String, words: List<DialectWord>) = key(id) {
                if (words.isNotEmpty()) Fold(title, open == id, { open = if (open == id) "" else id }, "${words.size}") { words.forEach { key(it.word) { WordRow(vm, it, s, speak) } } }
            }
            @Composable fun region(r: Region) = part(r.code, r.title, vm.dialect.filter { r in it.regions }.sortedBy { it.regions.size })
            mine?.let { region(it) }
            part("official", s.dialectOfficial, vm.dialect.filter { it.official })
            part("everywhere", s.dialectEverywhere, vm.dialect.filter { !it.official && it.regions.isEmpty() })
            val names = remember(vm.dialect) { Dialect.names(vm.dialect) }
            Fold(s.dialectNames, open == "names", { open = if (open == "names") "" else "names" }, "${names.size}") {
                names.forEach { (standard, words) ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(standard, Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
                        words.forEach { w ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(w.word, Modifier.weight(1f), colors.primary, textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
                                Text(where(w, s), Modifier.weight(1f), colors.onSurfaceVariant, textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Region.entries.filter { it != mine }.forEach { region(it) }
            if (vm.accountsAvailable) Panel {
                Full(s.suggest, MaterialTheme.typography.titleMedium)
                Full(s.suggestText)
                Button({ vm.openReport(DIALECT) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.suggest) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun where(w: DialectWord, s: Strings) = if (w.regions.isEmpty()) s.wholeCountry else w.regions.joinToString { it.title }

@Composable
internal fun RegionButton(region: Region?, s: Strings, none: String = s.allRegions, all: Boolean = true, choose: (Region?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton({ menu = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text("${s.myRegion}: ${region?.title ?: none}", Modifier.weight(1f), textAlign = atStart())
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(menu, { menu = false }) {
            ((if (all) listOf(null) else emptyList()) + Region.entries).forEach { r -> DropdownMenuItem({ Text(r?.title ?: s.allRegions) }, { menu = false; choose(r) }) }
        }
    }
}

/** A tap on a word shows the standard German word, an example, where it is used and how it sounds. */
@Composable
private fun WordRow(vm: GameViewModel, w: DialectWord, s: Strings, speak: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    val language = vm.language.ordinal
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 6.dp), Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.word, Modifier.weight(1f), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
            // Rude words are marked in the list too, so that nobody learns them by accident.
            if (w.tone == Tone.RUDE || open && !w.official) Text(s.tones.getValue(w.tone), color = if (w.tone == Tone.RUDE) colors.error else colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        Full(w.meanings[language], MaterialTheme.typography.bodyMedium)
        if (open) {
            Text("${s.standardGerman}: ${w.standard}", Modifier.fillMaxWidth(), colors.primary, textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(w.sentence, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
                Text("= ${w.standardSentence}", Modifier.fillMaxWidth(), colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            Full(w.sentences[language], MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
            Full(listOfNotNull("${s.whereUsed}: ${where(w, s)}", s.official.takeIf { w.official }, s.unchecked.takeIf { !w.checked }).joinToString(" · "), MaterialTheme.typography.labelMedium, colors.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // The voice of the phone speaks standard German, so dialect is not read aloud.
                if (vm.canSpeak && w.official) OutlinedButton({ speak("${w.word}. ${w.sentence}") }) { Text(s.listen) }
                ReportButton(vm, "dialect word: ${w.word}", s)
            }
        }
    }
}

/** Sends in a word from the learner's area. It is only added after a check. */
@Composable
fun SuggestScreen(vm: GameViewModel, s: Strings) {
    var region by rememberSaveable { mutableStateOf(vm.profile.region) }
    var word by rememberSaveable { mutableStateOf("") }
    var meaning by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<CloudError?>(null) }
    var sent by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeReport) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.suggest, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            if (sent) {
                Text(s.reportSent, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
                Button(vm::closeReport, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.reportClose) }
                return@Column
            }
            Full(s.suggestText)
            RegionButton(region, s) { region = it }
            OutlinedTextField(word, { word = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(s.suggestWord) }, singleLine = true)
            OutlinedTextField(meaning, { meaning = it.take(Report.NOTE) }, Modifier.fillMaxWidth(), label = { Text(s.suggestMeaning) }, supportingText = { Text(s.reportPrivacy) }, minLines = 3, maxLines = 6)
            error?.let { Text(s.errors.getValue(it), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.error) }
            Button({
                sending = true; error = null
                vm.report("$DIALECT: ${word.trim()} (${region?.title ?: "Österreich"})", ReportReason.OTHER, meaning) { e -> sending = false; error = e; sent = e == null }
            }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = word.isNotBlank() && meaning.isNotBlank() && !sending) { Text(s.reportSend) }
        }
    }
}
