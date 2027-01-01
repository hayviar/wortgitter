package at.wortgitter

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import at.wortgitter.core.*
import java.time.LocalDate

@Composable
fun ProfileScreen(vm: GameViewModel, s: Strings) = Column(
    Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp),
) {
    if (vm.accountsAvailable) {
        Heading(s.account)
        Panel { if (vm.account == null) AccountForm(vm, s, startWithSignIn = false) else SignedIn(vm, vm.account!!, s) }
        vm.account?.let { a ->
            Heading(s.ranking)
            Panel { Ranking(vm, a, s) }
        }
    }
    Heading(s.settings)
    Panel {
        AppLanguageChoice(s, vm.profile.app) { vm.configure(app = it) }
        LanguageAndLevel(s, vm.language, vm.profile.level, { vm.configure(language = it) }, { vm.configure(level = it) }, vm::startLevelTest)
        ReminderSetting(s)
        val context = androidx.compose.ui.platform.LocalContext.current
        if (remember { WordWidget.canAdd(context) }) Panel {
            Full(s.widget, MaterialTheme.typography.titleMedium)
            Full(s.widgetText, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({ WordWidget.add(context) }) { Text(s.widgetAdd) }
        }
        Export(vm, s)
        Full(s.feed(vm.feedDate), MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    FeedbackPanel(vm, s)
    LegalLinks(vm, s, all = true)
    Text("Wortgitter ${BuildConfig.VERSION_NAME}", Modifier.fillMaxWidth(), MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodySmall)
}

/** Everything the app knows about the learner, as a file they choose the place for (GDPR Art. 15 and 20). */
@Composable
private fun Export(vm: GameViewModel, s: Strings) {
    var ok by remember { mutableStateOf<Boolean?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(uri) { ok = it }
    }
    Full(s.exportText, MaterialTheme.typography.bodyMedium)
    OutlinedButton({ ok = null; pick.launch("wortgitter-${LocalDate.now()}.json") }) { Text(s.export) }
    ok?.let {
        Text(if (it) s.exported else s.errors.getValue(CloudError.OTHER), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            if (it) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Status(vm: GameViewModel, s: Strings) {
    if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    vm.cloudError?.let { Text(s.errors.getValue(it), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.error) }
}

@Composable
private fun PasswordField(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))

@Composable
fun AccountForm(vm: GameViewModel, s: Strings, startWithSignIn: Boolean) {
    var signIn by rememberSaveable { mutableStateOf(startWithSignIn) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }  // never written to saved state
    var resetSent by remember { mutableStateOf(false) }
    var oldEnough by rememberSaveable { mutableStateOf(false) }  // only asked, never stored
    Full(s.accountText)
    OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text(s.email) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
    PasswordField(password, s.password) { password = it }
    if (!signIn) Row(Modifier.fillMaxWidth().toggleable(oldEnough, role = Role.Checkbox) { oldEnough = it }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Checkbox(oldEnough, null)
        Text(s.ageCheck, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
    Status(vm, s)
    if (resetSent) Full(s.resetSent)
    Button({ resetSent = false; if (signIn) vm.signIn(email, password) else vm.signUp(email, password) }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = !vm.busy && email.isNotBlank() && password.isNotEmpty() && (signIn || oldEnough)) { Text(if (signIn) s.signIn else s.signUp) }
    TextButton({ signIn = !signIn; vm.cloudError = null }) { Text(if (signIn) s.toSignUp else s.toSignIn) }
    if (signIn) TextButton({ vm.sendPasswordReset(email) { resetSent = true } }, enabled = !vm.busy && email.isNotBlank()) { Text(s.forgot) }
    else {
        Full(s.privacy, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
        LegalLinks(vm, s, all = false)
    }
}

@Composable
private fun SignedIn(vm: GameViewModel, a: Account, s: Strings) {
    var deleting by remember { mutableStateOf(false) }
    Full(s.signedInAs, MaterialTheme.typography.labelMedium, MaterialTheme.colorScheme.onSurfaceVariant)
    Full(a.email, MaterialTheme.typography.titleMedium)
    if (!a.confirmed) {
        var sent by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().background(SignalYellow, RoundedCornerShape(8.dp)).padding(start = 14.dp, end = 14.dp, top = 12.dp), Arrangement.spacedBy(4.dp)) {
            Full(s.confirmTitle, MaterialTheme.typography.titleSmall, Ink)
            Full(if (sent) s.confirmSent else s.confirmText, MaterialTheme.typography.bodyMedium, Ink)
            TextButton({ sent = false; vm.resendConfirmation { sent = true } }, Modifier.offset(x = (-12).dp), enabled = !vm.busy,
                colors = ButtonDefaults.textButtonColors(contentColor = Ink, disabledContentColor = Ink.copy(alpha = .5f))) { Text(s.confirmAgain) }
        }
    }
    Status(vm, s)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(vm::sync, enabled = !vm.busy) { Text(s.syncNow) }
        OutlinedButton(vm::signOut, enabled = !vm.busy) { Text(s.signOut) }
    }
    TextButton({ deleting = true }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
    if (deleting) {
        var password by remember { mutableStateOf("") }
        AlertDialog({ deleting = false }, title = { Text(s.delete) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(s.deleteText); PasswordField(password, s.password) { password = it } } },
            confirmButton = { TextButton({ deleting = false; vm.deleteAccount(password) }, enabled = password.isNotEmpty()) { Text(s.delete, color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ deleting = false }) { Text(s.cancel) } })
    }
}

@Composable
private fun Ranking(vm: GameViewModel, a: Account, s: Strings) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    if (vm.profile.nickname.isEmpty()) {
        var name by rememberSaveable { mutableStateOf("") }
        Full(s.rankingText)
        OutlinedTextField(name, { name = it.take(20) }, Modifier.fillMaxWidth(), label = { Text(s.nickname) }, supportingText = { Text(s.nicknameRule) }, singleLine = true)
        Button({ vm.configure(nickname = name.trim()); vm.sync() }, enabled = Nickname.isValid(name.trim())) { Text(s.join) }
    }
    LaunchedEffect(vm.syncs, a.uid) { vm.showRanking() }
    val rows = vm.ranking ?: return
    if (rows.isEmpty()) Full(s.rankingEmpty, color = quiet)
    rows.forEachIndexed { i, r ->
        val me = r.uid == a.uid
        Row(Modifier.fillMaxWidth().background(if (me) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}", Modifier.width(34.dp), style = MaterialTheme.typography.titleSmall)
            Text(r.name, Modifier.weight(1f), style = if (me) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge)
            Text(s.points(r.points), style = MaterialTheme.typography.labelMedium)
            if (!me) ReportButton(vm, "nickname: ${r.name} (${r.uid})", s, s.reportName)
        }
    }
    Full(s.rankingRule, MaterialTheme.typography.bodySmall, quiet)
    if (vm.profile.nickname.isNotEmpty()) TextButton({ vm.configure(nickname = ""); vm.sync() }) { Text(s.leave) }
}
