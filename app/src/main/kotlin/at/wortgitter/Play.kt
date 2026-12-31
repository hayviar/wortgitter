package at.wortgitter

import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

@Composable
internal fun isSmall() = LocalConfiguration.current.screenHeightDp < 700

/** A phone on its side: too low for the grid above the keyboard. */
@Composable
internal fun isFlat() = LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp > it.screenHeightDp }

@Composable
fun PlayScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val g = vm.game ?: return
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = if (isSmall()) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeGame) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.title(g), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(s.solved(g.solvedCount, g.slots.size), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isFlat()) Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
            GridPane(vm, s, Modifier.weight(1f).fillMaxHeight().padding(bottom = 8.dp))
            if (vm.finished) Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Result(vm, g, s) } else Column(Modifier.weight(1f)) {
                CluePanel(vm, s, speak, Modifier.weight(1f))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Keyboard(vm::type, vm::erase) }
            }
        } else {
            GridPane(vm, s, Modifier.fillMaxWidth().weight(1f))
            if (vm.finished) Result(vm, g, s) else {
                CluePanel(vm, s, speak)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Keyboard(vm::type, vm::erase) }
            }
        }
    }
}

@Composable
private fun GridPane(vm: GameViewModel, s: Strings, modifier: Modifier) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(8.dp), Alignment.Center,
        ) {
            val cells = vm.entries.flatMap { it.cells }
            val rows = cells.maxOf { it.first } + 1; val cols = cells.maxOf { it.second } + 1
            // The whole grid is shown if its cells stay large enough to read and tap. Otherwise it scrolls to the current
            // word, and arrows show that there is more.
            val byWidth = minOf(maxWidth / cols, 50.dp)
            val size = maxOf(minOf(byWidth, maxHeight / rows), minOf(byWidth, 26.dp))
            val scroll = rememberScrollState()
            val word = vm.entries.getOrNull(vm.selected)?.cells.orEmpty().map { it.first } + vm.cursor.first
            val (first, last) = if (size * (word.max() - word.min() + 1) <= maxHeight) word.min() to word.max() else vm.cursor.first to vm.cursor.first
            val target = with(LocalDensity.current) { (size * (first + last + 1) / 2 - maxHeight / 2).roundToPx() }
            LaunchedEffect(target) { scroll.animateScrollTo(target.coerceAtLeast(0)) }
            Box(Modifier.verticalScroll(scroll)) { Board(vm, size, rows, cols) }
            val scope = rememberCoroutineScope()
            @Composable fun more(icon: ImageVector, label: String, to: Int) = FilledIconButton({ scope.launch { scroll.animateScrollTo(to) } }, Modifier.size(40.dp),
                colors = IconButtonDefaults.filledIconButtonColors(SignalYellow, Ink)) { Icon(icon, label) }
            if (scroll.canScrollBackward) Box(Modifier.align(Alignment.TopEnd)) { more(Icons.Filled.KeyboardArrowUp, s.gridUp, 0) }
            if (scroll.canScrollForward) Box(Modifier.align(Alignment.BottomEnd)) { more(Icons.Filled.KeyboardArrowDown, s.gridDown, scroll.maxValue) }
        }
    }

@Composable
private fun Result(vm: GameViewModel, g: Game, s: Strings) = Column(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp), Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s.done, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        ShareButton(shareText(g, s), s)
        Text(s.points(g.points), Modifier.background(SignalYellow, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp), Ink, style = MaterialTheme.typography.titleMedium)
    }
    Full(s.doneText, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(vm::closeGame, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(s.toHome) }
        Button({ vm.another(g) }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !vm.building) {
            if (vm.building) CircularProgressIndicator(Modifier.size(24.dp)) else Text(s.another)
        }
    }
}

@Composable
private fun Board(vm: GameViewModel, size: Dp, rows: Int, cols: Int) {
    val entries = vm.entries
    val numbers = entries.associate { (it.slot.row to it.slot.col) to it.slot.number }
    val current = entries.getOrNull(vm.selected)?.cells.orEmpty().toSet()
    val wrong = entries.filter(vm::isWrong).flatMap { it.cells }.toSet()
    val solved = entries.filter { it.slot.solved }.flatMap { it.cells }.toSet()
    val big = vm.game?.big == true
    Box(Modifier.size(size * cols, size * rows).then(if (big) Modifier.background(Color.Black) else Modifier)) {
        entries.flatMap { it.cells }.distinct().forEach { cell ->
            key(cell) {
                val (r, c) = cell
                val bg by animateColorAsState(when {
                    vm.finished -> Color.White
                    cell == vm.cursor -> SignalYellow
                    cell in current && cell in solved -> Color(0xFFA6D8CF)
                    cell in current -> Color(0xFFBFD2F7)
                    cell in solved -> Color(0xFFD5F0D8)
                    else -> Color.White
                }, label = "cell")
                val fg = when { cell in wrong -> Color(0xFFB3282D); cell in solved -> Enamel; else -> Ink }
                Box(
                    Modifier.offset(size * c, size * r).size(size).padding(if (big) .75.dp else 1.5.dp).clip(RoundedCornerShape(if (big) 0.dp else 4.dp)).background(bg).clickable { vm.tap(cell) }
                        .semantics { contentDescription = "${r + 1}/${c + 1} ${vm.letters[cell] ?: ""}" },
                    Alignment.Center,
                ) {
                    numbers[cell]?.let { Text("$it", Modifier.align(Alignment.TopStart).padding(start = 3.dp), Color(0xFF4B5872), fontFamily = Sofia, fontSize = (size.value * .24f).sp, lineHeight = (size.value * .28f).sp) }
                    Text(vm.letters[cell]?.toString() ?: "", color = fg, fontFamily = Sofia, fontSize = (size.value * .58f).sp, lineHeight = (size.value * .7f).sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** What to do with a clue that is only in German. */
private fun task(slot: GameSlot, listening: Boolean, s: Strings) = when {
    listening || slot.solved || slot.stage == ClueStage.TRANSLATION -> ""
    slot.stage == ClueStage.GAP -> " · ${s.whichMissing}"
    else -> " · ${s.whichMeant}"
}

@Composable
private fun CluePanel(vm: GameViewModel, s: Strings, speak: (String) -> Unit, modifier: Modifier = Modifier) {
    val e = vm.entries.getOrNull(vm.selected) ?: return
    val slot = e.slot
    val ladder = vm.ladder(e)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val scroll = rememberScrollState()
    LaunchedEffect(vm.selected, slot.hints) {
        if (slot.hints == 0) scroll.scrollTo(0) else { withFrameNanos {}; scroll.animateScrollTo(scroll.maxValue) }  // show the newest hint
    }
    Column(modifier.fillMaxWidth().padding(top = if (isFlat()) 0.dp else 8.dp, bottom = 8.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)).padding(start = 14.dp, end = 4.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${slot.number} ${if (slot.across) s.across else s.down}${task(slot, vm.listening, s)}" + if (e.word.trendTopic != null) " · ${s.trending}" else "", Modifier.weight(1f), quiet, style = MaterialTheme.typography.labelMedium)
            IconButton({ vm.step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, s.previous) }
            IconButton({ vm.step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, s.following) }
        }
        Column((if (isFlat()) Modifier.weight(1f) else Modifier.heightIn(max = if (isSmall()) 84.dp else 150.dp)).padding(end = 10.dp).verticalScroll(scroll), Arrangement.spacedBy(3.dp)) {
            if (vm.listening) {
                LaunchedEffect(vm.selected) { if (!slot.solved) speak(spoken(e.word)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button({ speak(spoken(e.word)) }, Modifier.heightIn(min = 48.dp)) { Text(s.listen) }
                    TextButton(vm::readInstead, Modifier.heightIn(min = 48.dp)) { Text(s.noSound) }
                }
                if (slot.hints == 0) Full(s.listenWrite, color = quiet)
            } else {
                Full(Clues.clue(e.word, slot.stage, vm.language), MaterialTheme.typography.titleLarge)
                Clues.description(e.word, slot.stage)?.let { Full(it, color = quiet) }
                // Often several words fit the gap. The translation tells which one is meant.
                if (slot.stage == ClueStage.GAP) Meaning(e.word.sentenceIn(vm.language), color = quiet)
            }
            ladder.take(slot.hints).forEach { h ->
                Full(s.hints.getValue(h), MaterialTheme.typography.labelSmall, quiet)
                Full(Clues.text(e.word, h, vm.language))
            }
        }
        if (slot.solved) TextButton({ vm.openCard(e.word) }, Modifier.offset(x = (-12).dp)) { Text(s.showWord) }
        else Row(Modifier.offset(x = (-12).dp)) {
            TextButton(vm::hint, enabled = slot.hints < ladder.size) {
                Text(if (slot.hints < ladder.size) "${s.hint} ${slot.hints}/${ladder.size}" else s.moreHints)
            }
            TextButton(vm::reveal) { Text(s.reveal) }
        }
    }
}

@Composable
internal fun Keyboard(type: (Char) -> Unit, erase: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val keyHeight = if (isSmall()) 40.dp else 48.dp
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(5.dp)) {
        listOf("QWERTZUIOPÜ", "ASDFGHJKLÖÄ", "YXCVBNMẞ⌫").forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
                row.forEach { k ->
                    val back = k == '⌫'
                    Box(
                        Modifier.weight(if (back) 2f else 1f).height(keyHeight).clip(RoundedCornerShape(7.dp)).background(if (back) colors.surfaceContainerHighest else colors.surfaceContainer)
                            .clickable { if (back) erase() else type(k) }.semantics { contentDescription = if (back) "Löschen" else "Taste $k" },
                        Alignment.Center,
                    ) { Text("$k", fontSize = 21.sp, color = colors.onSurface, fontFamily = if (back) null else Sofia, fontWeight = FontWeight.Medium) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordSheet(vm: GameViewModel, w: Word, s: Strings, speak: (String) -> Unit) =
    ModalBottomSheet(vm::closeCard, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        var result by remember(w) { mutableStateOf<Boolean?>(null) }
        val uri = LocalUriHandler.current
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            // German, so it reads left to right in the Arabic interface too.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Sign(if (vm.quiz) NoArticle else signColor(w.article), Modifier.fillMaxWidth()) {
                    Text(if (vm.quiz) "___ ${w.text}" else listOfNotNull(w.article, w.text).joinToString(" "), style = MaterialTheme.typography.headlineMedium)
                }
            }
            if (vm.quiz) {
                Full(s.whichArticle, MaterialTheme.typography.titleMedium)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ArticleColors.forEach { (a, c) ->
                            Button({ result = vm.answerArticle(a) }, Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(c, Color.White)) { Text(a, style = MaterialTheme.typography.titleMedium) }
                        }
                    }
                }
                return@Column
            }
            result?.let { Full(if (it) s.correct else s.wrongArticle(w.article!!), MaterialTheme.typography.titleMedium) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(w.translation(vm.language), Modifier.weight(1f).padding(end = 12.dp), textAlign = atStart(), style = MaterialTheme.typography.titleLarge)
                if (vm.canSpeak) OutlinedButton({ speak("${w.article.orEmpty()} ${w.text}. ${w.fullSentence}") }) { Text(s.listen) }
                val saved = vm.isSaved(w)
                IconToggleButton(saved, { vm.toggleSaved(w) }) {
                    Icon(if (saved) BookmarkFilled else BookmarkOutline, if (saved) s.isSaved else s.save, Modifier.size(28.dp), if (saved) MaterialTheme.colorScheme.primary else quiet)
                }
            }
            val verb = w.kind == "verb"
            if (!verb) WordForms(w, s)
            Full(w.definition)
            HorizontalDivider()
            Full(w.fullSentence, MaterialTheme.typography.titleSmall)
            Meaning(w.sentenceIn(vm.language), color = quiet)
            if (verb) WordForms(w, s)  // the tables are long, so they come after the example
            vm.families.takeIf { verb }?.of(w.text)?.let { f ->
                HorizontalDivider()
                Full("${s.families}: ${f.base}", MaterialTheme.typography.labelMedium, quiet)
                FamilyRows(vm, f, s, speak, w.text)
            }
            if (w.synonyms.isNotEmpty()) {
                HorizontalDivider()
                Full(s.synonyms, MaterialTheme.typography.labelMedium, quiet)
                Full(w.synonyms.joinToString(", "))
            }
            w.trendTopic?.let { topic ->
                HorizontalDivider()
                Full(s.trending, MaterialTheme.typography.labelMedium, quiet)
                Full(topic)
                w.trendUrl?.let { url -> OutlinedButton({ runCatching { uri.openUri(url) } }) { Text(s.readMore) } }
            }
            ReportButton(vm, "word: ${listOfNotNull(w.article, w.text).joinToString(" ")}" + if (w.trendTopic != null) " (news)" else "", s)
            Button(vm::closeCard, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.next) }
        }
    }
