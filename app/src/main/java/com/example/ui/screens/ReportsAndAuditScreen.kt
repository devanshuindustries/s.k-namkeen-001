package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AttendanceEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.LeaveEntity
import com.example.data.local.LeaveStatus
import com.example.data.local.StaffEntity
import com.example.i18n.AppStrings
import com.example.reports.ReportGenerator
import com.example.reports.SalaryRow
import com.example.ui.components.SkCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyncDot
import com.example.ui.theme.LocalSkStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsAndAuditScreen(
    staffList: List<StaffEntity>,
    allAttendance: List<AttendanceEntity>,
    allLeaves: List<LeaveEntity>,
    auditLogs: List<AuditLogEntity>,
    strings: AppStrings,
    onApproveRejectLeave: (leaveId: String, status: String) -> Unit
) {
    val context = LocalContext.current
    var mainTab by remember { mutableIntStateOf(0) } // 0 = Reports, 1 = Leaves, 2 = Audit
    var reportPeriod by remember { mutableIntStateOf(2) } // 0=Daily, 1=Weekly, 2=Monthly, 3=By Staff, 4=Salary
    var selectedEmpId by remember { mutableStateOf(staffList.firstOrNull()?.empId ?: "") }

    val today = ReportGenerator.todayString()
    val weekStart = ReportGenerator.weekStartString()
    val monthPrefix = ReportGenerator.currentMonthPrefix()

    val filteredAttendance = remember(allAttendance, reportPeriod, selectedEmpId, today, weekStart, monthPrefix) {
        when (reportPeriod) {
            0 -> allAttendance.filter { it.date == today }
            1 -> allAttendance.filter { it.date >= weekStart }
            2 -> allAttendance.filter { it.date.startsWith(monthPrefix) }
            3 -> allAttendance.filter { selectedEmpId.isBlank() || it.empId == selectedEmpId }
            else -> allAttendance.filter { it.date.startsWith(monthPrefix) }
        }
    }

    val salaryRows = remember(staffList, allAttendance, allLeaves, monthPrefix) {
        ReportGenerator.computeSalarySummary(staffList, allAttendance, allLeaves, monthPrefix)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            SegmentedButton(
                selected = mainTab == 0,
                onClick = { mainTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 3)
            ) {
                Text(strings.reportsTab)
            }
            SegmentedButton(
                selected = mainTab == 1,
                onClick = { mainTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 3)
            ) {
                val pendingLeaves = allLeaves.count { it.status == LeaveStatus.PENDING }
                Text(if (pendingLeaves > 0) "${strings.leaveRequests} ($pendingLeaves)" else strings.leaveRequests)
            }
            SegmentedButton(
                selected = mainTab == 2,
                onClick = { mainTab = 2 },
                shape = SegmentedButtonDefaults.itemShape(2, 3)
            ) {
                Text(strings.auditLog)
            }
        }

        when (mainTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                0 to strings.daily,
                                1 to strings.weekly,
                                2 to strings.monthly,
                                3 to strings.employeeWise,
                                4 to strings.salarySummary
                            ).forEach { (idx, label) ->
                                FilterChip(
                                    selected = reportPeriod == idx,
                                    onClick = { reportPeriod = idx },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    if (reportPeriod == 3 && staffList.isNotEmpty()) {
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                staffList.forEach { st ->
                                    FilterChip(
                                        selected = selectedEmpId == st.empId,
                                        onClick = { selectedEmpId = st.empId },
                                        label = { Text("${st.empId} • ${st.name}") }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    ReportGenerator.exportCsvAndShare(
                                        context = context,
                                        title = "Attendance & Salary ($monthPrefix)",
                                        attendanceList = filteredAttendance,
                                        salaryRows = salaryRows
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_csv_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.exportCsv)
                            }
                            OutlinedButton(
                                onClick = {
                                    ReportGenerator.printAttendanceReport(
                                        context = context,
                                        title = "Attendance Report ($monthPrefix)",
                                        attendanceList = filteredAttendance,
                                        salaryRows = salaryRows
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("print_report_button")
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.printReport)
                            }
                        }
                    }

                    if (reportPeriod == 4) {
                        if (salaryRows.isEmpty()) {
                            item { EmptyCard(strings.noDataYet) }
                        } else {
                            item {
                                val totalPayroll = salaryRows.sumOf { it.totalPay }
                                val totalPayableDays = salaryRows.sumOf { it.payableDays }
                                val totalOtHours = salaryRows.sumOf { it.overtimeHours }
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${strings.salarySummary} ($monthPrefix)",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = "${salaryRows.size} Staff • ${String.format(Locale.US, "%.1f", totalPayableDays)}d • OT ${String.format(Locale.US, "%.1f", totalOtHours)}h",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Text(
                                            text = "₹${String.format(Locale.US, "%.0f", totalPayroll)}",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            items(salaryRows, key = { it.empId }) { row ->
                                SalarySummaryCard(row = row, monthPrefix = monthPrefix, strings = strings)
                            }
                        }
                    } else {
                        if (filteredAttendance.isEmpty()) {
                            item { EmptyCard(strings.noDataYet) }
                        } else {
                            items(filteredAttendance, key = { it.attendanceId }) { rec ->
                                SkCard {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${rec.staffName} (${rec.empId})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${rec.date} • In ${rec.checkInTime.ifBlank { "-" }} / Out ${rec.checkOutTime.ifBlank { "-" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusBadge(status = rec.status, strings = strings)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (allLeaves.isEmpty()) {
                        item { EmptyCard(strings.noDataYet) }
                    } else {
                        items(allLeaves, key = { it.leaveId }) { lv ->
                            LeaveApprovalCard(
                                leave = lv,
                                strings = strings,
                                onApprove = { onApproveRejectLeave(lv.leaveId, LeaveStatus.APPROVED) },
                                onReject = { onApproveRejectLeave(lv.leaveId, LeaveStatus.REJECTED) }
                            )
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (auditLogs.isEmpty()) {
                        item { EmptyCard(strings.noDataYet) }
                    } else {
                        items(auditLogs, key = { it.auditId }) { log ->
                            val timeStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                                .format(Date(log.timestamp))
                            SkCard {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.History,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = log.action,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        SyncDot(syncStatus = log.syncStatus)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${log.actorName} (${log.actorRole}) • $timeStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (log.details.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = log.details,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SalarySummaryCard(row: SalaryRow, monthPrefix: String, strings: AppStrings) {
    val palette = LocalSkStatusColors.current
    val context = LocalContext.current
    SkCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${row.empId} • ${row.department} • ${row.shiftType}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = palette.presentContainer
                ) {
                    Text(
                        text = "₹${String.format(Locale.US, "%.0f", row.totalPay)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.present,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${strings.present}: ${row.presentDays}  •  ${strings.late}: ${row.lateDays}  •  ${strings.halfDay}: ${row.halfDays}  •  ${strings.onLeave}: ${row.leaveDays}",
                style = MaterialTheme.typography.bodySmall
            )
            if (row.overtimeMinutes > 0) {
                Text(
                    text = "${strings.overtimeLabel}: ${String.format(Locale.US, "%.1f", row.overtimeHours)}h (+₹${String.format(Locale.US, "%.0f", row.overtimePay)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.late,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.payableDays}: ${String.format(Locale.US, "%.1f", row.payableDays)} @ ₹${row.dailyRate.toInt()}/d",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                androidx.compose.material3.TextButton(
                    onClick = {
                        val slipText = buildString {
                            append("SK Namkeen — Salary Slip ($monthPrefix)\n")
                            append("Name: ${row.name} (${row.empId})\n")
                            append("Dept: ${row.department} • Shift: ${row.shiftType}\n")
                            append("Present: ${row.presentDays}, Late: ${row.lateDays}, Half-Day: ${row.halfDays}, Leave: ${row.leaveDays}\n")
                            append("Base Pay (${String.format(Locale.US, "%.1f", row.payableDays)}d @ ₹${row.dailyRate.toInt()}): ₹${String.format(Locale.US, "%.0f", row.estimatedSalary)}\n")
                            if (row.overtimeMinutes > 0) {
                                append("OT (${String.format(Locale.US, "%.1f", row.overtimeHours)} hrs): +₹${String.format(Locale.US, "%.0f", row.overtimePay)}\n")
                            }
                            append("Total Pay: ₹${String.format(Locale.US, "%.0f", row.totalPay)}")
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, slipText)
                        }
                        context.startActivity(Intent.createChooser(intent, strings.shareSalarySlip))
                    }
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.shareSalarySlip)
                }
            }
        }
    }
}

@Composable
private fun LeaveApprovalCard(
    leave: LeaveEntity,
    strings: AppStrings,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val palette = LocalSkStatusColors.current
    SkCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${leave.staffName} (${leave.empId})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${leave.leaveType}: ${leave.startDate} → ${leave.endDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                StatusBadge(status = leave.status, strings = strings)
            }
            if (leave.reason.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(text = leave.reason, style = MaterialTheme.typography.bodySmall)
            }
            if (leave.status == LeaveStatus.PENDING) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onApprove,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("approve_leave_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.approve)
                    }
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = palette.absent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.reject, color = palette.absent)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCard(message: String) {
    SkCard {
        Text(
            text = message,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
