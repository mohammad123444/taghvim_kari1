package ir.taghvimkari.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ExemplarTest {
    private val day = LocalDate.of(2026, 11, 1)
    private fun person(id: String, name: String, emp: Employment, active: Boolean = true) = Person(
        id = id, name = name, workType = WorkTypes.default, employment = emp, pattern = Pattern.OFFICIAL_DAYS,
        startDate = day, startWeekday = 0, active = active
    )
    private fun eval(personId: String, score: Int, id: String = personId + score) = EvaluationEntry(
        id = id, personId = personId, personName = "", evaluatorId = "e", evaluatorName = "",
        date = day, scores = List(EvaluationItems.count) { score }
    )

    @Test fun bestScoreFirstInEachEmploymentType() {
        val people = listOf(
            person("a", "الف", Employment.OFFICIAL), person("b", "ب", Employment.OFFICIAL),
            person("c", "ج", Employment.CONTRACTUAL), person("d", "د", Employment.CONTRACTOR),
            person("x", "ایکس", Employment.OFFICIAL, active = false)
        )
        val r = exemplarRanking(people, listOf(eval("a", 3), eval("b", 5), eval("c", 4), eval("x", 5)))
        assertEquals(listOf("ب", "الف"), r.getValue(Employment.OFFICIAL).map { it.person.name })
        assertEquals(listOf("ج"), r.getValue(Employment.CONTRACTUAL).map { it.person.name })
        assertEquals(emptyList<ExemplarRow>(), r.getValue(Employment.CONTRACTOR))
    }

    @Test fun draftsAreIgnoredAndAverageIsUsed() {
        val people = listOf(person("a", "الف", Employment.OFFICIAL))
        val draft = eval("a", 5, "draft").copy(scores = List(EvaluationItems.count) { 0 })
        val r = exemplarRanking(people, listOf(eval("a", 3, "1"), eval("a", 5, "2"), draft)).getValue(Employment.OFFICIAL)
        assertEquals(1, r.size)
        assertEquals(2, r.single().evaluationCount)
        assertEquals(Evaluations.finalScore(EvaluationItems.count * 4), r.single().average, 1e-9)
    }

    @Test fun dateRangeLimitsWhichEvaluationsCount() {
        val people = listOf(person("a", "الف", Employment.OFFICIAL), person("b", "ب", Employment.OFFICIAL))
        val early = day
        val late = day.plusDays(40)
        val evals = listOf(
            eval("a", 5, "a1").copy(date = early, dateTo = early),
            eval("b", 3, "b1").copy(date = early, dateTo = early),
            eval("a", 2, "a2").copy(date = late, dateTo = late),
            eval("b", 4, "b2").copy(date = late, dateTo = late)
        )
        val whole = exemplarRanking(people, evals).getValue(Employment.OFFICIAL)
        assertEquals(2, whole.size)
        val onlyEarly = exemplarRanking(people, evals, early, early.plusDays(10)).getValue(Employment.OFFICIAL)
        assertEquals(listOf("الف", "ب"), onlyEarly.map { it.person.name })
        val onlyLate = exemplarRanking(people, evals, late, late).getValue(Employment.OFFICIAL)
        assertEquals(listOf("ب", "الف"), onlyLate.map { it.person.name })
        assertEquals(emptyList<ExemplarRow>(), exemplarRanking(people, evals, late.plusDays(5), null).getValue(Employment.OFFICIAL))
    }

    @Test fun byPeriodGivesOneRankingPerPeriodNewestFirst() {
        val people = listOf(person("a", "الف", Employment.OFFICIAL), person("b", "ب", Employment.OFFICIAL))
        val late = day.plusDays(40)
        val evals = listOf(
            eval("a", 5, "a1"), eval("b", 3, "b1"),
            eval("a", 2, "a2").copy(date = late, dateTo = late), eval("b", 4, "b2").copy(date = late, dateTo = late)
        )
        val periods = exemplarByPeriod(people, evals)
        assertEquals(listOf(late, day), periods.map { it.from })
        assertEquals("ب", periods[0].ranking.getValue(Employment.OFFICIAL).first().person.name)
        assertEquals("الف", periods[1].ranking.getValue(Employment.OFFICIAL).first().person.name)
        assertEquals(1, exemplarByPeriod(people, evals, day, day.plusDays(5)).size)
    }
}
