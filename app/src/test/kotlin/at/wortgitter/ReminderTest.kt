package at.wortgitter

import android.app.*
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import at.wortgitter.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi")
class ReminderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val notes = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private fun fire(action: String? = null) = ReminderReceiver().onReceive(app, Intent(app, ReminderReceiver::class.java).setAction(action))

    @Test fun nextTimeAlsoWhenClocksChange() {
        val vienna = ZoneId.of("Europe/Vienna")
        fun at(s: String) = LocalDateTime.parse(s).atZone(vienna)
        assertEquals(at("2027-01-20T18:00"), Reminder.next(at("2027-01-20T17:59"), 18))
        assertEquals(at("2027-01-21T18:00"), Reminder.next(at("2027-01-20T18:00"), 18))
        assertEquals(at("2027-03-28T08:00"), Reminder.next(at("2027-03-27T08:01"), 8))  // summer time starts
        assertEquals(23, Duration.between(at("2027-03-27T08:00"), at("2027-03-28T08:00")).toHours())
    }

    @Test fun remindsOnlyUntilAGridIsFinished() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE)
        fire(); assertEquals(0, notes.size()); assertTrue(alarms.isEmpty())  // off by default
        Reminder.set(app, 18); assertEquals(1, alarms.size)
        assertEquals(18, Instant.ofEpochMilli(alarms[0].triggerAtTime).atZone(ZoneId.systemDefault()).hour)
        fire(Intent.ACTION_BOOT_COMPLETED); assertEquals(0, notes.size()); assertEquals(1, alarms.size)  // set again, nothing shown
        fire()
        val n = notes.allNotifications.single()
        assertEquals(German.reminderTitle, n.extras.getString(Notification.EXTRA_TITLE)); assertEquals(German.newGrid, n.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(MainActivity::class.java.name, shadowOf(n.contentIntent).savedIntent.component!!.className)
        assertEquals(1, alarms.size)
        app.getSystemService(NotificationManager::class.java).cancelAll()
        java.io.File(app.filesDir, "profile.json").writeText(SaveJson.encodeToString(Profile(AppLanguage.ID, progress = mapOf("Brot" to Progress(1, 1, 1), "Tisch" to Progress(1, 999999, 1)))))
        fire(); assertEquals(Indonesian.due(1), notes.allNotifications.single().extras.getString(Notification.EXTRA_TEXT))
        app.getSystemService(NotificationManager::class.java).cancelAll()
        vm.newGame(Topic.MIXED); fire(); assertEquals(1, notes.size())  // an open grid is not enough
        app.getSystemService(NotificationManager::class.java).cancelAll()
        val file = java.io.File(app.filesDir, "profile.json"); val before = file.readText(); val today = LocalDate.now().toEpochDay()
        file.writeText(SaveJson.encodeToString(Profile(roundDays = setOf(today)))); fire(); assertEquals(0, notes.size())  // a round is
        file.writeText(SaveJson.encodeToString(Profile(roundDays = setOf(today - 1)))); fire(); assertEquals(1, notes.size())
        file.writeText(before)
        app.getSystemService(NotificationManager::class.java).cancelAll()
        vm.solveAll(); fire(); assertEquals(0, notes.size()); assertEquals(1, alarms.size)
        notes.setNotificationsEnabled(false); Reminder.set(app, null); assertTrue(alarms.isEmpty())
    }

    @Test fun switchInTheSettings() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE)
        notes.setNotificationsEnabled(false)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNode(hasText(German.profile) and isSelectable()).performClick()
        rule.onNodeWithText(German.reminder).performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(18, Reminder.hour(app)); assertEquals(1, alarms.size)
        rule.onNodeWithText(German.openSettings).performScrollTo(); screenshot("reminder-blocked")
        rule.onNodeWithText("8:00").performScrollTo().performClick(); assertEquals(8, Reminder.hour(app)); assertEquals(1, alarms.size)
        rule.onNodeWithText(German.reminder).performClick(); assertNull(Reminder.hour(app)); assertTrue(alarms.isEmpty())
        rule.onNodeWithText("8:00").assertDoesNotExist()
    }
}
