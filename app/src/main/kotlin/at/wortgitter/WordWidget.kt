package at.wortgitter

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import at.wortgitter.core.*
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Word of the day and streak on the home screen. It works offline and is redrawn at midnight and after playing. */
class WordWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        val views = views(c, LocalDate.now()) ?: return
        ids.forEach { m.updateAppWidget(it, views) }
        // Not exact and without waking the phone: it only matters once someone looks.
        c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5_000,
            PendingIntent.getBroadcast(c, 1, Intent(c, WordWidget::class.java).setAction(REDRAW), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    }

    override fun onReceive(c: Context, i: Intent) { if (i.action == REDRAW) refresh(c) else super.onReceive(c, i) }

    companion object {
        private const val REDRAW = "at.wortgitter.REDRAW"
        const val WORD = "word"

        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = m.getAppWidgetIds(ComponentName(c, WordWidget::class.java))
            if (ids.isNotEmpty()) WordWidget().onUpdate(c, m, ids)
        }

        /** The app counts the streak, so that the widget need not read every saved grid. */
        fun remember(c: Context, days: Set<LocalDate>) = c.getSharedPreferences("wortgitter", Context.MODE_PRIVATE).edit {
            putInt("streak", Stats.streak(days, LocalDate.now())); putLong("lastActive", days.maxOrNull()?.toEpochDay() ?: 0)
        }

        /** Every word of the level once, in mixed order, before one comes again. */
        fun wordOf(words: List<Word>, level: Level, day: LocalDate): Word? =
            words.filter { it.level == level }.sortedBy { it.text }.shuffled(Random(level.ordinal)).let { l -> l.getOrNull(Math.floorMod(day.toEpochDay(), l.size.coerceAtLeast(1).toLong()).toInt()) }

        fun views(c: Context, day: LocalDate): RemoteViews? {
            val p = runCatching { SaveJson.decodeFromString<Profile>(File(c.filesDir, "profile.json").readText()) }.getOrDefault(Profile())
            val w = wordOf(WordFile.parseLenient(c.assets.open("words.txt").bufferedReader().use { it.readText() }), p.level, day) ?: return null
            val prefs = c.getSharedPreferences("wortgitter", Context.MODE_PRIVATE)
            val streak = if (prefs.getLong("lastActive", 0) >= day.toEpochDay() - 2) prefs.getInt("streak", 0) else 0
            val s = strings(p.app)
            return RemoteViews(c.packageName, R.layout.widget_word).apply {
                setTextViewText(R.id.widget_title, s.wordOfDay)
                setTextViewText(R.id.widget_word, listOfNotNull(w.article, w.text).joinToString(" "))
                setTextViewText(R.id.widget_meaning, w.translation(p.language))
                setTextViewText(R.id.widget_streak, if (streak > 0) s.streak(streak) else s.newGrid)
                setInt(R.id.widget_root, "setLayoutDirection", if (p.app == AppLanguage.AR) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
                setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(c, 2,
                    Intent(c, MainActivity::class.java).putExtra(WORD, w.text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
        }

        fun canAdd(c: Context) = AppWidgetManager.getInstance(c)?.isRequestPinAppWidgetSupported == true
        fun add(c: Context) { runCatching { AppWidgetManager.getInstance(c).requestPinAppWidget(ComponentName(c, WordWidget::class.java), null, null) } }
    }
}
