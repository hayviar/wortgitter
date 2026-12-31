package at.wortgitter

import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.draw.alpha
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import at.wortgitter.core.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as DayStyle

@Composable
fun WortgitterApp(vm: GameViewModel, speak: (String) -> Unit) = AppTheme {
    val s = strings(vm.profile.app)
    val states = rememberSaveableStateHolder()  // the open tab and its position survive another screen on top
    CompositionLocalProvider(LocalLayoutDirection provides if (vm.profile.app == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                vm.levelTest != null -> { BackHandler { vm.closeLevelTest() }; LevelTestScreen(vm, vm.levelTest!!, s) }
                !vm.ready -> Welcome(vm)
                vm.reporting != null -> { BackHandler { vm.closeReport() }; when (vm.reporting) { FEEDBACK -> FeedbackScreen(vm, s); DIALECT -> SuggestScreen(vm, s); else -> ReportScreen(vm, vm.reporting!!, s) } }
                vm.game != null -> { BackHandler { vm.closeGame() }; PlayScreen(vm, s, speak) }
                vm.round != null -> { BackHandler { vm.closeRound() }; QuickScreen(vm, s, speak) }
                vm.speakRound != null -> { BackHandler { vm.closeSpeaking() }; SpeakScreen(vm, s, speak) }
                vm.grammarRound != null -> { BackHandler { vm.closeGrammarRound() }; GrammarRoundScreen(vm, s, speak) }
                vm.familiesOpen -> { BackHandler { vm.closeFamilies() }; FamilyScreen(vm, s, speak) }
                vm.dialectOpen -> { BackHandler { vm.closeDialect() }; DialectScreen(vm, s, speak) }
                vm.prepositionsOpen -> { BackHandler { vm.closePrepositions() }; PrepositionScreen(vm, s) }
                vm.grammarOpen -> { BackHandler { vm.closeGrammar() }; GrammarScreen(vm, s) }
                vm.reading -> { BackHandler { vm.closeText() }; ReadScreen(vm, s, speak) }
                else -> states.SaveableStateProvider("tabs") { Tabs(vm, s) }
            }
        }
        if (vm.reporting == null) vm.card?.let { WordSheet(vm, it, s, speak) }
    }
}

@Composable
private fun Tabs(vm: GameViewModel, s: Strings) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(tab != 0) { tab = 0 }
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                listOf(s.home to Icons.Filled.Home, s.history to Icons.Filled.DateRange, s.words to Icons.AutoMirrored.Filled.List, s.profile to Icons.Filled.Person)
                    .forEachIndexed { i, (label, icon) -> NavigationBarItem(tab == i, { if (tab != i) vm.moved(); tab = i }, { Icon(icon, null) }, label = { Text(label) }) }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> HomeScreen(vm, s)
                1 -> HistoryScreen(vm, s)
                2 -> WordsScreen(vm, s)
                else -> ProfileScreen(vm, s)
            }
        }
    }
}

@Composable
fun Full(t: String, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) =
    Text(t, Modifier.fillMaxWidth(), color, style = style)

/** A single German word or list in a row: placed at the start of the row, which is the right side in Arabic. */
@Composable
fun atStart() = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left

/** The translation of the German text above it. It starts on the same side, also when Arabic is shown in an app that is not in Arabic. */
@Composable
fun Meaning(t: String, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) =
    Text(t, Modifier.fillMaxWidth(), color, textAlign = atStart(), style = style)

@Composable
fun Heading(t: String) = Text(t, Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)).padding(16.dp), Arrangement.spacedBy(10.dp), content = content)

/** The shape of a grid, with solved cells filled. */
@Composable
fun MiniGrid(g: Game, entries: List<Entry>, size: Dp) {
    val open = entries.filter { !it.slot.solved }.flatMap { it.cells }.toSet()
    val solved = entries.filter { it.slot.solved }.flatMap { it.cells }.toSet()
    val rows = (open + solved).maxOf { it.first } + 1; val cols = (open + solved).maxOf { it.second } + 1
    Canvas(Modifier.size(size).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp)).padding(6.dp)) {
        val u = minOf(this.size.width / cols, this.size.height / rows)
        val left = (this.size.width - u * cols) / 2; val top = (this.size.height - u * rows) / 2
        (open + solved).forEach { c ->
            drawRoundRect(if (c in solved) (if (g.finishedAt != null) Color.White else SignalYellow) else Color.White.copy(alpha = .45f),
                Offset(left + u * c.second, top + u * c.first), Size(u * .86f, u * .86f), CornerRadius(u * .15f))
        }
    }
}

@Composable
private fun BigIcon(bright: Boolean = true) {
    Canvas(Modifier.size(52.dp).alpha(if (bright) 1f else .4f).background(Color.Black)) {
        val u = this.size.width / 5
        listOf("....#", ".#.#.", ".....", ".#.#.", "#....").forEachIndexed { r, line -> line.forEachIndexed { c, ch ->
            if (ch == '.') drawRect(Color.White, Offset(u * c + 1, u * r + 1), Size(u - 2, u - 2))
        } }
    }
}

@Composable
private fun SmallIcon() = Canvas(Modifier.size(52.dp).background(Enamel, RoundedCornerShape(6.dp)).padding(5.dp)) {
    val u = this.size.width / 5
    listOf("..#..", "#####", "..#..", "..###", "..#..").forEachIndexed { r, line -> line.forEachIndexed { c, ch ->
        if (ch == '#') drawRoundRect(Color.White, Offset(u * c + 1, u * r + 1), Size(u - 2, u - 2), CornerRadius(u * .15f))
    } }
}

private data class Tile(val title: String, val text: String, val enabled: Boolean = true, val open: () -> Unit)

private class Choice(val title: String, val topic: Topic = Topic.MIXED, val exam: ExamArea? = null, val job: JobArea? = null, val own: OwnList? = null)

/** Small or big puzzle for one topic or word list. It stays open until the puzzle is there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeSheet(vm: GameViewModel, s: Strings, c: Choice, close: () -> Unit) = ModalBottomSheet({ if (!vm.building) close() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Full(c.title, MaterialTheme.typography.titleMedium, MaterialTheme.colorScheme.onSurfaceVariant)
        Full(s.chooseType, MaterialTheme.typography.headlineSmall)
        @Composable fun option(title: String, text: String, icon: @Composable () -> Unit, wait: Boolean, start: () -> Unit) = Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(enabled = !vm.building, onClick = start).padding(14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            icon()
            Column(Modifier.weight(1f)) { Full(title, MaterialTheme.typography.titleLarge); Full(text, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant) }
            if (wait) CircularProgressIndicator(Modifier.size(24.dp))
        }
        option(s.small, s.smallText, { SmallIcon() }, false) { vm.newGame(c.topic, c.exam, c.job, c.own) }
        option(s.big, if (c.own != null) s.bigOwnText else s.bigListText, { BigIcon() }, vm.building) { vm.newBigGame(c.topic, c.exam, c.job, c.own) }
    }
}

@Composable
private fun HomeScreen(vm: GameViewModel, s: Strings) {
    val colors = MaterialTheme.colorScheme
    var choice by remember { mutableStateOf<Choice?>(null) }
    val pick = { c: Choice -> if (vm.bigAllowed) choice = c else vm.newGame(c.topic, c.exam, c.job) }
    choice?.let { TypeSheet(vm, s, it) { choice = null } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Sign(colors.primaryContainer) { Text("Wortgitter ${vm.profile.level}", style = MaterialTheme.typography.headlineMedium) }
        }
        WeekStrip(vm, s)
        vm.history.firstOrNull { it.finishedAt == null && it.slots.all { x -> vm.word(x.word) != null } }?.let { g ->
            Panel(Modifier.clip(RoundedCornerShape(12.dp)).clickable { vm.open(g) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniGrid(g, g.slots.map(vm::entry), 72.dp)
                    Column(Modifier.weight(1f)) {
                        Full(s.resume, MaterialTheme.typography.titleMedium)
                        Full("${s.title(g)} · ${s.solved(g.solvedCount, g.slots.size)}", MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SignalYellow).clickable { vm.newGame(Topic.MIXED) }.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Full(s.newGrid, MaterialTheme.typography.headlineSmall, Ink)
            Full(if (vm.dueCount > 0) s.due(vm.dueCount) else s.newGridText, MaterialTheme.typography.bodyMedium, Ink)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainer).clickable(enabled = vm.bigAllowed && !vm.building) { vm.newBigGame() }.padding(14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            BigIcon(vm.bigAllowed)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Full(s.big, MaterialTheme.typography.titleLarge, if (vm.bigAllowed) colors.onSurface else colors.onSurfaceVariant)
                Full(if (vm.bigAllowed) s.bigText else s.bigLater, MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
            }
            if (vm.building) CircularProgressIndicator(Modifier.size(24.dp))
        }
        listOf(
            Tile(s.quick, s.quickText) { vm.newRound() }, Tile(s.grammar, s.grammarText) { vm.openGrammar() },
            Tile(s.listenGrid, if (vm.canSpeak) s.listenGridText else s.noVoice, vm.canSpeak) { vm.newGame(Topic.MIXED, listen = true) },
            Tile(s.speaking, if (vm.canRecognise) s.speakingText else s.noRecognition, vm.canRecognise) { vm.newSpeaking() },
            Tile(s.families, s.familiesText) { vm.openFamilies() }, Tile(s.dialect, s.dialectText) { vm.openDialect() },
        ).chunked(2).forEach { row -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
            row.forEach { (title, text, enabled, open) ->
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(colors.primaryContainer.copy(alpha = if (enabled) 1f else .6f)).clickable(enabled) { open() }.padding(14.dp), Arrangement.spacedBy(4.dp)) {
                    Full(title, MaterialTheme.typography.titleLarge, Color.White)
                    Full(text, MaterialTheme.typography.bodySmall, Color.White)
                }
            }
        } }
        vm.newsText?.let { t ->
            Panel(Modifier.clip(RoundedCornerShape(12.dp)).clickable { vm.openText() }) {
                Full("${s.newsText} · ${s.date(t.date)}", MaterialTheme.typography.labelMedium, colors.onSurfaceVariant)
                Full(t.title, MaterialTheme.typography.titleLarge)
            }
        }
        Panel(Modifier.clip(RoundedCornerShape(12.dp)).clickable { vm.openRegionNews() }) {
            val region = vm.profile.region; val t = region?.let(vm.regionNews::get)
            Full(listOfNotNull(region?.let { s.regionNews }, region?.title, t?.let { s.date(it.date) }).joinToString(" · ").ifEmpty { s.regionNewsText }, MaterialTheme.typography.labelMedium, colors.onSurfaceVariant)
            Full(t?.title ?: if (region == null) s.regionNews else s.noRegionNews, MaterialTheme.typography.titleLarge)
        }
        if (vm.profile.level == Level.B1) ExamPanel(vm, s, pick)  // the list is for the B1 exam
        JobPanel(vm, s, pick)
        Heading(s.chooseTopic)
        vm.topics.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                pair.forEach { t ->
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(topicColor(t)).clickable { pick(Choice(s.topics.getValue(t), t)) }.padding(14.dp), Arrangement.spacedBy(2.dp)) {
                        Full(s.topics.getValue(t), MaterialTheme.typography.titleSmall, Color.White)
                        val n = vm.newWords(t)
                        Full(s.fresh(n), MaterialTheme.typography.bodySmall, Color.White)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        vm.feedDate?.let { Full(s.feed(it), MaterialTheme.typography.bodySmall, colors.onSurfaceVariant) }
    }
}


@Composable
private fun ExamPanel(vm: GameViewModel, s: Strings, pick: (Choice) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val total = vm.examTotal(ExamArea.ALL); val practised = vm.examPractised(ExamArea.ALL)
    Panel {
        Heading(s.exam)
        Full(s.examPractised(practised, total), MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
        LinearProgressIndicator({ practised.toFloat() / total }, Modifier.fillMaxWidth().clearAndSetSemantics {}, trackColor = colors.primaryContainer.copy(alpha = .2f), drawStopIndicator = {})
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExamArea.entries.forEach { a -> AssistChip({ pick(Choice(if (a == ExamArea.ALL) s.exam else "${s.exam}: ${s.examAreas.getValue(a)}", exam = a)) }, { Text(s.examAreas.getValue(a)) }) }
        }
        Full(s.examNote, MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
    }
}

@Composable
private fun JobPanel(vm: GameViewModel, s: Strings, pick: (Choice) -> Unit) {
    Panel {
        Heading(s.jobs)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JobArea.entries.forEach { j -> AssistChip({ pick(Choice("${s.jobs}: ${s.jobNames.getValue(j)}", job = j)) }, { Text("${s.jobNames.getValue(j)} · ${vm.jobPractised(j)}/${vm.jobTotal(j)}") }) }
        }
    }
}

@Composable
private fun WeekStrip(vm: GameViewModel, s: Strings) {
    val colors = MaterialTheme.colorScheme
    val today = LocalDate.now(); val active = vm.activeDays
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        (6L downTo 0L).map(today::minusDays).forEach { d ->
            val done = d in active
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(d.dayOfWeek.getDisplayName(DayStyle.SHORT, s.locale), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (done) colors.primaryContainer else colors.surfaceContainer)
                    .then(if (d == today) Modifier.border(2.dp, SignalYellow, CircleShape) else Modifier), Alignment.Center) {
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelMedium, color = if (done) Color.White else colors.onSurfaceVariant)
                }
            }
        }
    }
    val streak = Stats.streak(active, today)
    if (streak > 0) Full(s.streak(streak), MaterialTheme.typography.titleSmall)
}

@Composable
private fun HistoryScreen(vm: GameViewModel, s: Strings) {
    val colors = MaterialTheme.colorScheme
    val zone = ZoneId.systemDefault()
    val days = vm.history.filter { g -> g.slots.all { vm.word(it.word) != null } }.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Heading(s.history) }
        if (days.isEmpty() && vm.loaded) item { Full(s.noHistory, color = colors.onSurfaceVariant) }
        days.forEach { (day, games) ->
            item(key = day.toString()) {
                Text(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(s.locale).format(day), Modifier.fillMaxWidth().padding(top = 8.dp),
                    style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
            }
            items(games, key = { it.id }) { g ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainer).clickable { vm.open(g) }.padding(12.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    MiniGrid(g, g.slots.map(vm::entry), 60.dp)
                    Column(Modifier.weight(1f)) {
                        Full("${s.title(g)} · ${g.level}", MaterialTheme.typography.titleSmall)
                        val time = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(g.startedAt).atZone(zone))
                        Full(if (g.finishedAt != null) "$time · ${s.points(g.points)}" else "$time · ${s.openGrid} · ${s.solved(g.solvedCount, g.slots.size)}", MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
                        Text(g.slots.filter { it.solved }.joinToString(", ") { it.word }, Modifier.fillMaxWidth(), textAlign = atStart(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Below this, a list is too short for a grid; from the second number on, it is enough for a big one. */
private const val OWN_MIN = 5
private const val OWN_BIG = 20

@Composable
private fun WordsScreen(vm: GameViewModel, s: Strings) {
    val colors = MaterialTheme.colorScheme
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var choice by remember { mutableStateOf<Choice?>(null) }
    choice?.let { TypeSheet(vm, s, it) { choice = null } }
    val progress = vm.profile.progress
    val met = vm.metWords.sortedWith(compareBy({ progress.getValue(it.text).dueDay }, { it.text }))
    fun mastered(w: Word) = progress.getValue(w.text).box >= Scheduler.MASTERED_BOX
    val own = when (filter) { 2 -> OwnList.DIFFICULT; 3 -> OwnList.SAVED; else -> null }
    val searching = query.isNotBlank()
    val shown = when {
        searching -> remember(query, vm.language) { vm.search(query) }
        own != null -> vm.ownWords(own)
        filter == 1 -> met.filter { progress.getValue(it.text).dueDay <= vm.today }
        filter == 4 -> met.filter(::mastered)
        else -> met
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Heading(s.words)
            OutlinedTextField(query, { query = it.take(30) }, Modifier.fillMaxWidth().padding(vertical = 8.dp), label = { Text(s.search) }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) }, trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Filled.Clear, s.clear) } })
            if (searching) { if (shown.isEmpty()) Full(s.nothingFound, color = colors.onSurfaceVariant); return@item }
            Full(if (met.isEmpty()) s.noWords else s.mastered(met.count(::mastered), met.size), color = colors.onSurfaceVariant)
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) {
                listOf(s.all, s.dueFilter, s.difficultFilter, s.isSaved, s.masteredFilter).forEachIndexed { i, t -> FilterChip(filter == i, { filter = i }, { Text(t) }) }
            }
            if (own != null) {
                val title = s.ownLists.getValue(own)
                if (shown.size < OWN_MIN) Full(if (own == OwnList.DIFFICULT) s.difficultText else s.savedText, MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
                else Button({ if (vm.bigAllowed && shown.size >= OWN_BIG) choice = Choice(title, own = own) else vm.newGame(Topic.MIXED, own = own) }, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp)) { Text(s.practise) }
            }
        }
        items(shown, key = { it.answer }) { w ->
            val p = progress[w.text]
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainer).clickable { vm.openCard(w) }.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(8.dp).fillMaxHeight().background(signColor(w.article)))
                Column(Modifier.weight(1f).padding(12.dp)) {
                    Text(listOfNotNull(w.article, w.text).joinToString(" "), Modifier.fillMaxWidth(), textAlign = atStart(), style = MaterialTheme.typography.titleMedium)
                    Meaning(w.translation(vm.language), MaterialTheme.typography.bodyMedium)
                    Full(p?.let { s.nextReview(it.dueDay - vm.today) } ?: s.notPractised(w.level), MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
                }
                if (vm.isSaved(w)) Icon(BookmarkFilled, s.isSaved, Modifier.padding(end = 12.dp).size(20.dp), colors.primary)
                if (p != null) Row(Modifier.padding(end = 14.dp), Arrangement.spacedBy(3.dp)) {
                    repeat(Scheduler.MASTERED_BOX) { i ->
                        Box(Modifier.size(9.dp).background(if (i < p.box) SignalYellow else colors.surfaceContainerHighest, RoundedCornerShape(2.dp)))
                    }
                }
            }
        }
    }
}

@Composable
private fun Welcome(vm: GameViewModel) {
    var app by remember { mutableStateOf(vm.profile.app) }
    var lang by remember { mutableStateOf(vm.language) }
    var level by remember { mutableStateOf(vm.profile.level) }
    var login by rememberSaveable { mutableStateOf(false) }
    val s = strings(app)
    CompositionLocalProvider(LocalLayoutDirection provides if (app == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(16.dp)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Sign(MaterialTheme.colorScheme.primaryContainer, Modifier.padding(top = 24.dp, bottom = 8.dp)) { Text("Wortgitter $level", style = MaterialTheme.typography.headlineMedium) }
            }
            if (login) {
                BackHandler { login = false }
                AccountForm(vm, s, startWithSignIn = true)
                TextButton({ login = false }) { Text(s.back) }
                return@Column
            }
            Full(s.welcome, MaterialTheme.typography.headlineSmall)
            Full(s.intro)
            AppLanguageChoice(s, app) { app = it }
            LanguageAndLevel(s, lang, level, { lang = it }, { level = it }) { vm.configure(app, lang, level, start = false); vm.startLevelTest() }
            Button({ vm.configure(app, lang, level) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.start) }
            if (vm.accountsAvailable) TextButton({ vm.configure(app, lang, level, start = false); login = true }, Modifier.fillMaxWidth()) { Text(s.haveAccount) }
        }
    }
}

@Composable
fun AppLanguageChoice(s: Strings, app: AppLanguage, onChange: (AppLanguage) -> Unit) {
    Full(s.appLanguage, MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(AppLanguage.DE to "Deutsch", AppLanguage.EN to "English", AppLanguage.AR to "العربية", AppLanguage.UK to "Українська", AppLanguage.ID to "Bahasa Indonesia")
            .forEach { (l, name) -> FilterChip(app == l, { onChange(l) }, { Text(name) }) }
    }
}

@Composable
fun LanguageAndLevel(s: Strings, lang: ClueLanguage, level: Level, onLang: (ClueLanguage) -> Unit, onLevel: (Level) -> Unit, onTest: () -> Unit) {
    Full(s.clueLanguage, MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(lang == ClueLanguage.EN, { onLang(ClueLanguage.EN) }, { Text("English") })
        FilterChip(lang == ClueLanguage.AR, { onLang(ClueLanguage.AR) }, { Text("العربية") })
        FilterChip(lang == ClueLanguage.UK, { onLang(ClueLanguage.UK) }, { Text("Українська") })
        FilterChip(lang == ClueLanguage.ID, { onLang(ClueLanguage.ID) }, { Text("Bahasa Indonesia") })
    }
    Full(s.level, MaterialTheme.typography.titleSmall)
    Column(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
        val colors = MaterialTheme.colorScheme
        Level.entries.forEach { l ->
            val chosen = level == l
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (chosen) colors.secondaryContainer else colors.surfaceContainer)
                    .border(1.dp, if (chosen) colors.primary else colors.outlineVariant, RoundedCornerShape(12.dp))
                    .selectable(chosen, role = Role.RadioButton) { onLevel(l) }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Text(l.name, style = MaterialTheme.typography.titleMedium)
                Text(s.levelTexts.getValue(l), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    OutlinedButton(onTest, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.levelTestOffer, textAlign = TextAlign.Center) }
}
