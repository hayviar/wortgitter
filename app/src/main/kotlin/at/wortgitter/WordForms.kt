package at.wortgitter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

/** A ribbon, like the bookmarks of other apps. */
private fun ribbon(name: String, filled: Boolean) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(
    fill = if (filled) SolidColor(Color.Black) else null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineJoin = StrokeJoin.Round,
) { moveTo(6f, 3.5f); lineTo(18f, 3.5f); lineTo(18f, 20.5f); lineTo(12f, 16f); lineTo(6f, 20.5f); close() }.build()
internal val BookmarkOutline = ribbon("BookmarkOutline", false)
internal val BookmarkFilled = ribbon("BookmarkFilled", true)

/** Singular and plural, comparison, or all persons of a verb. Other words show their form as it is. */
@Composable
internal fun WordForms(w: Word, s: Strings) {
    val noun = remember(w) { Forms.noun(w) }; val verb = remember(w) { Forms.verb(w) }; val adjective = remember(w) { Forms.adjective(w) }
    when {
        noun != null -> Table {
            GermanRow {
                noun.singular?.let { Form(s.singular, it, Modifier.weight(1f)) }
                Form(s.plural, noun.plural ?: s.noPlural, Modifier.weight(1f), noun.plural == null)
            }
            val note = when { noun.same -> s.samePlural; noun.singular == null -> s.onlyPlural; else -> noun.note }
            if (note.isNotEmpty()) Full(note, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        adjective != null -> Table { GermanRow { adjective.zip(listOf("Positiv", "Komparativ", "Superlativ")).forEach { (f, name) -> Form(name, f, Modifier.weight(1f)) } } }
        verb != null -> {
            if (verb.note.isNotEmpty()) GermanRow { Text("${w.text} ${verb.note}", style = MaterialTheme.typography.titleSmall) }
            Tense("Präsens", verb.present); Tense("Präteritum", verb.past); Tense("Perfekt", verb.perfect)
        }
        w.form.isNotBlank() -> Text(w.form, Modifier.fillMaxWidth(), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = atStart(), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Like a panel, but darker than the card it is on. */
@Composable
private fun Table(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp), content = content)

/** German reads from left to right in the Arabic app too. */
@Composable
private fun GermanRow(content: @Composable RowScope.() -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun Form(label: String, form: String, modifier: Modifier, quiet: Boolean = false) = Column(modifier) {
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    Text(form, color = if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified, style = MaterialTheme.typography.titleMedium)
}

/** Singular persons on the left, plural ones on the right. */
@Composable
private fun Tense(name: String, forms: List<String?>) = Table {
    GermanRow { Text(name, style = MaterialTheme.typography.titleMedium) }
    for (i in 0..2) if (forms[i] != null || forms[i + 3] != null) GermanRow { for (j in listOf(i, i + 3)) Person(VerbForms.PERSONS[j], forms[j], Modifier.weight(1f)) }
}

@Composable
private fun Person(person: String, form: String?, modifier: Modifier) = Column(modifier) {
    if (form == null) return@Column
    Text(person, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    Text(form, style = MaterialTheme.typography.titleSmall)
}
