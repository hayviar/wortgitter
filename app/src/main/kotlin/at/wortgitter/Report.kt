package at.wortgitter

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import at.wortgitter.core.*

/** Lets learners report wrong or offensive content without leaving the app, also without an account. [about] says what is meant. */
@Composable
fun ReportButton(vm: GameViewModel, about: String, s: Strings, label: String? = null) {
    if (!vm.accountsAvailable) return
    if (label != null) IconButton({ vm.openReport(about) }) { Icon(Icons.Filled.Warning, label, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    else TextButton({ vm.openReport(about) }) { Text(s.report) }
}

@Composable
fun ReportScreen(vm: GameViewModel, about: String, s: Strings) {
    var reason by rememberSaveable { mutableStateOf<ReportReason?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<CloudError?>(null) }
    var sent by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeReport) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.report, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            if (sent) {
                Text(s.reportSent, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
                Button(vm::closeReport, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(s.reportClose) }
                return@Column
            }
            // "word: das Brot (news)", "nickname: Lena (uid)": the learner sees only what they chose.
            Full(vm.reportTitle(about), MaterialTheme.typography.titleLarge)
            Panel {
                ReportReason.entries.forEach { r ->
                    Row(Modifier.fillMaxWidth().selectable(reason == r, role = Role.RadioButton) { reason = r }.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        RadioButton(reason == r, null)
                        Text(s.reportReasons.getValue(r), Modifier.weight(1f))
                    }
                }
                OutlinedTextField(note, { note = it.take(Report.NOTE) }, Modifier.fillMaxWidth(), label = { Text(s.reportNote) }, supportingText = { Text(s.reportPrivacy) }, maxLines = 5)
            }
            error?.let { Text(s.errors.getValue(it), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, colors.error) }
            Button({
                sending = true; error = null
                vm.report(about, reason!!, note) { e -> sending = false; error = e; sent = e == null }
            }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = reason != null && !sending) { Text(s.reportSend) }
        }
    }
}

/** The pages exist in German, English and Indonesian. */
internal fun legalPage(base: String, page: String, app: AppLanguage) =
    base.trimEnd('/') + "/$page.html#" + when (app) { AppLanguage.DE -> "de"; AppLanguage.ID -> "id"; else -> "en" }

/** Privacy policy and, if [all], Impressum. Hidden until gradle.properties has the address of the published pages. */
@Composable
fun LegalLinks(vm: GameViewModel, s: Strings, all: Boolean) {
    if (vm.legalUrl.isEmpty()) return
    val uri = LocalUriHandler.current
    @Composable fun link(text: String, page: String) = TextButton({ runCatching { uri.openUri(legalPage(vm.legalUrl, page, vm.profile.app)) } }) { Text(text) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        link(s.privacyPolicy, "datenschutz")
        if (all) link(s.imprint, "impressum")
    }
}
