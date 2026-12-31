package at.wortgitter

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

/** One line of the page. Only the lines on screen are drawn, because a part can have a hundred words. */
private class Line(val key: String, val first: Boolean = false, val last: Boolean = false, val content: @Composable () -> Unit)

/** Practice, the learner's Bundesland, and all words by where they are used. */
@Composable
fun DialectScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val mine = vm.profile.region; val open = vm.dialectPart
    val lines = remember(vm.dialect, mine, open, s, vm.language) {
        buildList {
            fun part(id: String, title: String, size: Int, rows: () -> List<Pair<String, @Composable () -> Unit>>) {
                if (size == 0) return
                val shown = if (open == id) rows() else emptyList()
                add(Line(id, first = true, last = shown.isEmpty()) { PartTitle(title, open == id, "$size") { vm.dialectPart = if (vm.dialectPart == id) "" else id } })
                shown.forEachIndexed { i, (key, content) -> add(Line("$id $key", last = i == shown.lastIndex) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { if (i > 0) HorizontalDivider(color = colors.outlineVariant); content() }
                }) }
            }
            fun words(id: String, title: String, words: List<DialectWord>) = part(id, title, words.size) { words.map { w -> w.word to @Composable { WordRow(vm, w, s, speak) } } }
            fun region(r: Region) = words(r.code, r.title, vm.dialect.filter { r in it.regions }.sortedBy { it.regions.size })
            mine?.let { region(it) }
            words("official", s.dialectOfficial, vm.dialect.filter { it.official })
            words("everywhere", s.dialectEverywhere, vm.dialect.filter { !it.official && it.regions.isEmpty() })
            val names = Dialect.names(vm.dialect)
            part("names", s.dialectNames, names.size) { names.map { (standard, words) -> standard to @Composable { NameRow(standard, words, s) } } }
            Region.entries.filter { it != mine }.forEach { region(it) }
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeDialect) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.dialect, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        LazyColumn(Modifier.weight(1f), vm.dialectScroll, PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
            item("top") {
                Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
                    RegionButton(mine, s) { vm.chooseRegion(it); vm.dialectPart = it?.code.orEmpty() }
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
                }
            }
            items(lines, { it.key }, { it.first }) { l ->
                val top = if (l.first) 12.dp else 0.dp; val bottom = if (l.last) 12.dp else 0.dp
                // The lines of a part touch each other and look like one panel.
                Box(Modifier.padding(bottom = bottom).fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(top, top, bottom, bottom))
                    .padding(start = 16.dp, end = 16.dp, top = if (l.first) 16.dp else 5.dp, bottom = if (l.last) 16.dp else 5.dp)) { l.content() }
            }
            if (vm.accountsAvailable) item("suggest") {
                Panel {
                    Full(s.suggest, MaterialTheme.typography.titleMedium)
                    Full(s.suggestText)
                    Button({ vm.openReport(DIALECT) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.suggest) }
                }
            }
        }
    }
}

/** The standard German word and what it is called where. */
@Composable
private fun NameRow(standard: String, words: List<DialectWord>, s: Strings) = Column(Modifier.fillMaxWidth()) {
    val colors = MaterialTheme.colorScheme
    Text(standard, Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
    words.forEach { w ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(w.word, Modifier.weight(1f), colors.primary, textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
            Text(where(w, s), Modifier.weight(1f), colors.onSurfaceVariant, textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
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
        Meaning(w.meanings[language], MaterialTheme.typography.bodyMedium)
        if (open) {
            Text("${s.standardGerman}: ${w.standard}", Modifier.fillMaxWidth(), colors.primary, textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(w.sentence, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
                Text("= ${w.standardSentence}", Modifier.fillMaxWidth(), colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            Meaning(w.sentences[language], MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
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
