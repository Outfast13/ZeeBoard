@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zeeboard.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

private fun localStartOfDay(date: LocalDate): Long =
    date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun localEndOfDay(date: LocalDate): Long =
    date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L

private fun pickerMillisToDate(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

private fun dateToPickerMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** Filter bottom sheet: date range, time of day and destructive "clear all". */
@Composable
fun FilterSheet(
    clearLabel: String,
    dateRange: DateRangeFilter,
    timeFilter: TimeFilter,
    onPickDateRange: () -> Unit,
    onClearDateRange: () -> Unit,
    onTimeFilter: (TimeFilterMode) -> Unit,
    onPickCustomTime: () -> Unit,
    onReset: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onReset, enabled = dateRange.isActive || timeFilter.isActive) { Text("Reset") }
            }

            SectionHeader("Date range")
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickDateRange)
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    val from = dateRange.fromTs
                    val label = if (from != null) {
                        val to = dateRange.toTs ?: from
                        "${formatDateOnly(from)} – ${formatDateOnly(to)}"
                    } else {
                        "Any date"
                    }
                    Text(text = label, modifier = Modifier.weight(1f))
                    if (dateRange.isActive) {
                        IconButton(onClick = onClearDateRange) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear date range")
                        }
                    } else {
                        Spacer(Modifier.height(48.dp))
                    }
                }
            }

            SectionHeader("Time of day", modifier = Modifier.padding(top = 8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TimeFilterMode.entries.forEach { mode ->
                    val label = if (mode == TimeFilterMode.CUSTOM && timeFilter.mode == TimeFilterMode.CUSTOM) {
                        "After ${formatMinutesOfDay(timeFilter.afterMinutes)}"
                    } else {
                        mode.label
                    }
                    FilterChip(
                        selected = timeFilter.mode == mode,
                        onClick = { if (mode == TimeFilterMode.CUSTOM) onPickCustomTime() else onTimeFilter(mode) },
                        label = { Text(label) }
                    )
                }
            }

            SectionHeader("Manage", modifier = Modifier.padding(top = 8.dp))
            FilledTonalButton(
                onClick = onClearAll,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(clearLabel)
            }
        }
    }
}

@Composable
fun DateRangeDialog(
    initial: DateRangeFilter,
    onApply: (fromTs: Long?, toTs: Long?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial.fromTs?.let { dateToPickerMillis(localDateOf(it)) },
        initialSelectedEndDateMillis = initial.toTs?.let { dateToPickerMillis(localDateOf(it)) }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val startDate = state.selectedStartDateMillis?.let { pickerMillisToDate(it) }
                    val endDate = state.selectedEndDateMillis?.let { pickerMillisToDate(it) } ?: startDate
                    onApply(startDate?.let { localStartOfDay(it) }, endDate?.let { localEndOfDay(it) })
                }
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onClear) { Text("Clear") } }
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .height(500.dp)
        )
    }
}

@Composable
fun TimeCutoffDialog(
    initialMinutes: Int,
    onApply: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialMinutes / 60,
        initialMinute = initialMinutes % 60,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Show entries after") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onApply(state.hour * 60 + state.minute) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onReset) { Text("Reset") } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}
