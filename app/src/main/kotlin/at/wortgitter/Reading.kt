package at.wortgitter

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import android.content.Intent
import at.wortgitter.core.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun Strings.date(iso: String): String = runCatching { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(LocalDate.parse(iso)) }.getOrDefault(iso)

/** The text of the day, or news from the learner's Bundesland. Tapping a sentence shows its translation. */
@Composable
fun ReadScreen(vm: GameViewModel, s: Strings, speak: (String) -> Unit) {
    val t = vm.shownText
    if (vm.canSpeak) DisposableEffect(t) { onDispose { speak("") } }  // stop reading aloud
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeText) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(if (vm.readingRegion) s.regionNews else s.newsText, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            if (vm.readingRegion) RegionButton(vm.profile.region, s, s.chooseRegion, all = false) { vm.chooseRegion(it) }
            if (t != null) key(t) { TextBody(vm, t, s, speak) } else Full(if (vm.profile.region == null) s.regionNewsText else s.noRegionNews)
        }
    }
}

@Composable
private fun TextBody(vm: GameViewModel, t: NewsText, s: Strings, speak: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    var open by remember { mutableStateOf(emptySet<Int>()) }
    var picked by remember { mutableStateOf<Int?>(null) }
    Full(s.date(t.date), MaterialTheme.typography.labelMedium, colors.onSurfaceVariant)
    Full(t.title, MaterialTheme.typography.headlineSmall)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (vm.canSpeak) Button({ speak(t.sentences.joinToString(" ") { it.de }) }) { Text(s.listen) }
        Text(s.tapSentence, Modifier.weight(1f), colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainer).padding(vertical = 6.dp)) {
        t.sentences.forEachIndexed { i, x ->
            Column(Modifier.fillMaxWidth().clickable { open = if (i in open) open - i else open + i }.padding(horizontal = 16.dp, vertical = 7.dp)) {
                Full(x.de)
                if (i in open) Meaning(x.translation(vm.language), MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant)
            }
        }
    }
    val words = remember { vm.textWords(t) }
    if (words.isNotEmpty()) {
        Heading(s.textWords)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            words.forEach { w -> AssistChip({ vm.openCard(w) }, { Text(listOfNotNull(w.article, w.text).joinToString(" ")) }) }
        }
    }
    Heading(s.understood)
    Full(t.question)
    t.options.forEachIndexed { i, o ->
        val bg = when { picked == null -> null; i == t.answer -> Right; i == picked -> Wrong; else -> null }
        Text(o, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg ?: colors.surfaceContainer).border(1.dp, bg ?: colors.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(enabled = picked == null) { picked = i }.padding(horizontal = 16.dp, vertical = 14.dp),
            if (bg != null) Color.White else colors.onSurface, textAlign = atStart(), style = MaterialTheme.typography.titleSmall)
    }
    picked?.let { Full(if (it == t.answer) s.correct else s.solution(t.options[t.answer]), MaterialTheme.typography.titleMedium) }
    Full(s.aiNote, MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
    OutlinedButton({ runCatching { uri.openUri(t.url) } }) { Text(s.readMore) }
    ReportButton(vm, "text: ${t.date} ${t.title}", s)
    Spacer(Modifier.height(10.dp))
}

/** What is shared: only the result, nothing about the person. One square per word: solved alone, with hints, or shown. */
fun shareText(g: Game, s: Strings) = "Wortgitter ${g.level} · ${s.title(g)}\n" +
    g.slots.joinToString("") { if (it.revealed) "🟥" else if (it.hints > 0) "🟨" else "🟩" } + "\n${s.points(g.points)}"

fun shareText(r: Round, s: Strings) = "Wortgitter · ${s.quick}\n" +
    r.results.joinToString("") { if (it) "🟩" else "🟥" } + "\n${s.roundResult(r.results.count { it }, r.results.size)}"

@Composable
fun ShareButton(text: String, s: Strings) {
    val context = LocalContext.current
    IconButton({ runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), s.share)) } }) { Icon(Icons.Filled.Share, s.share) }
}
