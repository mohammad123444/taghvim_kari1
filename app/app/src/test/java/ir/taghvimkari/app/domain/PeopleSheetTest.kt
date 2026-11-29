package ir.taghvimkari.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeopleSheetTest {
    private val head = listOf("نام و نام خانوادگی", "شماره پرسنلی", "وضعیت استخدامی", "نوع نیرو", "شیفت", "نقش", "تاریخ شروع")
    private val today = LocalDate.of(2026, 11, 29)

    @Test fun leaderAndMemberAreLinked() {
        val r = peopleFromRows(
            listOf(
                head,
                listOf("علی رضایی", "۱۲۳۴۵", "رسمی", "عملیاتی", "A:2.1", "سرشیفت", "1405/01/01"),
                listOf("رضا احمدی", "", "قراردادی", "", "A:2.1", "", "")
            ),
            emptyList(), today
        )
        assertEquals(2, r.people.size)
        assertTrue(r.skipped.isEmpty())
        val leader = r.people[0]; val member = r.people[1]
        assertTrue(leader.isLeader)
        assertEquals("12345", leader.personnelNumber)
        assertEquals(leader.id, member.leaderId)
        assertEquals(Employment.CONTRACTUAL, member.employment)
        assertEquals(Pattern.DAY2_REST1, member.pattern)
        assertEquals(today, member.startDate)
    }

    @Test fun badRowsAreSkippedWithAReason() {
        val r = peopleFromRows(
            listOf(
                head,
                listOf("الف", "1", "نامعتبر", "", "A:2.1", "", ""),
                listOf("ب", "2", "رسمی", "", "Z:9", "", ""),
                listOf("ج", "3", "رسمی", "", "B:2.2", "", ""),
                listOf("د", "3", "رسمی", "", "B:2.2", "", "")
            ),
            emptyList(), today
        )
        assertEquals(1, r.people.size)
        assertEquals(3, r.skipped.size)
    }

    @Test fun missingNameColumnIsReported() {
        val r = peopleFromRows(listOf(listOf("الف", "ب")), emptyList(), today)
        assertEquals(0, r.people.size)
        assertEquals(1, r.skipped.size)
    }

    @Test fun columnsMayComeInAnyOrder() {
        val r = peopleFromRows(listOf(listOf("شیفت", "نام"), listOf("عادی کار", "سارا")), emptyList(), today)
        assertEquals("سارا", r.people.single().name)
        assertEquals("عادی کار", r.people.single().shiftName)
    }
}
