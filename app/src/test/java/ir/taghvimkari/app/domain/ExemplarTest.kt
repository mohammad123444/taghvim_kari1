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
}
