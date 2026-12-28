package at.wortgitter

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import at.wortgitter.core.*

enum class FeedbackKind { IDEA, PROBLEM, PRAISE }

/** What is opened with [GameViewModel.openReport]. Feedback is stored with the reports, so it needs no rules of its own in Firebase. */
const val FEEDBACK = "feedback"

@Composable
fun FeedbackPanel(vm: GameViewModel, s: Strings) {
    if (!vm.accountsAvailable) return
    Heading(s.feedback)
    Panel {
        Full(s.feedbackText)
        Button({ vm.openReport(FEEDBACK) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.feedbackOpen) }
    }
}

@Composable
fun FeedbackScreen(vm: GameViewModel, s: Strings) {
    var stars by rememberSaveable { mutableIntStateOf(0) }
    var kind by rememberSaveable { mutableStateOf<FeedbackKind?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<CloudError?>(null) }
    var sent by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeReport) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.feedback, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            if (sent) {
                Text(s.feedbackSent, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
                Button(vm::closeReport, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.reportClose) }
                return@Column
            }
            Full(s.feedbackStars, MaterialTheme.typography.titleMedium)
            Row {
                (1..5).forEach { n ->
                    Box(Modifier.size(52.dp).selectable(stars == n, role = Role.RadioButton) { stars = if (stars == n) 0 else n }.semantics { contentDescription = "$n/5" }, Alignment.Center) {
                        Icon(Icons.Filled.Star, null, Modifier.size(38.dp), if (n <= stars) SignalYellow else colors.outlineVariant)
                    }
                }
            }
            Full(s.feedbackAbout, MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedbackKind.entries.forEach { k -> FilterChip(kind == k, { kind = if (kind == k) null else k }, { Text(s.feedbackKinds.getValue(k)) }) }
            }
            OutlinedTextField(note, { note = it.take(Report.NOTE) }, Modifier.fillMaxWidth(), label = { Text(s.feedbackNote) },
                supportingText = { Text("${s.feedbackPrivacy} ${note.length}/${Report.NOTE}") }, minLines = 4, maxLines = 8)
            error?.let { Text(s.errors.getValue(it), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, colors.error) }
            Button({
                sending = true; error = null
                vm.report(listOfNotNull("$FEEDBACK:", kind?.name, "$stars/5".takeIf { stars > 0 }).joinToString(" "), if (kind == FeedbackKind.PROBLEM) ReportReason.MISTAKE else ReportReason.OTHER, note) { e -> sending = false; error = e; sent = e == null }
            }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = (note.isNotBlank() || stars > 0) && !sending) { Text(s.reportSend) }
        }
    }
}
