package ir.taghvimkari.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.taghvimkari.app.domain.CYCLE_CODES
import ir.taghvimkari.app.domain.Category
import ir.taghvimkari.app.domain.Shift
import ir.taghvimkari.app.domain.isValidCycle
import ir.taghvimkari.app.domain.Employment
import ir.taghvimkari.app.domain.JalaliDate
import ir.taghvimkari.app.domain.Pattern
import ir.taghvimkari.app.domain.Person
import ir.taghvimkari.app.domain.SHIFT_NAMES
import ir.taghvimkari.app.domain.ShiftEngine
import ir.taghvimkari.app.domain.WorkTypes
import ir.taghvimkari.app.domain.normalizePersonnel
import ir.taghvimkari.app.domain.personnelConflicts
import ir.taghvimkari.app.domain.splitNameAndNumber
import ir.taghvimkari.app.domain.toPersianDigits
import ir.taghvimkari.app.domain.toLatinDigits
import ir.taghvimkari.app.domain.patternForShift
import ir.taghvimkari.app.domain.toPersian
import java.time.LocalDate
import java.util.UUID

/**
 * Add ([initial] == null) or edit one person.
 * For a shift leader, names typed in the members box are created with the same
 * employment, pattern and start date, so nothing has to be repeated per person.
 */
@Composable
fun AddPersonDialog(
    initial: Person? = null,
    /** Everybody already registered: a personnel number that one of them has cannot be used again. */
    people: List<Person> = emptyList(),
    /** Number of existing members when editing a leader. */
    memberCount: Int = 0,
    /** Names of the existing members when editing a leader; always listed under the leader. */
    existingMembers: List<String> = emptyList(),
    /** Opens the transfer (جابجایی شیفت) dialog; only offered when editing. */
    onTransfer: (() -> Unit)? = null,
    /** Only offered when editing; the caller asks for confirmation before really deleting. */
    onDelete: (() -> Unit)? = null,
    /** Only offered when adding: opens the Excel import. */
    onImportExcel: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (head: Person, members: List<Person>, applyToMembers: Boolean) -> Unit
) {
    val today = remember { LocalDate.now() }
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var personnelNumber by rememberSaveable { mutableStateOf(initial?.personnelNumber ?: "") }
    var employment by remember { mutableStateOf(initial?.employment ?: Employment.OFFICIAL) }
    var category by remember { mutableStateOf(initial?.category ?: Category.OPERATIONAL) }
    var applyToMembers by rememberSaveable { mutableStateOf(true) }
    var pattern by remember { mutableStateOf(initial?.pattern ?: patternForShift(SHIFT_NAMES.first()) ?: Pattern.DAY_NIGHT_REST) }
    // The free pattern as text («M2,E2,N2,R2»): each part is a kind of day and how many days it lasts.
    var cycleInput by rememberSaveable { mutableStateOf(initial?.cycle?.takeIf { it.isNotBlank() } ?: "D4,R2") }
    var shiftName by rememberSaveable { mutableStateOf(if (initial == null) SHIFT_NAMES.first() else initial.shiftName) }
    var startEpochDay by rememberSaveable { mutableStateOf((initial?.startDate ?: today).toEpochDay()) }
    var isLeader by rememberSaveable { mutableStateOf(initial?.isLeader ?: false) }
    var membersText by rememberSaveable { mutableStateOf("") }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }
    var active by rememberSaveable { mutableStateOf(initial?.active ?: true) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val startDate = LocalDate.ofEpochDay(startEpochDay)
    val cycleClean = cycleInput.toLatinDigits().replace(" ", "")
    val customOk = pattern != Pattern.CUSTOM_DAYS || isValidCycle(cycleClean)
    // Each line of the members box: a name, and optionally a personnel number as its last word («علی رضایی ۱۲۳۴۵»).
    val memberEntries = membersText.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { splitNameAndNumber(it) }
        .filter { it.first.isNotBlank() }
    val memberNames = memberEntries.map { it.first }

    // A personnel number must be unique: not used by anybody registered, nor twice in this form.
    val candidates = listOf(name.trim() to personnelNumber) + (if (isLeader) memberEntries else emptyList())
    val conflicts = remember(people, initial?.id, name, personnelNumber, membersText, isLeader) {
        personnelConflicts(people, candidates, initial?.id)
    }
    fun conflictText(c: ir.taghvimkari.app.domain.PersonnelConflict): String {
        val who = if (c.index == 0) "" else "«${candidates[c.index].first}»: "
        return "$who" + "شماره پرسنلی ${c.number.toPersianDigits()} قبلاً برای «${c.owner}» ثبت شده است."
    }
    val headConflict = conflicts.firstOrNull { it.index == 0 }
    val memberConflicts = conflicts.filter { it.index > 0 }
    val context = LocalContext.current

    FormDialog(
        onDismiss = onDismiss,
        title = if (initial == null) "ثبت نیروی جدید" else "ویرایش نیرو",
        icon = "👤",
        subtitle = if (initial == null) "مشخصات و برنامهٔ کاری را وارد کنید" else "اطلاعات را تغییر دهید و ذخیره کنید",
        content = {
            if (initial == null && onImportExcel != null) {
                OutlinedButton(onClick = onImportExcel, shape = FormFieldShape, modifier = Modifier.fillMaxWidth()) {
                    Text("📥 ورود از اکسل")
                }
            }
            FormSection("مشخصات", icon = "🪪") {
                FormTextField(
                    value = name, onValueChange = { name = it },
                    label = if (isLeader) "نام سرشیفت" else "نام و نام خانوادگی",
                    isError = showErrors && name.isBlank()
                )
                FormTextField(
                    value = personnelNumber, onValueChange = { personnelNumber = it },
                    label = "شماره پرسنلی (اختیاری، یکتا)",
                    isError = headConflict != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                if (headConflict != null) {
                    Text(conflictText(headConflict), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                FormChoiceChips("وضعیت استخدامی", Employment.entries.map { it.title }, employment.title) { v ->
                    employment = Employment.entries.first { it.title == v }
                }
                FormChoiceChips("نوع نیرو", Category.entries.map { it.title }, category.title, perLine = 2) { v ->
                    category = Category.entries.first { it.title == v }
                }
            }
            FormSection("شیفت و برنامهٔ کاری", icon = "🗓") {
                FormChoiceChips("نام شیفت", SHIFT_NAMES, shiftName, perLine = 4) { v ->
                    shiftName = v
                    // the pattern follows the shift (A:2.1 → ۲ هفته روزکار + ۱ استراحت ...); it can still be changed below
                    if (pattern != Pattern.CUSTOM_DAYS) patternForShift(v)?.let { pattern = it }
                }
                FormDropdown("الگوی شیفت", Pattern.entries.map { it.title }, pattern.title) { v ->
                    pattern = Pattern.entries.first { it.title == v }
                }
                if (pattern == Pattern.CUSTOM_DAYS) {
                    // one row per block: kind of day + number of days + remove
                    val parts = cycleInput.split(',').filter { it.isNotBlank() }.ifEmpty { listOf("D") }
                    fun rebuild(list: List<String>) { cycleInput = list.joinToString(",") }
                    parts.forEachIndexed { index, part ->
                        val code = part.trim().firstOrNull()?.uppercaseChar() ?: 'D'
                        val kind = CYCLE_CODES.firstOrNull { it.first == code }?.second ?: Shift.DAY
                        val daysText = part.trim().drop(1)
                        val bad = showErrors && daysText.toLatinDigits().toIntOrNull().let { it == null || it !in 1..365 }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1.3f)) {
                                FormDropdown("نوع", CYCLE_CODES.map { it.second.title }, kind.title) { v ->
                                    val c = CYCLE_CODES.first { it.second.title == v }.first
                                    rebuild(parts.toMutableList().also { it[index] = "$c$daysText" })
                                }
                            }
                            FormTextField(
                                value = daysText.toLatinDigits().toIntOrNull()?.toString()?.toPersianDigits() ?: daysText,
                                onValueChange = { v ->
                                    val digits = v.toLatinDigits().filter { it.isDigit() }.take(3)
                                    rebuild(parts.toMutableList().also { it[index] = "$code$digits" })
                                },
                                label = "روز", modifier = Modifier.weight(1f), isError = bad,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            if (parts.size > 1) {
                                TextButton(onClick = { rebuild(parts.toMutableList().also { it.removeAt(index) }) }) {
                                    Text("حذف", color = Color.Red)
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { rebuild(parts + "R1") },
                        shape = FormFieldShape, modifier = Modifier.fillMaxWidth()
                    ) { Text("+ افزودن مرحله") }
                    if (showErrors && !customOk) {
                        Text("همهٔ مرحله‌ها باید ۱ تا ۳۶۵ روز باشند و دست‌کم یکی کار باشد.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                FormDateField("تاریخ شروع", JalaliDate.from(startDate).display(), JalaliDate.longText(startDate)) { showPicker = true }
                if (initial != null && onTransfer != null) {
                    OutlinedButton(onClick = onTransfer, shape = FormFieldShape, modifier = Modifier.fillMaxWidth()) { Text("جابجایی به شیفت دیگر") }
                }
            }
            FormSection("نقش و وضعیت", icon = "⚙️") {
                FormSwitchRow("این فرد سرشیفت است", null, isLeader) { isLeader = it }
                if (isLeader) {
                    FormTextField(
                        value = membersText, onValueChange = { membersText = it },
                        label = "افراد زیرمجموعه (هر نفر در یک خط)",
                        singleLine = false, minLines = 3,
                        isError = memberConflicts.isNotEmpty()
                    )
                    Text(
                        "برای ثبت شماره پرسنلی، آن را آخر همان خط بنویسید؛ مثلاً: علی رضایی ۱۲۳۴۵",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    memberConflicts.forEach { c ->
                        Text(conflictText(c), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (memberNames.isNotEmpty()) {
                        Text(
                            "${memberNames.size.toPersian()} نفر با همین شرایط ثبت می‌شوند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                }
                FormSwitchRow(
                    if (active) "فعال" else "غیرفعال",
                    "اگر از واحد رفته یا دیگر در سازمان نیست، غیرفعال کنید؛ در ارزیابی و ثبت سابقهٔ جدید نمایش داده نمی‌شود اما اطلاعاتش حذف نمی‌شود و در گزارش‌ها هست.",
                    active
                ) { active = it }
            }
            if (initial != null && initial.isLeader && existingMembers.isNotEmpty()) {
                // The members always stay listed right under their shift leader.
                FormSection("زیرمجموعه‌های ${initial.name}", icon = "👥") {
                    existingMembers.forEach { n ->
                        Text("• $n", Modifier.padding(start = 6.dp), color = MemberNameColor, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (memberCount > 0) {
                        FormSwitchRow("اعمال تغییرات روی ${memberCount.toPersian()} نفر زیرمجموعه", null, applyToMembers) { applyToMembers = it }
                    }
                }
            } else if (initial != null && initial.isLeader && memberCount > 0) {
                FormSwitchRow("اعمال تغییرات روی ${memberCount.toPersian()} نفر زیرمجموعه", null, applyToMembers) { applyToMembers = it }
            }
        },
        confirmButton = {
            FormSaveButton("ذخیره", onClick = {
                if (name.isNotBlank() && !customOk) {
                    showErrors = true
                } else if (name.isNotBlank() && conflicts.isNotEmpty()) {
                    // a personnel number that is already taken: no registration, an error instead
                    showErrors = true
                    Toast.makeText(context, conflictText(conflicts.first()), Toast.LENGTH_LONG).show()
                } else if (name.isNotBlank()) {
                    // Keep the stored weekday when editing without changing the date, so the schedule does not shift.
                    val weekday = if (initial != null && startDate == initial.startDate) {
                        initial.startWeekday
                    } else {
                        ShiftEngine.persianWeekday(startDate)
                    }
                    val head = Person(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        name = name.trim(),
                        workType = initial?.workType ?: WorkTypes.default,
                        employment = employment,
                        pattern = pattern,
                        startDate = startDate,
                        startWeekday = weekday,
                        active = active,
                        isLeader = isLeader,
                        leaderId = initial?.leaderId,
                        category = category,
                        canEvaluate = initial?.canEvaluate ?: false,
                        shiftName = shiftName,
                        history = initial?.history ?: emptyList(),
                        personnelNumber = normalizePersonnel(personnelNumber),
                        cycle = if (pattern == Pattern.CUSTOM_DAYS) cycleClean else ""
                    )
                    val members = if (isLeader) {
                        memberEntries.map { (n, number) ->
                            Person(
                                id = UUID.randomUUID().toString(),
                                name = n,
                                personnelNumber = number,
                                workType = WorkTypes.default,
                                employment = employment,
                                pattern = pattern,
                                cycle = head.cycle,
                                startDate = startDate,
                                startWeekday = weekday,
                                leaderId = head.id,
                                category = category,
                                shiftName = shiftName
                            )
                        }
                    } else {
                        emptyList()
                    }
                    onSave(head, members, initial != null && initial.isLeader && memberCount > 0 && applyToMembers)
                } else {
                    showErrors = true
                }
            })
        },
        dismissButton = {
            Row {
                if (initial != null && onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("حذف", color = Color.Red, fontWeight = FontWeight.Bold) }
                }
                TextButton(onClick = onDismiss) { Text("انصراف") }
            }
        }
    )

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف نیرو", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "آیا مطمئنی که «${name.trim().ifBlank { initial?.name.orEmpty() }}» حذف شود؟" +
                        if (initial?.isLeader == true && memberCount > 0) " زیرمجموعه‌های او حذف نمی‌شوند." else ""
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("بله، حذف شود", color = Color.Red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("نه") } }
        )
    }

    if (showPicker) {
        JalaliDatePickerDialog(
            initial = startDate,
            title = "انتخاب تاریخ شروع",
            onDismiss = { showPicker = false },
            onPick = { startEpochDay = it.toEpochDay(); showPicker = false }
        )
    }
}
