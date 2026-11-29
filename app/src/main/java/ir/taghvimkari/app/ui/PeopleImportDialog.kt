package ir.taghvimkari.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.taghvimkari.app.data.ShareBytes
import ir.taghvimkari.app.data.Xlsx
import ir.taghvimkari.app.data.XlsxReader
import ir.taghvimkari.app.domain.PEOPLE_SHEET_HEADERS
import ir.taghvimkari.app.domain.PeopleSheetResult
import ir.taghvimkari.app.domain.peopleFromRows
import ir.taghvimkari.app.domain.peopleSheetTemplate
import ir.taghvimkari.app.domain.toPersian
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Registers many people from an Excel (.xlsx) or .csv file whose first row has the column names of [PEOPLE_SHEET_HEADERS]. */
@Composable
fun PeopleImportDialog(viewModel: PeopleViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<PeopleSheetResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            error = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalArgumentException("فایل باز نشد.")
                    require(bytes.size <= 5_000_000) { "فایل بیش از حد بزرگ است." }
                    peopleFromRows(XlsxReader.readRows(bytes), viewModel.people)
                }
            }.onSuccess { result = it }
                .onFailure { result = null; error = "فایل خوانده نشد؛ فقط xlsx یا csv با ستون‌های نمونه." }
        }
    }

    val ready = result?.people.orEmpty()
    FormDialog(
        title = "ورود از اکسل",
        icon = "📥",
        onDismiss = onDismiss,
        content = {
            FormSection("فرمت فایل", icon = "📄") {
                Text(PEOPLE_SHEET_HEADERS.joinToString(" | "), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val ok = ShareBytes.share(
                                context, "taghvim-people-sample.xlsx", Xlsx.MIME,
                                Xlsx.build("نیروها", peopleSheetTemplate(), listOf(24, 16, 16, 12, 12, 12, 14)),
                                "فایل نمونه"
                            )
                            if (!ok) Toast.makeText(context, "ساخت فایل نمونه انجام نشد.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("فایل نمونه") }
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) { Text("انتخاب فایل") }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            result?.let { r ->
                FormSection("نتیجه", icon = "✅") {
                    Text("${r.people.size.toPersian()} نفر آمادهٔ ثبت", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    if (r.skipped.isNotEmpty()) {
                        Text("${r.skipped.size.toPersian()} ردیف ثبت نمی‌شود:", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                        r.skipped.take(8).forEach {
                            Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        if (r.skipped.size > 8) Text("و ${(r.skipped.size - 8).toPersian()} مورد دیگر", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            FormSaveButton(if (ready.isEmpty()) "ثبت" else "ثبت ${ready.size.toPersian()} نفر", onClick = {
                if (ready.isNotEmpty()) {
                    viewModel.addMany(ready)
                    onDismiss()
                }
            })
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
