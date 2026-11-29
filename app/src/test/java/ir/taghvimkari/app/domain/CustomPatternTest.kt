package ir.taghvimkari.app.domain

import ir.taghvimkari.app.data.LocalStore
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CustomPatternTest {
    private val start = LocalDate.of(2026, 12, 1)
    private fun person(cycle: String) = Person(
        id = "p", name = "علی", workType = WorkTypes.default, employment = Employment.OFFICIAL,
        pattern = Pattern.CUSTOM_DAYS, startDate = start, startWeekday = ShiftEngine.persianWeekday(start),
        shiftName = ORDINARY_SHIFT, cycle = cycle
    )

    @Test fun sixWorkTwoRestRepeats() {
        val p = person("W6,R2")
        val shifts = (0..9).map { ShiftEngine.shift(p, start.plusDays(it.toLong())) }
        assertEquals(List(6) { Shift.WORK } + List(2) { Shift.REST } + List(2) { Shift.WORK }, shifts)
    }

    @Test fun nothingBeforeTheStartDate() {
        assertEquals(Shift.REST, ShiftEngine.shift(person("W4,R2"), start.minusDays(1)))
    }

    @Test fun statusCountsTheStreak() {
        val p = person("W4,R2")
        val s = ShiftEngine.status(p, start.plusDays(2))
        assertEquals(true, s.working)
        assertEquals(3, s.elapsedDays)
        assertEquals(2, s.daysToChange)
    }

    @Test fun transferKeepsTheOldCustomPattern() {
        val moved = Transfer.move(person("W6,R2"), "A:2.1", null, start.plusDays(10)).copy(pattern = Pattern.DAY2_REST1)
        assertEquals(Shift.WORK, ShiftEngine.shift(moved, start.plusDays(5)))
        assertEquals(Shift.REST, ShiftEngine.shift(moved, start.plusDays(6)))
    }

    @Test fun survivesSaving() {
        val back = LocalStore.decode(LocalStore.encode(listOf(person("W4,R2")))).single()
        assertEquals("W4,R2", back.cycle); assertEquals(Pattern.CUSTOM_DAYS, back.pattern)
    }

    @Test fun morningEveningNightRestRotation() {
        val p = person("M2,E2,N2,R2")
        val shifts = (0..8).map { ShiftEngine.shift(p, start.plusDays(it.toLong())) }
        assertEquals(
            listOf(Shift.MORNING, Shift.MORNING, Shift.EVENING, Shift.EVENING, Shift.NIGHT, Shift.NIGHT, Shift.REST, Shift.REST, Shift.MORNING),
            shifts
        )
    }

    @Test fun cycleValidation() {
        assertEquals(true, isValidCycle("D3,R1"))
        assertEquals(false, isValidCycle("R2"))
        assertEquals(false, isValidCycle("D"))
        assertEquals(false, isValidCycle("D0,R2"))
        assertEquals(false, isValidCycle(""))
    }

    @Test fun versionOneNineOneSavesAreConverted() {
        val old = org.json.JSONArray(
            """[{"id":"p","name":"علی","pattern":"CUSTOM_DAYS","startDate":"2026-12-01","workDays":4,"restDays":2}]"""
        )
        assertEquals("W4,R2", LocalStore.decode(old).single().cycle)
    }

    @Test fun bucketsFollowTheKindOfShift() {
        val p = person("M1,E1,N1,R1")
        assertEquals(Bucket.MORNING, bucketOf(p, ShiftEngine.status(p, start)))
        assertEquals(Bucket.EVENING, bucketOf(p, ShiftEngine.status(p, start.plusDays(1))))
        assertEquals(Bucket.NIGHT, bucketOf(p, ShiftEngine.status(p, start.plusDays(2))))
    }
}
