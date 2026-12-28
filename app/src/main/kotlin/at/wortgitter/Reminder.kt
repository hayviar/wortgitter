package at.wortgitter

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import at.wortgitter.core.*
import java.io.File
import java.time.*

/** One optional notification a day, made on the phone itself. Off unless the learner turns it on; the choice belongs to this phone. */
object Reminder {
    val HOURS = listOf(8, 12, 18, 20)
    private const val CHANNEL = "reminder"

    private fun prefs(c: Context) = c.getSharedPreferences("wortgitter", Context.MODE_PRIVATE)
    fun hour(c: Context): Int? = prefs(c).getInt("reminderHour", -1).takeIf { it in 0..23 }
    fun set(c: Context, hour: Int?) { prefs(c).edit { putInt("reminderHour", hour ?: -1) }; schedule(c) }

    fun next(now: ZonedDateTime, hour: Int): ZonedDateTime =
        now.toLocalDate().atTime(hour, 0).atZone(now.zone).let { if (it.isAfter(now)) it else now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(now.zone) }

    /** Replaces an earlier alarm. The time may be a few minutes off, which saves battery and needs no special permission. */
    fun schedule(c: Context) {
        val alarms = c.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(c, 0, Intent(c, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val hour = hour(c) ?: return alarms.cancel(fire)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(ZonedDateTime.now(), hour).toInstant().toEpochMilli(), fire)
    }

    fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** Nothing on days when a grid or a round is already finished. */
    fun show(c: Context) {
        if (!allowed(c)) return
        val today = LocalDate.now()
        val p = runCatching { SaveJson.decodeFromString<Profile>(File(c.filesDir, "profile.json").readText()) }.getOrDefault(Profile())
        if (today.toEpochDay() in p.roundDays) return
        val done = File(c.filesDir, "games").listFiles { f -> f.extension == "json" }.orEmpty().any { f ->
            f.lastModified() >= today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() &&
                runCatching { SaveJson.decodeFromString<Game>(f.readText()) }.getOrNull()?.finishedAt
                    ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() == today } == true
        }
        if (done) return
        val s = strings(p.app)
        val due = p.progress.values.count { it.dueDay <= today.toEpochDay() }
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, s.reminder, NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(c.getColor(R.color.ink))
            .setContentTitle(s.reminderTitle).setContentText(if (due > 0) s.due(due) else s.newGrid)
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

/** Fires for the daily alarm, and after a restart, an update or a change of clock or time zone, when alarms must be set again. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (Reminder.hour(c) == null) return
        if (intent.action == null) Reminder.show(c)
        Reminder.schedule(c)
    }
}

@Composable
fun ReminderSetting(s: Strings) {
    val c = LocalContext.current
    var hour by remember { mutableStateOf(Reminder.hour(c)) }
    var allowed by remember { mutableStateOf(Reminder.allowed(c)) }
    LifecycleResumeEffect(Unit) { allowed = Reminder.allowed(c); onPauseOrDispose {} }  // it can be changed in the phone settings
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = Reminder.allowed(c) }
    fun choose(h: Int?) {
        hour = h; Reminder.set(c, h)
        if (h != null && Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Row(Modifier.fillMaxWidth().toggleable(hour != null, role = Role.Switch) { choose(if (it) 18 else null) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.reminder, style = MaterialTheme.typography.titleSmall)
            Text(s.reminderText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(hour != null, null)
    }
    if (hour != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Reminder.HOURS.forEach { h -> FilterChip(hour == h, { choose(h) }, { Text("$h:00") }) } }
        if (!allowed) {
            Full(s.reminderBlocked, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.error)
            TextButton({ runCatching { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)) } }) { Text(s.openSettings) }
        }
    }
}
