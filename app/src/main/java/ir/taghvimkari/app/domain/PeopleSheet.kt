package ir.taghvimkari.app.domain

import java.time.LocalDate
import java.util.UUID

/** The columns of the Excel file for registering many people at once (the order does not matter; they are found by name). */
val PEOPLE_SHEET_HEADERS = listOf("نام و نام خانوادگی", "شماره پرسنلی", "وضعیت استخدامی", "نوع نیرو", "شیفت", "نقش", "تاریخ شروع")

/** The sample file: the header and two rows. */
fun peopleSheetTemplate(): List<List<Any?>> = listOf(
    PEOPLE_SHEET_HEADERS,
    listOf("علی رضایی", "12345", "رسمی", "عملیاتی", "A:2.1", "سرشیفت", "1405/01/01"),
    listOf("رضا احمدی", "12346", "قراردادی", "عملیاتی", "A:2.1", "", "1405/01/01")
)

class PeopleSheetResult(val people: List<Person>, val skipped: List<String>)

private enum class Col { NAME, NUMBER, EMPLOYMENT, CATEGORY, SHIFT, ROLE, START }

private fun columnOf(header: String): Col? {
    val h = normalizeFa(header)
    return when {
        h.contains("پرسنلی") -> Col.NUMBER
        h.contains("استخدام") -> Col.EMPLOYMENT
        h.contains("نوع") -> Col.CATEGORY
        h.contains("تاریخ") -> Col.START
        h.contains("نقش") -> Col.ROLE
        h.contains("شیفت") -> Col.SHIFT
        h.contains("نام") -> Col.NAME
        else -> null
    }
}

private fun shiftFrom(raw: String): String? {
    val t = normalizeFa(raw).replace("شیفت", "").replace(" ", "").toLatinDigits().uppercase()
    if (t.isEmpty()) return ""
    return SHIFT_NAMES.firstOrNull { normalizeFa(it).replace(" ", "").uppercase() == t }
}

private fun startFrom(raw: String): LocalDate? {
    val t = raw.trim().toLatinDigits()
    val text = if (t.length == 8 && t.all { it.isDigit() }) "${t.take(4)}/${t.substring(4, 6)}/${t.takeLast(2)}" else t
    return JalaliDate.parse(text)?.toLocalDate()
}

/**
 * Builds people from the rows of the Excel file (first row = headers). Rows that cannot be registered are left out with a
 * reason; the others are returned. A member gets the leader (سرشیفت) of the same shift, from the file or already registered.
 */
fun peopleFromRows(rows: List<List<String>>, existing: List<Person>, today: LocalDate = LocalDate.now()): PeopleSheetResult {
    val headerIndex = rows.indexOfFirst { r -> r.any { columnOf(it) == Col.NAME } }
    if (headerIndex < 0) return PeopleSheetResult(emptyList(), listOf("ستون «نام و نام خانوادگی» در ردیف اول فایل پیدا نشد."))
    val cols = HashMap<Col, Int>()
    rows[headerIndex].forEachIndexed { i, h -> columnOf(h)?.let { cols.putIfAbsent(it, i) } }
    fun cell(r: List<String>, c: Col): String = cols[c]?.let { r.getOrNull(it) }.orEmpty().trim()

    val made = ArrayList<Person>()
    val skipped = ArrayList<String>()
    val numbers = HashMap<String, String>()
    existing.forEach { p -> normalizePersonnel(p.personnelNumber).takeIf { it.isNotEmpty() }?.let { numbers.putIfAbsent(it, p.name) } }
    val known = existing.map { Triple(normalizeFa(it.name), it.shiftName, it.employment) }.toHashSet()

    for (i in (headerIndex + 1) until rows.size) {
        val r = rows[i]
        val name = cell(r, Col.NAME)
        if (name.isEmpty() && r.all { it.isBlank() }) continue
        val at = "ردیف ${(i + 1).toPersian()} (${name.ifBlank { "بدون نام" }})"
        if (name.isEmpty()) { skipped.add("$at: نام خالی است."); continue }

        val employment = cell(r, Col.EMPLOYMENT).let { t ->
            if (t.isEmpty()) Employment.OFFICIAL else Employment.entries.firstOrNull { normalizeFa(it.title) == normalizeFa(t) }
        } ?: run { skipped.add("$at: وضعیت استخدامی باید رسمی، قراردادی یا پیمانکاری باشد."); null } ?: continue
        val category = cell(r, Col.CATEGORY).let { t ->
            if (t.isEmpty()) Category.OPERATIONAL else Category.entries.firstOrNull { normalizeFa(it.title) == normalizeFa(t) }
        } ?: run { skipped.add("$at: نوع نیرو باید اداری یا عملیاتی باشد."); null } ?: continue
        val shift = shiftFrom(cell(r, Col.SHIFT))
            ?: run { skipped.add("$at: شیفت باید یکی از ${SHIFT_NAMES.joinToString("، ")} باشد."); null } ?: continue
        val startText = cell(r, Col.START)
        val start = if (startText.isEmpty()) today else startFrom(startText)
            ?: run { skipped.add("$at: تاریخ شروع را به شکل ۱۴۰۵/۰۱/۰۱ بنویسید."); null } ?: continue

        val number = normalizePersonnel(cell(r, Col.NUMBER))
        if (number.isNotEmpty() && numbers.containsKey(number)) {
            skipped.add("$at: شماره پرسنلی ${number.toPersianDigits()} قبلاً برای «${numbers[number]}» ثبت شده است."); continue
        }
        if (!known.add(Triple(normalizeFa(name), shift, employment))) {
            skipped.add("$at: همین نیرو قبلاً ثبت شده است."); continue
        }
        if (number.isNotEmpty()) numbers[number] = name

        val leader = normalizeFa(cell(r, Col.ROLE)).replace(" ", "").contains("سرشیفت")
        made.add(
            Person(
                id = UUID.randomUUID().toString(),
                name = name,
                workType = WorkTypes.default,
                employment = employment,
                pattern = patternForShift(shift) ?: Pattern.DAY_NIGHT_REST,
                startDate = start,
                startWeekday = ShiftEngine.persianWeekday(start),
                isLeader = leader,
                category = category,
                shiftName = shift,
                personnelNumber = number
            )
        )
    }
    // members follow the leader of their shift: one from this file first, else one already registered
    val linked = made.map { p ->
        if (p.isLeader || p.shiftName.isEmpty()) p
        else {
            val head = made.firstOrNull { it.isLeader && it.shiftName == p.shiftName }
                ?: existing.firstOrNull { it.isLeader && it.shiftName == p.shiftName }
            if (head != null) p.copy(leaderId = head.id) else p
        }
    }
    return PeopleSheetResult(linked, skipped)
}
