package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.AppSettings
import com.example.data.local.AttendanceEntity
import com.example.data.local.AttendanceStatus
import com.example.data.local.StaffEntity
import com.example.i18n.AppStrings
import com.example.reports.ReportGenerator
import com.example.ui.DashboardStats
import com.example.ui.components.SkCard
import com.example.ui.components.StaffAvatar
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyncDot
import com.example.ui.components.SyncStatusBanner
import com.example.ui.theme.LocalSkStatusColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerDashboardScreen(
    stats: DashboardStats,
    settings: AppSettings,
    activeStaff: List<StaffEntity>,
    allAttendance: List<AttendanceEntity>,
    syncInProgress: Boolean,
    strings: AppStrings,
    onSyncNow: () -> Unit,
    onQuickAddStaff: () -> Unit,
    onOpenStaffTab: () -> Unit,
    onOpenReportsTab: () -> Unit,
    onMarkStaffStatus: (empId: String, status: String, date: String) -> Unit,
    onSetStaffOvertime: (empId: String, overtimeMinutes: Int, date: String) -> Unit = { _, _, _ -> }
) {
    val palette = LocalSkStatusColors.current
    val today = remember { ReportGenerator.todayString() }
    var dateOffsetDays by remember { mutableIntStateOf(0) } // 0 = today, -1 = yesterday, etc.
    var registerFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Pending, 2=Present, 3=Late, 4=Absent
    var searchText by remember { mutableStateOf("") }
    var detailTarget by remember { mutableStateOf<Pair<StaffEntity, AttendanceEntity?>?>(null) }
    var overtimeTarget by remember { mutableStateOf<Pair<StaffEntity, AttendanceEntity?>?>(null) }

    val selectedDate = remember(dateOffsetDays) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, dateOffsetDays)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val selectedDateDisplay = remember(dateOffsetDays, selectedDate) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, dateOffsetDays)
        val pretty = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(cal.time)
        if (dateOffsetDays == 0) "$pretty • ${strings.todayLabel}" else pretty
    }

    val dayRecords = remember(allAttendance, selectedDate) {
        allAttendance.filter { it.date == selectedDate }
    }
    val dayByEmp = remember(dayRecords) {
        dayRecords.associateBy { it.empId }
    }

    val totalStaffCount = activeStaff.size
    val presentCount = remember(dayRecords) {
        dayRecords.count { it.status == AttendanceStatus.PRESENT }
    }
    val lateCount = remember(dayRecords) {
        dayRecords.count { it.status == AttendanceStatus.LATE }
    }
    val halfDayCount = remember(dayRecords) {
        dayRecords.count { it.status == AttendanceStatus.HALF_DAY }
    }
    val leaveCount = remember(dayRecords) {
        dayRecords.count { it.status == AttendanceStatus.ON_LEAVE }
    }
    val explicitAbsentCount = remember(dayRecords) {
        dayRecords.count { it.status == AttendanceStatus.ABSENT }
    }
    val unmarkedCount = remember(activeStaff, dayByEmp) {
        activeStaff.count { dayByEmp[it.empId] == null }
    }
    val absentOrPendingCount = explicitAbsentCount + unmarkedCount
    val attendedCount = presentCount + lateCount + halfDayCount

    val filteredStaff = remember(activeStaff, dayByEmp, registerFilter, searchText) {
        activeStaff.filter { st ->
            val rec = dayByEmp[st.empId]
            val matchesSearch = searchText.isBlank() ||
                st.name.contains(searchText, ignoreCase = true) ||
                st.empId.contains(searchText, ignoreCase = true) ||
                st.department.contains(searchText, ignoreCase = true)
            val matchesFilter = when (registerFilter) {
                1 -> rec == null
                2 -> rec?.status == AttendanceStatus.PRESENT || rec?.status == AttendanceStatus.HALF_DAY
                3 -> rec?.status == AttendanceStatus.LATE
                4 -> rec?.status == AttendanceStatus.ABSENT || rec?.status == AttendanceStatus.ON_LEAVE
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Play-Store Style Date Register Header Card
        item {
            SkCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.workplaceName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Shift ${settings.shiftStartTime} – ${settings.shiftEndTime} • ${settings.lateGraceMinutes}m grace",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (dateOffsetDays != 0) {
                            TextButton(onClick = { dateOffsetDays = 0 }) {
                                Text(strings.todayLabel, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { dateOffsetDays-- },
                                modifier = Modifier.testTag("prev_date_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous day"
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = selectedDateDisplay,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { if (dateOffsetDays < 0) dateOffsetDays++ },
                                enabled = dateOffsetDays < 0,
                                modifier = Modifier.testTag("next_date_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next day"
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Live Attendance Progress & 4-Stat Strip (PagarBook / Hajri style)
        item {
            SkCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = strings.todayAttendance,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$attendedCount / $totalStaffCount ${strings.present}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        val pct = if (totalStaffCount > 0) ((attendedCount * 100f) / totalStaffCount).toInt() else 0
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = palette.presentContainer
                        ) {
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.present,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Segmented attendance progress bar
                    val totalFloat = totalStaffCount.coerceAtLeast(1).toFloat()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (presentCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(presentCount / totalFloat)
                                        .fillMaxHeight()
                                        .background(palette.present)
                                )
                            }
                            if (lateCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(lateCount / totalFloat)
                                        .fillMaxHeight()
                                        .background(palette.late)
                                )
                            }
                            if (halfDayCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(halfDayCount / totalFloat)
                                        .fillMaxHeight()
                                        .background(palette.halfDay)
                                )
                            }
                            if (leaveCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(leaveCount / totalFloat)
                                        .fillMaxHeight()
                                        .background(palette.leave)
                                )
                            }
                            val remaining = (totalStaffCount - attendedCount - leaveCount).coerceAtLeast(0)
                            if (remaining > 0) {
                                Spacer(modifier = Modifier.weight(remaining / totalFloat))
                            }
                        }
                    }

                    // 4 crisp KPI pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatPill(
                            label = strings.present,
                            count = presentCount,
                            color = palette.present,
                            bg = palette.presentContainer,
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = strings.late,
                            count = lateCount,
                            color = palette.late,
                            bg = palette.lateContainer,
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = strings.absent,
                            count = absentOrPendingCount,
                            color = palette.absent,
                            bg = palette.absentContainer,
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = strings.onLeave,
                            count = leaveCount,
                            color = palette.leave,
                            bg = palette.leaveContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. Quick Action Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onQuickAddStaff,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("dashboard_add_staff_button")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.addStaff, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onOpenStaffTab,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.staffTab, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onOpenReportsTab,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.reportsTab, maxLines = 1)
                }
            }
        }

        // 4. Google Sheets Live Sync Banner
        item {
            SyncStatusBanner(
                settings = settings,
                pendingCount = stats.pendingSyncCount,
                syncInProgress = syncInProgress,
                strings = strings,
                onSyncNow = onSyncNow
            )
        }

        // 5. Attendance Register Search & Filter Chips
        if (activeStaff.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Attendance Register (${filteredStaff.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (stats.pendingSyncCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.CloudSync,
                                    contentDescription = null,
                                    tint = palette.pending,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${stats.pendingSyncCount} sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.pending
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Search staff name, ID or dept...") },
                        shape = MaterialTheme.shapes.medium,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = registerFilter == 0,
                            onClick = { registerFilter = 0 },
                            label = { Text("${strings.allFilter} (${activeStaff.size})") }
                        )
                        FilterChip(
                            selected = registerFilter == 1,
                            onClick = { registerFilter = 1 },
                            label = { Text("${strings.notMarked} ($unmarkedCount)") }
                        )
                        FilterChip(
                            selected = registerFilter == 2,
                            onClick = { registerFilter = 2 },
                            label = { Text("${strings.present} (${presentCount + halfDayCount})") }
                        )
                        FilterChip(
                            selected = registerFilter == 3,
                            onClick = { registerFilter = 3 },
                            label = { Text("${strings.late} ($lateCount)") }
                        )
                        FilterChip(
                            selected = registerFilter == 4,
                            onClick = { registerFilter = 4 },
                            label = { Text("${strings.absent} (${explicitAbsentCount + leaveCount})") }
                        )
                    }
                }
            }
        }

        // 6. Staff Register Rows
        if (activeStaff.isEmpty()) {
            item {
                SkCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            modifier = Modifier.size(52.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.padding(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No Staff Added Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Add your SK Namkeen employees to start marking daily attendance, GPS, and payroll.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onQuickAddStaff,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.addStaff)
                        }
                    }
                }
            }
        } else if (filteredStaff.isEmpty()) {
            item {
                SkCard {
                    Text(
                        text = strings.noDataYet,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredStaff, key = { it.empId }) { staff ->
                val rec = dayByEmp[staff.empId]
                SkCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { detailTarget = staff to rec },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatar(
                                name = staff.name,
                                photoPath = staff.facePhotoPath,
                                faceRegistered = staff.faceRegistered,
                                size = 44.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val isNight = staff.shiftType.equals("NIGHT", ignoreCase = true)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = staff.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isNight) MaterialTheme.colorScheme.secondaryContainer else palette.lateContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isNight) Icons.Default.NightsStay else Icons.Default.WbSunny,
                                                contentDescription = null,
                                                modifier = Modifier.size(11.dp),
                                                tint = if (isNight) MaterialTheme.colorScheme.onSecondaryContainer else palette.late
                                            )
                                            Text(
                                                text = if (isNight) "Night" else "Day",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isNight) MaterialTheme.colorScheme.onSecondaryContainer else palette.late
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${staff.empId} • ${staff.department} • ₹${staff.dailyWage.toInt()}/d",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (rec != null) {
                                StatusBadge(status = rec.status, strings = strings)
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = strings.notMarked,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (rec != null) {
                                    Text(
                                        text = "In ${rec.checkInTime.ifBlank { "-" }}  •  Out ${rec.checkOutTime.ifBlank { "-" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (rec.gpsVerified) {
                                            Icon(Icons.Default.LocationOn, contentDescription = "GPS", tint = palette.present, modifier = Modifier.size(14.dp))
                                        }
                                        if (rec.faceVerified) {
                                            Icon(Icons.Default.Face, contentDescription = "Face", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                        }
                                        if (rec.overtimeMinutes > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "OT +${String.format(Locale.US, "%.1f", rec.overtimeMinutes / 60.0)}h",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        SyncDot(syncStatus = rec.syncStatus)
                                    }
                                } else {
                                    Text(
                                        text = "Shift ${staff.shiftStart} – ${staff.shiftEnd}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = { overtimeTarget = staff to rec },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("ot_button_${staff.empId}"),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if ((rec?.overtimeMinutes ?: 0) > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if ((rec?.overtimeMinutes ?: 0) > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if ((rec?.overtimeMinutes ?: 0) > 0) "OT ${rec!!.overtimeMinutes}m" else "OT",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QuickStatusButton(
                                label = "P",
                                selected = rec?.status == AttendanceStatus.PRESENT,
                                activeColor = palette.present,
                                activeBg = palette.presentContainer,
                                onClick = { onMarkStaffStatus(staff.empId, AttendanceStatus.PRESENT, selectedDate) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickStatusButton(
                                label = "L",
                                selected = rec?.status == AttendanceStatus.LATE,
                                activeColor = palette.late,
                                activeBg = palette.lateContainer,
                                onClick = { onMarkStaffStatus(staff.empId, AttendanceStatus.LATE, selectedDate) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickStatusButton(
                                label = "HD",
                                selected = rec?.status == AttendanceStatus.HALF_DAY,
                                activeColor = palette.halfDay,
                                activeBg = palette.halfDayContainer,
                                onClick = { onMarkStaffStatus(staff.empId, AttendanceStatus.HALF_DAY, selectedDate) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickStatusButton(
                                label = "A",
                                selected = rec?.status == AttendanceStatus.ABSENT,
                                activeColor = palette.absent,
                                activeBg = palette.absentContainer,
                                onClick = { onMarkStaffStatus(staff.empId, AttendanceStatus.ABSENT, selectedDate) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickStatusButton(
                                label = "Lv",
                                selected = rec?.status == AttendanceStatus.ON_LEAVE,
                                activeColor = palette.leave,
                                activeBg = palette.leaveContainer,
                                onClick = { onMarkStaffStatus(staff.empId, AttendanceStatus.ON_LEAVE, selectedDate) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 7. Clean Monthly Overview Card
        item {
            SkCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "${strings.monthlySummary} (${ReportGenerator.currentMonthPrefix()})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MiniSummaryStat(strings.present, stats.monthlyPresent, palette.present)
                        MiniSummaryStat(strings.late, stats.monthlyLate, palette.late)
                        MiniSummaryStat(strings.halfDay, stats.monthlyHalfDay, palette.halfDay)
                        MiniSummaryStat(strings.onLeave, stats.monthlyLeaves, palette.leave)
                    }
                }
            }
        }
    }

    detailTarget?.let { (staff, rec) ->
        Dialog(onDismissRequest = { detailTarget = null }) {
            SkCard(shape = MaterialTheme.shapes.large) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StaffAvatar(
                            name = staff.name,
                            photoPath = staff.facePhotoPath,
                            faceRegistered = staff.faceRegistered,
                            size = 50.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(staff.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${staff.empId} • ${staff.department} (${staff.designation})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider()
                    DetailRow("Date", selectedDate)
                    DetailRow("Status", rec?.status ?: strings.notMarked)
                    DetailRow("Punch In", rec?.checkInTime?.ifBlank { "-" } ?: "-")
                    DetailRow("Punch Out", rec?.checkOutTime?.ifBlank { "-" } ?: "-")
                    DetailRow(
                        strings.shiftTypeLabel,
                        if (staff.shiftType.equals("NIGHT", ignoreCase = true)) strings.nightShift else strings.dayShift
                    )
                    DetailRow("Shift", "${staff.shiftStart} – ${staff.shiftEnd}")
                    val otMins = rec?.overtimeMinutes ?: 0
                    DetailRow(
                        strings.overtimeLabel,
                        "$otMins min (${String.format(Locale.US, "%.1f", otMins / 60.0)}h)"
                    )
                    DetailRow("Daily Wage", "₹${staff.dailyWage.toInt()}")
                    if (rec != null && rec.notes.isNotBlank()) {
                        DetailRow("Notes", rec.notes)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { detailTarget = null }) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }

    overtimeTarget?.let { (staff, rec) ->
        val initialMins = rec?.overtimeMinutes ?: 0
        var hoursText by remember(staff.empId, selectedDate) { mutableStateOf((initialMins / 60).toString()) }
        var minsText by remember(staff.empId, selectedDate) { mutableStateOf((initialMins % 60).toString()) }

        Dialog(onDismissRequest = { overtimeTarget = null }) {
            SkCard(shape = MaterialTheme.shapes.large) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${strings.overtimeLabel} — ${staff.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$selectedDate • ${if (staff.shiftType.equals("NIGHT", true)) strings.nightShift else strings.dayShift}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0, 60, 120, 180, 240).forEach { preset ->
                            val curTotal = (hoursText.toIntOrNull() ?: 0) * 60 + (minsText.toIntOrNull() ?: 0)
                            FilterChip(
                                selected = curTotal == preset,
                                onClick = {
                                    hoursText = (preset / 60).toString()
                                    minsText = (preset % 60).toString()
                                },
                                label = { Text("${preset / 60}h") }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hoursText,
                            onValueChange = { v -> hoursText = v.filter { it.isDigit() }.take(2) },
                            label = { Text("Hours") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minsText,
                            onValueChange = { v -> minsText = v.filter { it.isDigit() }.take(2) },
                            label = { Text("Minutes") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { overtimeTarget = null }) {
                            Text(strings.cancel)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val h = (hoursText.toIntOrNull() ?: 0).coerceIn(0, 12)
                                val m = (minsText.toIntOrNull() ?: 0).coerceIn(0, 59)
                                onSetStaffOvertime(staff.empId, (h * 60) + m, selectedDate)
                                overtimeTarget = null
                            },
                            modifier = Modifier.testTag("save_ot_button")
                        ) {
                            Text(strings.save)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    count: Int,
    color: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickStatusButton(
    label: String,
    selected: Boolean,
    activeColor: Color,
    activeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.height(48.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (selected) activeColor else activeBg.copy(alpha = 0.65f),
            contentColor = if (selected) Color.White else activeColor
        )
    ) {
        Text(text = label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun MiniSummaryStat(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
