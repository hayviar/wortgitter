package at.wortgitter

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import at.wortgitter.core.*

/** Prepositions that belong together: what they need, which they are, the rules, and examples. */
private class Group(val title: String, val words: String, val rules: List<String>, vararg val examples: String)

private val GROUPS = listOf(
    Group("+ Akkusativ", "für · um · durch · gegen · ohne", listOf("PREP_ACC"), "Das Geschenk ist für dich."),
    Group("+ Dativ", "aus · bei · mit · nach · seit · von · zu · ab · gegenüber", listOf("PREP_DAT"), "Ich fahre mit dem Bus."),
    Group("+ Dativ / Akkusativ", "in · an · auf · über · unter · vor · hinter · neben · zwischen", listOf("PREP_WHERE", "PREP_WHERETO"), "Wo? Das Buch liegt auf dem Tisch.", "Wohin? Ich lege das Buch auf den Tisch."),
    Group("+ Genitiv", "während · wegen · trotz · statt · innerhalb · außerhalb", listOf("PREP_GEN"), "Wegen des Regens bleiben wir daheim."),
)
private const val SHORT = "in dem = im · in das = ins\nan dem = am · an das = ans\nzu dem = zum · zu der = zur\nvon dem = vom · bei dem = beim"

/** Practice for one level, and an overview of which preposition needs which case. */
@Composable
fun PrepositionScreen(vm: GameViewModel, s: Strings) {
    val colors = MaterialTheme.colorScheme
    val done = vm.grammarKnown(GrammarTopic.PREPOSITION); val all = vm.grammarTotal(GrammarTopic.PREPOSITION)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closePrepositions) { Icon(Icons.AutoMirrored.Filled.ArrowBack, s.back) }
            Text(s.prepositions, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Level.entries.forEach { l -> FilterChip(vm.grammarLevel == l, { vm.chooseGrammarLevel(l) }, { Text("$l") }) }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SignalYellow).clickable { vm.newGrammarRound(GrammarTopic.PREPOSITION) }.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Full(s.prepositionsStart, MaterialTheme.typography.headlineSmall, Ink)
                Full(s.prepositionsStartText, MaterialTheme.typography.bodyMedium, Ink)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Progress(done, all) }
                Text("$done/$all", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            Full(s.prepositionsOverview, MaterialTheme.typography.titleMedium)
            GROUPS.forEach { g ->
                Panel {
                    German(g.title, MaterialTheme.typography.labelLarge)
                    German(g.words, MaterialTheme.typography.titleMedium)
                    g.rules.forEach { Full(GrammarRules.text(it, vm.language), MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant) }
                    g.examples.forEach { German(it, MaterialTheme.typography.titleSmall) }
                }
            }
            Panel {
                Full(s.prepositionsShort, MaterialTheme.typography.labelLarge)
                German(SHORT, MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** German text reads from left to right in the Arabic app too. */
@Composable
private fun German(text: String, style: androidx.compose.ui.text.TextStyle) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Text(text, Modifier.fillMaxWidth(), style = style) }
