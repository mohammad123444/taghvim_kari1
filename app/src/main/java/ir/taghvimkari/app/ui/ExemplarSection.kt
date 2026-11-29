package ir.taghvimkari.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.taghvimkari.app.domain.Employment
import ir.taghvimkari.app.domain.EvaluationEntry
import ir.taghvimkari.app.domain.EvaluationItems
import ir.taghvimkari.app.domain.Evaluations
import ir.taghvimkari.app.domain.ExemplarRow
import ir.taghvimkari.app.domain.Person
import ir.taghvimkari.app.domain.exemplarRanking
import ir.taghvimkari.app.domain.formatScore
import ir.taghvimkari.app.domain.toPersian

/**
 * «کارمند نمونه»: for رسمی، قراردادی and پیمانکاری the page shows only the best person (the highest average final score of
 * his evaluations); the fold button lists everyone of that type from the best score to the lowest.
 */
@Composable
fun ExemplarSection(people: List<Person>, evaluations: List<EvaluationEntry>) {
    val ranking = remember(people, evaluations) { exemplarRanking(people, evaluations) }
    Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
        Employment.entries.forEach { emp ->
            ExemplarGroup(emp, ranking[emp].orEmpty())
        }
    }
}

@Composable
private fun ExemplarGroup(employment: Employment, rows: List<ExemplarRow>) {
    var expanded by rememberSaveable(employment.name) { mutableStateOf(false) }
    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().then(if (rows.size > 1) Modifier.clickable { expanded = !expanded } else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(employment.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Purple, style = MaterialTheme.typography.titleMedium)
            if (rows.size > 1) Text(if (expanded) "همه ▴" else "همه ▾", color = Purple, fontWeight = FontWeight.Bold)
        }
        if (rows.isEmpty()) {
            Text("ارزیابی کامل‌شده‌ای ثبت نشده است.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        } else {
            ExemplarLine(1, rows.first(), highlight = true)
            if (expanded) rows.drop(1).forEachIndexed { i, r -> ExemplarLine(i + 2, r, highlight = false) }
        }
    }
}

@Composable
private fun ExemplarLine(rank: Int, row: ExemplarRow, highlight: Boolean) {
    val level = Evaluations.levelOf(row.average)
    Surface(
        color = if (highlight) Color(0xFFFFF4D6) else Color(0xFFF4F2FC),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (highlight) "🏆" else rank.toPersian(), Modifier.padding(end = 10.dp), fontWeight = FontWeight.Bold)
            Column(Modifier.weight(1f)) {
                Text(row.person.name, fontWeight = FontWeight.Bold, color = Navy)
                Text(
                    "${row.evaluationCount.toPersian()} ارزیابی • ${level.title}",
                    color = Color.Gray, style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                "${formatScore(row.average)} از ${EvaluationItems.FINAL_MAX.toPersian()}",
                fontWeight = FontWeight.Bold, color = Purple
            )
        }
    }
}
