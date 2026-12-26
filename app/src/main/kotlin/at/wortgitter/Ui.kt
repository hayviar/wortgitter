package at.wortgitter

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

private val Light = lightColorScheme(
    primary = Color(0xFF17324D), onPrimary = Color.White, secondaryContainer = Color(0xFFDCE8F3), onSecondaryContainer = Color(0xFF17324D),
    tertiaryContainer = Color(0xFFF9D88A), onTertiaryContainer = Color(0xFF3D2B00), background = Color(0xFFF4F6F8),
    surface = Color(0xFFF4F6F8), surfaceContainer = Color.White, surfaceContainerLow = Color.White, onSurface = Color(0xFF17212B),
    onSurfaceVariant = Color(0xFF4C5A67), outlineVariant = Color(0xFFC3CDD6), error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFA9CBEB), onPrimary = Color(0xFF0C2236), secondaryContainer = Color(0xFF29445E), onSecondaryContainer = Color(0xFFDCE8F3),
    tertiaryContainer = Color(0xFF7A5A10), onTertiaryContainer = Color(0xFFFFE7B0), background = Color(0xFF10171E),
    surface = Color(0xFF10171E), surfaceContainer = Color(0xFF1C2630), surfaceContainerLow = Color(0xFF1C2630), onSurface = Color(0xFFE5EAEF),
    onSurfaceVariant = Color(0xFFB3C0CC), outlineVariant = Color(0xFF3D4B58), error = Color(0xFFFFB4AB),
)

/** der = blue, die = red, das = green; all dark enough for white text. */
private val ArticleColors = mapOf("der" to Color(0xFF1F5FA8), "die" to Color(0xFFB0343C), "das" to Color(0xFF2B7048))

@Composable
fun WortgitterApp(vm: GameViewModel, speak: (String) -> Unit) {
    val s = strings(vm.language)
    // German text inside the Arabic interface must still run left to right, so direction follows the content.
    val type = Typography().run {
        fun TextStyle.c() = copy(textDirection = TextDirection.Content)
        Typography(headlineSmall = headlineSmall.c(), titleLarge = titleLarge.c(), titleMedium = titleMedium.c(),
            bodyLarge = bodyLarge.c(), bodyMedium = bodyMedium.c(), labelLarge = labelLarge.c(), labelMedium = labelMedium.c())
    }
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, typography = type) {
        CompositionLocalProvider(LocalLayoutDirection provides if (vm.language == ClueLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                if (!vm.ready) Setup(vm, first = true) else Main(vm, s, speak)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Main(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        PrimaryTabRow(tab, containerColor = Color.Transparent) {
            listOf(s.today, s.words, s.settings).forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
        }
        when (tab) {
            0 -> Play(vm, s)
            1 -> WordList(vm, s)
            else -> Setup(vm, first = false)
        }
    }
    vm.card?.let { w ->
        ModalBottomSheet(onDismissRequest = vm::closeCard, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            WordCard(vm, w, s, speak)
        }
    }
}

@Composable
private fun Play(vm: GameViewModel, s: Strings) {
    val grid = vm.grid ?: return
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceBetween) {
            Text(s.solved(vm.slots.count { it.solved }, vm.slots.size), style = MaterialTheme.typography.labelLarge)
            if (vm.streak > 0) Text("🔥 " + s.streak(vm.streak), style = MaterialTheme.typography.labelLarge)
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                // Cells never shrink below a tappable size; a grid that is too tall scrolls to the current word instead.
                val byWidth = minOf(maxWidth / grid.cols, 48.dp)
                val size = maxOf(minOf(byWidth, maxHeight / grid.rows), minOf(byWidth, 33.dp))
                val scroll = rememberScrollState()
                val target = with(LocalDensity.current) { (size * vm.cursor.first + size / 2 - maxHeight / 2).roundToPx() }
                LaunchedEffect(target) { scroll.animateScrollTo(target.coerceAtLeast(0)) }
                Box(Modifier.verticalScroll(scroll)) { Board(vm, grid, size) }
            }
        }
        if (vm.finished) Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Text(s.done, style = MaterialTheme.typography.headlineSmall)
            Text(s.doneText, textAlign = TextAlign.Center)
            Button(vm::newGrid) { Text(s.another) }
        } else {
            ClueBar(vm, s)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Keyboard(vm::type, vm::erase) }
        }
    }
}

@Composable
private fun Board(vm: GameViewModel, grid: Grid, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val current = vm.slots[vm.selected].place.cells()
    val wrong = vm.slots.filter(vm::isWrong).flatMap { it.place.cells() }.toSet()
    val solved = vm.slots.filter { it.solved }.flatMap { it.place.cells() }.toSet()
    Box(Modifier.size(size * grid.cols, size * grid.rows)) {
        grid.solution.keys.forEach { cell ->
            val (r, c) = cell
            val bg = when {
                cell == vm.cursor && !vm.finished -> colors.tertiaryContainer
                cell in current && !vm.finished -> colors.secondaryContainer
                else -> colors.surfaceContainer
            }
            val fg = when (cell) { in solved -> Color(0xFF2B7048).takeIf { !isSystemInDarkTheme() } ?: Color(0xFF8FD6AC); in wrong -> colors.error; else -> colors.onSurface }
            Box(
                Modifier.offset(size * c, size * r).size(size).padding(1.dp).clip(RoundedCornerShape(5.dp)).background(bg)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(5.dp)).clickable { vm.tap(cell) }
                    .semantics { contentDescription = "${r + 1}/${c + 1} ${vm.letters[cell] ?: ""}" },
                Alignment.Center,
            ) {
                grid.placements.firstOrNull { it.row == r && it.col == c }?.let {
                    Text("${it.number}", Modifier.align(Alignment.TopStart).padding(start = 3.dp), fontSize = 9.sp, lineHeight = 11.sp, color = if (bg == colors.tertiaryContainer) colors.onTertiaryContainer else colors.onSurfaceVariant)
                }
                Text(vm.letters[cell]?.toString() ?: "", fontSize = (size.value * .5f).sp, fontWeight = FontWeight.SemiBold,
                    color = if (bg == colors.tertiaryContainer && cell !in wrong) colors.onTertiaryContainer else fg)
            }
        }
    }
}

@Composable
private fun ClueBar(vm: GameViewModel, s: Strings) {
    val slot = vm.slots[vm.selected]
    val ladder = vm.ladder(slot)
    val small = LocalConfiguration.current.screenHeightDp < 700
    val scroll = rememberScrollState()
    LaunchedEffect(vm.selected, slot.hints) {
        if (slot.hints == 0) scroll.scrollTo(0) else { withFrameNanos {}; scroll.animateScrollTo(scroll.maxValue) }  // show the newest hint
    }
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${slot.place.number} ${if (slot.place.across) s.across else s.down}" + if (slot.word.trendTopic != null) " · ${s.trending}" else "",
                    Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val back = if (vm.language == ClueLanguage.AR) "›" else "‹"
                val fwd = if (vm.language == ClueLanguage.AR) "‹" else "›"
                TextButton({ vm.step(-1) }) { Text(back, fontSize = 22.sp) }
                TextButton({ vm.step(1) }) { Text(fwd, fontSize = 22.sp) }
            }
            Column(Modifier.heightIn(max = if (small) 84.dp else 150.dp).verticalScroll(scroll), Arrangement.spacedBy(4.dp)) {
                Text(Clues.clue(slot.word, slot.stage, vm.language), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                ladder.take(slot.hints).forEach { h ->
                    Text(s.hints.getValue(h), Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Clues.text(slot.word, h, vm.language), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(vm::hint, enabled = !slot.solved && slot.hints < ladder.size) {
                    Text(if (slot.hints < ladder.size) "${s.hint} ${slot.hints}/${ladder.size}" else s.moreHints)
                }
                TextButton(vm::reveal, enabled = !slot.solved) { Text(s.reveal) }
            }
        }
    }
}

@Composable
private fun Keyboard(type: (Char) -> Unit, erase: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val keyHeight = if (LocalConfiguration.current.screenHeightDp < 700) 40.dp else 46.dp
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(5.dp)) {
        listOf("QWERTZUIOPÜ", "ASDFGHJKLÖÄ", "YXCVBNMẞ⌫").forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.weight(if (k == '⌫') 2f else 1f).height(keyHeight).clip(RoundedCornerShape(6.dp)).background(colors.surfaceContainer)
                            .clickable { if (k == '⌫') erase() else type(k) }.semantics { contentDescription = if (k == '⌫') "Löschen" else "Taste $k" },
                        Alignment.Center,
                    ) { Text("$k", fontSize = 18.sp, color = colors.onSurface) }
                }
            }
        }
    }
}

@Composable
private fun WordCard(vm: GameViewModel, w: Word, s: Strings, speak: (String) -> Unit) {
    var result by remember(w) { mutableStateOf<Boolean?>(null) }
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        if (vm.quiz) {
            Text(s.whichArticle, style = MaterialTheme.typography.titleMedium)
            Text("___ ${w.text}", style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ArticleColors.forEach { (a, c) ->
                    Button({ result = vm.answerArticle(a) }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(c, Color.White)) { Text(a) }
                }
            }
            return@Column
        }
        result?.let { Text(if (it) s.correct else s.wrongArticle(w.article!!), style = MaterialTheme.typography.titleMedium) }
        // "die Gefahr" is German, so it reads left to right in the Arabic interface too.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            w.article?.let {
                Text(it, Modifier.background(ArticleColors.getValue(it), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp), Color.White, style = MaterialTheme.typography.titleLarge)
            }
            Text(w.text, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            OutlinedButton({ speak("${w.article.orEmpty()} ${w.text}. ${w.fullSentence}") }) { Text(s.listen) }
        }
        }
        Full(w.form, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
        Full(w.translation(vm.language), MaterialTheme.typography.titleMedium)
        Full(w.definition)
        HorizontalDivider()
        Full(w.fullSentence)
        Full(w.sentenceIn(vm.language), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (w.synonyms.isNotEmpty()) {
            Full(s.synonyms, MaterialTheme.typography.labelMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            Full(w.synonyms.joinToString(", "))
        }
        w.trendTopic?.let { topic ->
            HorizontalDivider()
            Full(s.trending, MaterialTheme.typography.labelMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            Full(topic)
            w.trendUrl?.let { url -> OutlinedButton({ runCatching { uri.openUri(url) } }) { Text(s.readMore) } }
        }
        Button(vm::closeCard, Modifier.fillMaxWidth()) { Text(s.next) }
    }
}

@Composable
private fun Full(t: String, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) =
    Text(t, Modifier.fillMaxWidth(), color, style = style)

@Composable
private fun WordList(vm: GameViewModel, s: Strings) {
    val met = vm.lexicon.filter { it.text in vm.progress }.sortedBy { vm.progress.getValue(it.text).dueDay }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Text(if (met.isEmpty()) s.noWords else s.mastered(met.count { vm.progress.getValue(it.text).box >= Scheduler.MASTERED_BOX }, met.size),
                Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
        items(met, key = { it.answer }) { w ->
            Column(Modifier.fillMaxWidth().clickable { vm.openCard(w) }.padding(vertical = 10.dp)) {
                Full(listOfNotNull(w.article, w.text).joinToString(" "), MaterialTheme.typography.titleMedium)
                Full(w.translation(vm.language), MaterialTheme.typography.bodyMedium)
                Full(s.nextReview(vm.progress.getValue(w.text).dueDay - vm.today), MaterialTheme.typography.labelMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun Setup(vm: GameViewModel, first: Boolean) {
    var lang by remember { mutableStateOf(vm.language) }
    var level by remember { mutableStateOf(vm.level) }
    val s = strings(lang)
    fun changed() { if (!first) vm.configure(lang, level) }
    CompositionLocalProvider(LocalLayoutDirection provides if (lang == ClueLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(Modifier.fillMaxSize().then(if (first) Modifier.safeDrawingPadding() else Modifier).verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(16.dp)) {
            if (first) {
                Full(s.welcome, MaterialTheme.typography.headlineSmall)
                Full(s.intro)
            }
            Full(s.clueLanguage, MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(lang == ClueLanguage.EN, { lang = ClueLanguage.EN; changed() }, { Text("English") })
                FilterChip(lang == ClueLanguage.AR, { lang = ClueLanguage.AR; changed() }, { Text("العربية") })
            }
            Full(s.level, MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Level.entries.forEach { l -> FilterChip(level == l, { level = l; changed() }, { Text(l.name) }) }
            }
            if (first) Button({ vm.configure(lang, level) }, Modifier.fillMaxWidth()) { Text(s.start) }
            else {
                Full(s.levelNote, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
                Full(s.feed(vm.feedDate), MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
