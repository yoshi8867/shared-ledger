package com.yoshi0311.sharedledger.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yoshi0311.sharedledger.data.export.ExportFilter
import com.yoshi0311.sharedledger.data.export.NO_CATEGORY
import com.yoshi0311.sharedledger.data.export.Xlsx
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 설정 「데이터」의 내보내기 항목. 누르면 조건을 고르는 창이 뜨고, 저장할 곳을 고르면 xlsx 로 쓴다 */
@Composable
fun ExportSection(snackbar: SnackbarHostState, vm: ExportViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Xlsx.MIME)) { uri ->
        if (uri != null) { open = false; vm.export(uri) }
    }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    ListItem(
        headlineContent = { Text("데이터 내보내기") },
        supportingContent = { Text(if (state.busy) "내보내는 중..." else "거래 내역을 엑셀(xlsx) 파일로 저장") },
        modifier = Modifier.fillMaxWidth().clickable(enabled = !state.busy) { vm.open(); open = true },
    )
    if (open) ExportDialog(state, vm::setFilter, onDismiss = { open = false }) {
        save.launch("가계부_${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}.xlsx")
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ExportDialog(state: ExportUiState, onFilter: (ExportFilter) -> Unit, onDismiss: () -> Unit, onExport: () -> Unit) {
    val f = state.filter
    var pick by remember { mutableStateOf<String?>(null) } // "from" | "to"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("데이터 내보내기") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Label("종류")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(null to "전체", "expense" to "지출", "income" to "수입").forEach { (type, name) ->
                        // 종류를 바꾸면 고른 구분은 지운다(지출 구분과 수입 구분이 따로라서)
                        SegmentedButton(selected = f.type == type, onClick = { onFilter(f.copy(type = type, categories = emptySet())) },
                            label = { Text(name) }, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f))
                    }
                }
                Label("기간")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { pick = "from" }, modifier = Modifier.weight(1f)) { Text(f.from ?: "처음부터") }
                    Text("~")
                    OutlinedButton(onClick = { pick = "to" }, modifier = Modifier.weight(1f)) { Text(f.to ?: "끝까지") }
                }
                if (f.from != null || f.to != null) TextButton(onClick = { onFilter(f.copy(from = null, to = null)) }) { Text("기간 전체로") }
                Label("구분 (안 고르면 전부)")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val shown = state.categories.filter { f.type == null || it.type == f.type }
                    (shown.map { it.id to it.name } + (NO_CATEGORY to "구분 없음")).forEach { (id, name) ->
                        FilterChip(selected = id in f.categories, label = { Text(name) },
                            onClick = { onFilter(f.copy(categories = if (id in f.categories) f.categories - id else f.categories + id)) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(if (state.loading) "불러오는 중..." else "내보낼 거래 ${state.count}건",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = { TextButton(onClick = onExport, enabled = !state.loading && state.count > 0) { Text("내보내기") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )

    pick?.let { which ->
        val utcDay = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") } } // 날짜 고르개는 UTC 자정을 준다
        val picker = rememberDatePickerState(initialSelectedDateMillis = (if (which == "from") f.from else f.to)?.let { utcDay.parse(it)?.time })
        DatePickerDialog(
            onDismissRequest = { pick = null },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { ms ->
                        val day = utcDay.format(Date(ms))
                        // 첫날이 끝날보다 뒤가 되면 다른 쪽도 같은 날로 맞춘다
                        onFilter(if (which == "from") f.copy(from = day, to = f.to?.let { maxOf(it, day) }) else f.copy(to = day, from = f.from?.let { minOf(it, day) }))
                    }
                    pick = null
                }) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { pick = null }) { Text("취소") } },
        ) { DatePicker(state = picker) }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
