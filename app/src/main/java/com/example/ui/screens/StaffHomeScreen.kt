package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.data.local.AppSettings
import com.example.data.local.AttendanceEntity
import com.example.data.local.AttendanceStatus
import com.example.data.local.LeaveEntity
import com.example.data.local.StaffEntity
import com.example.i18n.AppStrings
import com.example.reports.ReportGenerator
import com.example.reports.ShiftCalculator
import com.example.ui.CheckActionFeedback
import com.example.ui.components.FaceCameraDialog
import com.example.ui.components.SkBrandTopBar
import com.example.ui.components.StaffAvatar
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyncDot
import com.example.ui.theme.LocalSkStatusColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Save
import androidx.compose.ui.text.input.KeyboardType

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.components.SkCard

@Composable
fun StaffHomeScreen(
    staff: StaffEntity?,
    settings: AppSettings,
    strings: AppStrings,
    myAttendance: List<AttendanceEntity>,
    myLeaves: List<LeaveEntity>,
    checkFeedback: CheckActionFeedback,
    onToggleLanguage: () -> Unit,
    onLogout: () -> Unit,
    onPerformAttendance: (isCheckOut: Boolean, faceBitmap: Bitmap?) -> Unit,
    onSelfRegisterFace: (faceBitmap: Bitmap) -> Unit,
    onUpdateOwnProfile: (phone: String, aadhaarLast4: String, newPassword: String) -> Unit,
    onSubmitLeave: (startDate: String, endDate: String, type: String, reason: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Attendance, 1 = Leaves, 2 = Profile
    androidx.activity.compose.BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    Scaffold(
        topBar = {
            SkBrandTopBar(
                title = staff?.name ?: settings.sessionEmpName,
                subtitle = "${settings.sessionEmpId} • ${strings.appTitle}",
                language = settings.language,
                onToggleLanguage = onToggleLanguage,
                onLogout = onLogout,
                strings = strings
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        colors = navColors,
                        icon = { Icon(Icons.Default.CheckCircle, contentDescription = strings.attendanceTab) },
                        label = { Text(strings.attendanceTab) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        colors = navColors,
                        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = strings.leavesTab) },
                        label = { Text(strings.leavesTab) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        colors = navColors,
                        icon = { Icon(Icons.Default.VerifiedUser, contentDescription = strings.profileTab) },
                        label = { Text(strings.profileTab) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> StaffAttendanceTab(
                    staff = staff,
                    settings = settings,
                    strings = strings,
                    myAttendance = myAttendance,
                    checkFeedback = checkFeedback,
                    onPerformAttendance = onPerformAttendance,
                    onSelfRegisterFace = onSelfRegisterFace,
                    onOpenProfile = { selectedTab = 2 }
                )
                1 -> StaffLeavesTab(
                    strings = strings,
                    myLeaves = myLeaves,
                    onSubmitLeave = onSubmitLeave
                )
                2 -> StaffProfileTab(
                    staff = staff,
                    settings = settings,
                    strings = strings,
                    onSelfRegisterFace = onSelfRegisterFace,
                    onUpdateOwnProfile = onUpdateOwnProfile
                )
            }
        }
    }
}

@Composable
private fun StaffAttendanceTab(
    staff: StaffEntity?,
    settings: AppSettings,
    strings: AppStrings,
    myAttendance: List<AttendanceEntity>,
    checkFeedback: CheckActionFeedback,
    onPerformAttendance: (isCheckOut: Boolean, faceBitmap: Bitmap?) -> Unit,
    onSelfRegisterFace: (faceBitmap: Bitmap) -> Unit,
    onOpenProfile: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalSkStatusColors.current
    val today = ReportGenerator.todayString()
    val isNightShift = ShiftCalculator.isNightShift(
        staff?.shiftStart ?: settings.shiftStartTime,
        staff?.shiftEnd ?: settings.shiftEndTime,
        staff?.shiftType ?: ""
    )
    val todayRecord = remember(myAttendance, today, isNightShift) {
        val exactToday = myAttendance.firstOrNull { it.date == today }
        if (exactToday != null || !isNightShift) {
            exactToday
        } else {
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            val yesterday = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            val openYesterday = myAttendance.firstOrNull {
                it.date == yesterday && it.checkInTime.isNotBlank() && it.checkOutTime.isBlank()
            }
            openYesterday
        }
    }

    var liveClock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            liveClock = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date())
            delay(1000L)
        }
    }

    var pendingCheckOutAction by remember { mutableStateOf<Boolean?>(null) }
    var showFaceCapture by remember { mutableStateOf(false) }
    var showSelfRegisterCamera by remember { mutableStateOf(false) }
    var localFlowError by remember { mutableStateOf("") }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val isCheckOut = pendingCheckOutAction
        if (isCheckOut == null) {
            pendingCheckOutAction = null
            return@rememberLauncherForActivityResult
        }
        if (granted || !settings.requireGpsVerification) {
            localFlowError = ""
            if (settings.requireFaceVerification) {
                showFaceCapture = true
            } else {
                onPerformAttendance(isCheckOut, null)
                pendingCheckOutAction = null
            }
        } else {
            localFlowError = "Location permission denied. Enable GPS access to punch attendance."
            pendingCheckOutAction = null
        }
    }

    fun startCheckFlow(isCheckOut: Boolean) {
        if (staff == null) return
        localFlowError = ""
        if (settings.requireFaceVerification && !staff.faceRegistered) {
            return
        }
        pendingCheckOutAction = isCheckOut
        if (settings.requireGpsVerification) {
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
                return
            }
        }
        if (settings.requireFaceVerification) {
            showFaceCapture = true
        } else {
            onPerformAttendance(isCheckOut, null)
            pendingCheckOutAction = null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live Clock, Working Timer & Check-In / Check-Out Hero Card
        item {
            val isCheckedIn = todayRecord != null && todayRecord.checkInTime.isNotBlank()
            val isCheckedOut = todayRecord != null && todayRecord.checkOutTime.isNotBlank()
            val workedText = remember(liveClock, todayRecord) {
                if (todayRecord != null && todayRecord.checkInEpoch > 0L) {
                    val endEpoch = if (todayRecord.checkOutEpoch > 0L) todayRecord.checkOutEpoch else System.currentTimeMillis()
                    val mins = ((endEpoch - todayRecord.checkInEpoch).coerceAtLeast(0L) / 60_000L).toInt()
                    val h = mins / 60
                    val m = mins % 60
                    String.format(Locale.US, "%02dh %02dm", h, m)
                } else {
                    "00h 00m"
                }
            }

            SkCard(shape = MaterialTheme.shapes.large) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.workplaceName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = liveClock,
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "$today • Shift ${staff?.shiftStart ?: settings.shiftStartTime}–${staff?.shiftEnd ?: settings.shiftEndTime}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (todayRecord != null) {
                            StatusBadge(status = todayRecord.status, strings = strings)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isNightShift) MaterialTheme.colorScheme.secondaryContainer else palette.lateContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isNightShift) Icons.Default.NightsStay else Icons.Default.WbSunny,
                                    contentDescription = null,
                                    tint = if (isNightShift) MaterialTheme.colorScheme.onSecondaryContainer else palette.late,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isNightShift) strings.nightShift else strings.dayShift,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isNightShift) MaterialTheme.colorScheme.onSecondaryContainer else palette.late,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (staff?.faceRegistered == true) palette.presentContainer else palette.lateContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Face,
                                    contentDescription = null,
                                    tint = if (staff?.faceRegistered == true) palette.present else palette.late,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (staff?.faceRegistered == true) strings.faceVerified else strings.faceNotRegisteredTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (staff?.faceRegistered == true) palette.present else palette.late,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (isCheckedIn) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Timer,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = workedText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        val todayOtMins = todayRecord?.overtimeMinutes ?: 0
                        if (todayOtMins > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "OT +${String.format(Locale.US, "%.1f", todayOtMins / 60.0)}h",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Self Face Registration & Profile Onboarding Card when face not yet registered
                    if (settings.requireFaceVerification && staff?.faceRegistered != true) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = palette.lateContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Face, contentDescription = null, tint = palette.late)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = strings.faceNotRegisteredTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.late,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = strings.staffFaceSetupHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { showSelfRegisterCamera = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("staff_self_register_face_button")
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.registerMyFace)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenProfile,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("staff_open_profile_button")
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.profileTab)
                                    }
                                }
                            }
                        }
                    } else {
                        val canCheckIn = !isCheckedIn
                        val canCheckOut = isCheckedIn && !isCheckedOut

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { startCheckFlow(isCheckOut = false) },
                                enabled = canCheckIn && !checkFeedback.inProgress,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.present),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("staff_checkin_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.punchIn, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { startCheckFlow(isCheckOut = true) },
                                enabled = canCheckOut && !checkFeedback.inProgress,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("staff_checkout_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.punchOut, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (todayRecord != null) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "In: ${todayRecord.checkInTime.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.present
                                )
                                Text(
                                    text = "${strings.workedHoursLabel}: $workedText",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Out: ${todayRecord.checkOutTime.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (checkFeedback.inProgress || checkFeedback.message.isNotBlank() || localFlowError.isNotBlank()) {
                        val showErr = localFlowError.isNotBlank() || checkFeedback.isError
                        val msg = if (localFlowError.isNotBlank()) localFlowError else checkFeedback.message
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (showErr) palette.absentContainer else palette.presentContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (checkFeedback.inProgress && localFlowError.isBlank()) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (showErr) palette.absent else palette.present
                                )
                            }
                        }
                    }
                }
            }
        }

        // Employee's Own Monthly Attendance & Pay Summary Card
        if (staff != null) {
            item {
                val monthPrefix = ReportGenerator.currentMonthPrefix()
                val monthList = myAttendance.filter { it.date.startsWith(monthPrefix) }
                val presentCount = monthList.count { it.status == AttendanceStatus.PRESENT }
                val lateCount = monthList.count { it.status == AttendanceStatus.LATE }
                val halfCount = monthList.count { it.status == AttendanceStatus.HALF_DAY }
                val payable = presentCount + lateCount + (halfCount * 0.5)
                val dailyRate = if (staff.dailyWage > 0.0) staff.dailyWage else staff.monthlySalary / 30.0
                val estPay = payable * dailyRate
                val totalOtMins = monthList.sumOf { it.overtimeMinutes.coerceAtLeast(0) }
                val otHours = totalOtMins / 60.0
                val otRate = if (staff.otHourlyRate > 0.0) staff.otHourlyRate else (dailyRate / 8.0)
                val otPay = otHours * otRate
                val totalPay = estPay + otPay

                SkCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "${strings.monthlySummary} ($monthPrefix)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StaffMiniMetric(
                                label = strings.payableDays,
                                value = String.format(Locale.US, "%.1f", payable),
                                color = MaterialTheme.colorScheme.primary,
                                bg = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            StaffMiniMetric(
                                label = "OT",
                                value = "${String.format(Locale.US, "%.1f", otHours)}h",
                                color = palette.late,
                                bg = palette.lateContainer,
                                modifier = Modifier.weight(1f)
                            )
                            StaffMiniMetric(
                                label = strings.totalPayLabel,
                                value = "₹${String.format(Locale.US, "%.0f", totalPay)}",
                                color = palette.present,
                                bg = palette.presentContainer,
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                        if (otPay > 0.0) {
                            Text(
                                text = "Base ₹${String.format(Locale.US, "%.0f", estPay)} + ${strings.otPayLabel} ₹${String.format(Locale.US, "%.0f", otPay)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Monthly Attendance Calendar
        item {
            MonthlyAttendanceCalendarCard(
                myAttendance = myAttendance,
                strings = strings
            )
        }

        // Personal Attendance History
        item {
            Text(
                text = strings.attendanceHistory,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (myAttendance.isEmpty()) {
            item {
                SkCard {
                    Text(
                        text = strings.noDataYet,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(myAttendance, key = { it.attendanceId }) { rec ->
                SkCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${rec.date} • ${if (rec.shiftType.equals("NIGHT", true)) "Night" else "Day"}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "In: ${rec.checkInTime.ifBlank { "-" }} • Out: ${rec.checkOutTime.ifBlank { "-" }}" +
                                    if (rec.overtimeMinutes > 0) " • OT +${rec.overtimeMinutes}m" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (rec.gpsVerified) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = palette.present, modifier = Modifier.size(14.dp))
                                }
                                if (rec.faceVerified) {
                                    Icon(Icons.Default.Face, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                }
                                SyncDot(syncStatus = rec.syncStatus)
                            }
                        }
                        StatusBadge(status = rec.status, strings = strings)
                    }
                }
            }
        }
    }

    if (showFaceCapture) {
        FaceCameraDialog(
            title = strings.verifyFaceAndGps,
            subtitle = "Look straight into the camera to verify your registered face",
            onDismiss = {
                showFaceCapture = false
                pendingCheckOutAction = null
            },
            onFaceCaptured = { bmp ->
                val isOut = pendingCheckOutAction ?: false
                showFaceCapture = false
                pendingCheckOutAction = null
                onPerformAttendance(isOut, bmp)
            }
        )
    }

    if (showSelfRegisterCamera) {
        FaceCameraDialog(
            title = strings.registerMyFace,
            subtitle = "Look straight into the camera in good light to register your face",
            onDismiss = { showSelfRegisterCamera = false },
            onFaceCaptured = { bmp ->
                showSelfRegisterCamera = false
                onSelfRegisterFace(bmp)
            }
        )
    }
}

@Composable
private fun StaffMiniMetric(
    label: String,
    value: String,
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
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
private fun MonthlyAttendanceCalendarCard(
    myAttendance: List<AttendanceEntity>,
    strings: AppStrings
) {
    val palette = LocalSkStatusColors.current
    var monthOffset by remember { mutableIntStateOf(0) }
    val cal = remember(monthOffset) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH)
    val monthPrefix = String.format(Locale.US, "%04d-%02d", year, month + 1)
    val monthTitle = remember(monthOffset) {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Align calendar columns to Sun..Sat (Calendar.SUNDAY == 1 -> offset 0)
    val leadingBlanks = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    val todayCal = remember { Calendar.getInstance() }
    val isCurrentMonth = todayCal.get(Calendar.YEAR) == year && todayCal.get(Calendar.MONTH) == month
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    val byDay = remember(myAttendance, monthPrefix) {
        myAttendance.filter { it.date.startsWith(monthPrefix) }
            .associateBy { it.date.takeLast(2).toIntOrNull() ?: 0 }
    }

    SkCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.attendanceCalendar} • $monthTitle",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.IconButton(onClick = { monthOffset-- }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    androidx.compose.material3.IconButton(
                        onClick = { if (monthOffset < 0) monthOffset++ },
                        enabled = monthOffset < 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
            }

            // Weekday Headers
            val weekdays = listOf("S", "M", "T", "W", "T", "F", "S")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                weekdays.forEach { d ->
                    Text(
                        text = d,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            val cells: List<Int?> = List(leadingBlanks) { null } + (1..daysInMonth).toList()
            val rows = cells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (i in 0 until 7) {
                            val day = week.getOrNull(i)
                            if (day == null) {
                                Spacer(modifier = Modifier.weight(1f))
                            } else {
                                val rec = byDay[day]
                                val isTodayCell = isCurrentMonth && day == todayDay
                                val (bg, fg) = when (rec?.status) {
                                    AttendanceStatus.PRESENT -> palette.presentContainer to palette.present
                                    AttendanceStatus.LATE -> palette.lateContainer to palette.late
                                    AttendanceStatus.HALF_DAY -> palette.halfDayContainer to palette.halfDay
                                    AttendanceStatus.ON_LEAVE -> palette.leaveContainer to palette.leave
                                    AttendanceStatus.ABSENT -> palette.absentContainer to palette.absent
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f) to MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(bg)
                                        .then(
                                            if (isTodayCell) {
                                                Modifier.border(
                                                    1.5.dp,
                                                    MaterialTheme.colorScheme.primary,
                                                    MaterialTheme.shapes.small
                                                )
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = fg
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LegendDot("P", palette.present)
                LegendDot("L", palette.late)
                LegendDot("HD", palette.halfDay)
                LegendDot("Lv", palette.leave)
                LegendDot("A", palette.absent)
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StaffLeavesTab(
    strings: AppStrings,
    myLeaves: List<LeaveEntity>,
    onSubmitLeave: (String, String, String, String) -> Unit
) {
    var showRequestDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { showRequestDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("request_leave_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.requestLeave)
            }
        }

        if (myLeaves.isEmpty()) {
            item {
                SkCard {
                    Text(
                        text = strings.noDataYet,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(myLeaves, key = { it.leaveId }) { lv ->
                SkCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${lv.leaveType} (${lv.startDate} → ${lv.endDate})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (lv.reason.isNotBlank()) {
                                Text(text = lv.reason, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        StatusBadge(status = lv.status, strings = strings)
                    }
                }
            }
        }
    }

    if (showRequestDialog) {
        val today = ReportGenerator.todayString()
        var startDate by remember { mutableStateOf(today) }
        var endDate by remember { mutableStateOf(today) }
        var leaveType by remember { mutableStateOf("CASUAL") }
        var reason by remember { mutableStateOf("") }
        var dateError by remember { mutableStateOf("") }

        Dialog(onDismissRequest = { showRequestDialog = false }) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.requestLeave, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASUAL", "SICK", "PAID", "UNPAID").forEach { type ->
                            FilterChip(
                                selected = leaveType == type,
                                onClick = { leaveType = type },
                                label = { Text(type) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it; dateError = "" },
                        label = { Text("Start Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it; dateError = "" },
                        label = { Text("End Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (dateError.isNotBlank()) {
                        Text(
                            text = dateError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showRequestDialog = false }) { Text(strings.cancel) }
                        Button(onClick = {
                            val sClean = startDate.trim()
                            val eClean = endDate.trim()
                            if (!ReportGenerator.isValidIsoDate(sClean) || !ReportGenerator.isValidIsoDate(eClean)) {
                                dateError = "Use valid YYYY-MM-DD dates (e.g., 2026-12-20)."
                                return@Button
                            }
                            if (eClean < sClean) {
                                dateError = "End date must be on or after start date."
                                return@Button
                            }
                            onSubmitLeave(sClean, eClean, leaveType, reason)
                            showRequestDialog = false
                        }) { Text(strings.save) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffProfileTab(
    staff: StaffEntity?,
    settings: AppSettings,
    strings: AppStrings,
    onSelfRegisterFace: (Bitmap) -> Unit,
    onUpdateOwnProfile: (phone: String, aadhaarLast4: String, newPassword: String) -> Unit
) {
    val palette = LocalSkStatusColors.current
    if (staff == null) {
        Text(strings.noDataYet, modifier = Modifier.padding(16.dp))
        return
    }

    var phone by remember(staff.empId, staff.phone) { mutableStateOf(staff.phone) }
    var aadhaarLast4 by remember(staff.empId, staff.aadhaarLast4) { mutableStateOf(staff.aadhaarLast4) }
    var newPassword by remember(staff.empId) { mutableStateOf("") }
    var showNewPassword by remember { mutableStateOf(false) }
    var showRegisterCamera by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SkCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StaffAvatar(
                    name = staff.name,
                    photoPath = staff.facePhotoPath,
                    faceRegistered = staff.faceRegistered,
                    size = 88.dp
                )
                Spacer(Modifier.height(12.dp))
                Text(staff.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${staff.empId} • ${staff.department} (${staff.designation})", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))

                if (!staff.faceRegistered) {
                    Button(
                        onClick = { showRegisterCamera = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_register_face_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.registerMyFace)
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = palette.presentContainer
                    ) {
                        Text(
                            text = "${strings.faceVerified} ✓",
                            color = palette.present,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                ProfileRow(
                    strings.shiftTypeLabel,
                    if (staff.shiftType.equals("NIGHT", true)) strings.nightShift else strings.dayShift
                )
                ProfileRow("Shift", "${staff.shiftStart} – ${staff.shiftEnd}")
                val effectiveDaily = if (staff.dailyWage > 0) staff.dailyWage else staff.monthlySalary / 30.0
                val effectiveOtRate = if (staff.otHourlyRate > 0.0) staff.otHourlyRate else (effectiveDaily / 8.0)
                ProfileRow("Daily Rate", "₹${staff.dailyWage.toInt()}")
                ProfileRow("OT Rate", "₹${effectiveOtRate.toInt()}/hr")
                ProfileRow("Workplace", settings.workplaceName)
            }
        }

        SkCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.completeProfile,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) },
                    label = { Text(strings.phone) },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_profile_phone")
                )
                OutlinedTextField(
                    value = aadhaarLast4,
                    onValueChange = { aadhaarLast4 = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(strings.aadhaarLast4Local) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_profile_aadhaar")
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { if (it.length <= 32) newPassword = it },
                    label = { Text(strings.changePasswordOptional) },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    trailingIcon = {
                        androidx.compose.material3.IconButton(onClick = { showNewPassword = !showNewPassword }) {
                            Icon(
                                imageVector = if (showNewPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_profile_password")
                )
                Button(
                    onClick = {
                        onUpdateOwnProfile(phone, aadhaarLast4, newPassword)
                        newPassword = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("staff_profile_save_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.save)
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = "Privacy Protected: Your registered face photo and Aadhaar last-4 stay strictly local on device. Only authorized attendance timestamps are synced.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(14.dp)
            )
        }
    }

    if (showRegisterCamera) {
        FaceCameraDialog(
            title = strings.registerMyFace,
            subtitle = "Center your face inside the oval to register",
            onDismiss = { showRegisterCamera = false },
            onFaceCaptured = { bmp ->
                showRegisterCamera = false
                onSelfRegisterFace(bmp)
            }
        )
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
