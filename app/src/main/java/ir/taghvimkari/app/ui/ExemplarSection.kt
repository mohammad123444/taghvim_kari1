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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import ir.taghvimkari.app.domain.JalaliDate
import ir.taghvimkari.app.domain.Person
import ir.taghvimkari.app.domain.exemplarRanking
import ir.taghvimkari.app.domain.periodText
import java.time.LocalDate
import ir.taghvimkari.app.domain.formatScore
import ir.taghvimkari.app.domain.toPersian

/**
 * «کارمند نمونه»: for رسمی، قراردادی and پیمانکاری the page shows only the best person (the highest average final score of
 * his evaluations); the fold button lists everyone of that type from the best score to the lowest.
 * It opens on the current Jalali month; «امسال» takes the whole Jalali year and «بازه زمانی» lets the user pick
 * the «از» / «تا» dates (an empty box means no limit).
 */
@Composable
fun ExemplarSection(people: List<Person>, evaluations: List<EvaluationEntry>) {
    var mode by rememberSaveable { mutableStateOf(0) } // 0 current month, 1 this year, 2 chosen range
    var fromEpoch by rememberSaveable { mutableStateOf(NO_DATE) }
    var toEpoch by rememberSaveable { mutableStateOf(NO_DATE) }
    var picker by rememberSaveable { mutableStateOf(0) } // 0 closed, 1 from, 2 to

    val today = LocalDate.now()
    val j = JalaliDate.from(today)
    val monthFrom = JalaliDate(j.year, j.month, 1).toLocalDate()
    val monthTo = JalaliDate(j.year, j.month, JalaliDate.monthLength(j.year, j.month)).toLocalDate()
    val yearFrom = JalaliDate(j.year, 1, 1).toLocalDate()
    val yearTo = JalaliDate(j.year, 12, JalaliDate.monthLength(j.year, 12)).toLocalDate()

    val from: LocalDate?
    val to: LocalDate?
    when (mode) {
        0 -> { from = monthFrom; to = monthTo }
        1 -> { from = yearFrom; to = yearTo }
        else -> {
            from = if (fromEpoch == NO_DATE) null else LocalDate.ofEpochDay(fromEpoch)
            to = if (toEpoch == NO_DATE) null else LocalDate.ofEpochDay(toEpoch)
        }
    }
    val ranking = remember(people, evaluations, from, to) { exemplarRanking(people, evaluations, from, to) }

    Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
        AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SegmentedTabs(options = listOf("ماه جاری", "امسال", "بازه زمانی"), selected = mode, onSelect = { mode = it })
            when (mode) {
                0 -> Text(
                    "${JalaliDate.MONTH_NAMES[j.month - 1]} ${j.year.toPersian()} • ${periodText(monthFrom, monthTo)}",
                    color = Color.Gray, style = MaterialTheme.typography.bodySmall
                )
                1 -> Text(
                    "سال ${j.year.toPersian()} • ${periodText(yearFrom, yearTo)}",
                    color = Color.Gray, style = MaterialTheme.typography.bodySmall
                )
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { picker = 1 }, modifier = Modifier.weight(1f)) { Text(dateBoxText("از", fromEpoch)) }
                        OutlinedButton(onClick = { picker = 2 }, modifier = Modifier.weight(1f)) { Text(dateBoxText("تا", toEpoch)) }
                    }
                    if (fromEpoch != NO_DATE || toEpoch != NO_DATE) {
                        TextButton(onClick = { fromEpoch = NO_DATE; toEpoch = NO_DATE }) { Text("پاک کردن بازه") }
                    }
                }
            }
        }

        Employment.entries.forEach { emp -> ExemplarGroup("$mode-${emp.name}", emp, ranking[emp].orEmpty()) }
    }

    if (picker != 0) {
        JalaliDatePickerDialog(
            initial = LocalDate.ofEpochDay(
                when {
                    picker == 1 && fromEpoch != NO_DATE -> fromEpoch
                    picker == 2 && toEpoch != NO_DATE -> toEpoch
                    else -> today.toEpochDay()
                }
            ),
            title = if (picker == 1) "تاریخ شروع" else "تاریخ پایان",
            onDismiss = { picker = 0 },
            onPick = { d ->
                if (picker == 1) {
                    fromEpoch = d.toEpochDay()
                    if (toEpoch != NO_DATE && toEpoch < fromEpoch) toEpoch = fromEpoch
                } else {
                    toEpoch = d.toEpochDay()
                    if (fromEpoch != NO_DATE && fromEpoch > toEpoch) fromEpoch = toEpoch
                }
                picker = 0
            }
        )
    }
}

@Composable
private fun ExemplarGroup(key: String, employment: Employment, rows: List<ExemplarRow>) {
    var expanded by rememberSaveable(key) { mutableStateOf(false) }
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
