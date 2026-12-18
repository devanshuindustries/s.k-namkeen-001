package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AppSettings
import com.example.data.local.StaffEntity
import com.example.hardware.FaceVerificationHelper
import com.example.i18n.AppStrings
import com.example.ui.components.FaceCameraDialog
import com.example.ui.components.StaffAvatar
import com.example.ui.components.SyncDot
import com.example.ui.theme.LocalSkStatusColors

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.security.SecurityUtils
import com.example.ui.components.SkCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffManagementScreen(
    staffList: List<StaffEntity>,
    settings: AppSettings,
    strings: AppStrings,
    openAddSignal: Int = 0,
    onSaveStaff: (
        empId: String,
        name: String,
        phone: String,
        department: String,
        designation: String,
        dailyWage: Double,
        monthlySalary: Double,
        shiftStart: String,
        shiftEnd: String,
        shiftType: String,
        otHourlyRate: Double,
        aadhaarLast4: String,
        password: String,
        faceBitmap: Bitmap?,
        isEdit: Boolean
    ) -> Unit,
    onRegisterFace: (empId: String, bitmap: Bitmap) -> Unit,
    onToggleActive: (empId: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableIntStateOf(0) } // 0 = All, 1 = Active, 2 = Needs Face
    var editingStaff by remember { mutableStateOf<StaffEntity?>(null) }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var faceCaptureTargetId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openAddSignal) {
        if (openAddSignal > 0) {
            editingStaff = null
            showAddEditDialog = true
        }
    }

    val filtered = remember(staffList, searchQuery, filterMode) {
        staffList.filter { s ->
            val matchesQuery = searchQuery.isBlank() ||
                s.name.contains(searchQuery, ignoreCase = true) ||
                s.empId.contains(searchQuery, ignoreCase = true) ||
                s.department.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (filterMode) {
                1 -> s.isActive
                2 -> s.isActive && !s.faceRegistered
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Button(
                    onClick = {
                        editingStaff = null
                        showAddEditDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("top_add_staff_button")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.addStaff, style = MaterialTheme.typography.titleMedium)
                }
            }
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Search ID, Name, Department...") },
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterMode == 0,
                        onClick = { filterMode = 0 },
                        label = { Text("All (${staffList.size})") }
                    )
                    FilterChip(
                        selected = filterMode == 1,
                        onClick = { filterMode = 1 },
                        label = { Text("Active") }
                    )
                    FilterChip(
                        selected = filterMode == 2,
                        onClick = { filterMode = 2 },
                        label = { Text("No Face") }
                    )
                }
            }

            if (filtered.isEmpty()) {
                item {
                    SkCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.noDataYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    editingStaff = null
                                    showAddEditDialog = true
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.addStaff)
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { it.empId }) { staff ->
                    StaffCard(
                        staff = staff,
                        strings = strings,
                        onEdit = {
                            editingStaff = staff
                            showAddEditDialog = true
                        },
                        onRegisterFace = { faceCaptureTargetId = staff.empId },
                        onToggleActive = { onToggleActive(staff.empId) }
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingStaff = null
                showAddEditDialog = true
            },
            icon = { Icon(Icons.Default.PersonAdd, contentDescription = strings.addStaff) },
            text = { Text(strings.addStaff) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_staff_fab")
        )
    }

    if (showAddEditDialog) {
        val suggestedNextId = remember(staffList) {
            val existingIds = staffList.map { it.empId.uppercase() }.toSet()
            var num = 101 + staffList.size
            while ("SK$num" in existingIds) num++
            "SK$num"
        }
        AddEditStaffDialog(
            initial = editingStaff,
            suggestedNewId = suggestedNextId,
            defaultShiftStart = settings.shiftStartTime,
            defaultShiftEnd = settings.shiftEndTime,
            strings = strings,
            onDismiss = { showAddEditDialog = false },
            onSave = { id, name, phone, dept, desig, wage, monthly, start, end, sType, otRate, aadhaar, password, bmp ->
                onSaveStaff(
                    id, name, phone, dept, desig, wage, monthly, start, end, sType, otRate, aadhaar, password, bmp,
                    editingStaff != null
                )
                showAddEditDialog = false
            }
        )
    }

    faceCaptureTargetId?.let { targetId ->
        FaceCameraDialog(
            title = strings.registerFace,
            subtitle = "Capture clear front-facing photo for $targetId",
            onDismiss = { faceCaptureTargetId = null },
            onFaceCaptured = { bmp ->
                onRegisterFace(targetId, bmp)
                faceCaptureTargetId = null
            }
        )
    }
}

@Composable
private fun StaffCard(
    staff: StaffEntity,
    strings: AppStrings,
    onEdit: () -> Unit,
    onRegisterFace: () -> Unit,
    onToggleActive: () -> Unit
) {
    val palette = LocalSkStatusColors.current
    SkCard(
        containerColor = if (staff.isActive) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StaffAvatar(
                    name = staff.name,
                    photoPath = staff.facePhotoPath,
                    faceRegistered = staff.faceRegistered,
                    size = 50.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = staff.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!staff.isActive) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = palette.absentContainer
                            ) {
                                Text(
                                    text = "Inactive",
                                    color = palette.absent,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${staff.empId} • ${staff.department} (${staff.designation})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val effOtRate = if (staff.otHourlyRate > 0.0) staff.otHourlyRate else (staff.dailyWage / 8.0)
                    val shiftBadge = if (staff.shiftType.equals("NIGHT", ignoreCase = true)) "Night" else "Day"
                    Text(
                        text = "₹${staff.dailyWage.toInt()}/d • $shiftBadge (${staff.shiftStart}-${staff.shiftEnd}) • OT ₹${effOtRate.toInt()}/h",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                SyncDot(syncStatus = staff.syncStatus)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRegisterFace,
                    modifier = Modifier.testTag("register_face_${staff.empId}")
                ) {
                    Icon(Icons.Default.Face, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (staff.faceRegistered) "Update Face" else strings.registerFace)
                }

                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = strings.editStaff)
                    }
                    IconButton(onClick = onToggleActive) {
                        Icon(
                            imageVector = if (staff.isActive) Icons.Default.Archive else Icons.Default.Restore,
                            contentDescription = if (staff.isActive) strings.archiveStaff else strings.restoreStaff,
                            tint = if (staff.isActive) palette.absent else palette.present
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddEditStaffDialog(
    initial: StaffEntity?,
    suggestedNewId: String,
    defaultShiftStart: String,
    defaultShiftEnd: String,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onSave: (
        empId: String,
        name: String,
        phone: String,
        department: String,
        designation: String,
        dailyWage: Double,
        monthlySalary: Double,
        shiftStart: String,
        shiftEnd: String,
        shiftType: String,
        otHourlyRate: Double,
        aadhaarLast4: String,
        password: String,
        faceBitmap: Bitmap?
    ) -> Unit
) {
    val context = LocalContext.current
    var empId by remember { mutableStateOf(initial?.empId ?: suggestedNewId) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var department by remember { mutableStateOf(initial?.department ?: "Production") }
    var designation by remember { mutableStateOf(initial?.designation ?: "Operator") }
    var dailyWage by remember { mutableStateOf((initial?.dailyWage ?: 500.0).toInt().toString()) }
    var monthlySalary by remember { mutableStateOf((initial?.monthlySalary ?: 15000.0).toInt().toString()) }
    var shiftType by remember { mutableStateOf(initial?.shiftType ?: "DAY") }
    var shiftStart by remember { mutableStateOf(initial?.shiftStart ?: defaultShiftStart) }
    var shiftEnd by remember { mutableStateOf(initial?.shiftEnd ?: defaultShiftEnd) }
    var otHourlyRate by remember {
        mutableStateOf(
            if (initial != null && initial.otHourlyRate > 0.0) initial.otHourlyRate.toInt().toString() else ""
        )
    }
    var aadhaarLast4 by remember { mutableStateOf(initial?.aadhaarLast4 ?: "") }
    var staffPassword by remember { mutableStateOf("") }
    var showStaffPassword by remember { mutableStateOf(true) }
    var validationError by remember { mutableStateOf("") }
    var capturedFaceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showCamera by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            val bmp = FaceVerificationHelper.decodeBitmapFromUri(context, it)
            if (bmp != null) capturedFaceBitmap = bmp
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (initial == null) strings.addStaff else strings.editStaff,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = empId,
                    onValueChange = { if (initial == null) empId = it.uppercase() },
                    enabled = initial == null,
                    label = { Text(strings.employeeId) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_staff_id")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = ""
                    },
                    label = { Text(strings.employeeName) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_staff_name")
                )
                val needsPassword = initial == null || initial.passwordHash.isBlank()
                OutlinedTextField(
                    value = staffPassword,
                    onValueChange = {
                        if (it.length <= 32) {
                            staffPassword = it
                            validationError = ""
                        }
                    },
                    label = {
                        Text(if (needsPassword) strings.staffPassword else strings.staffPasswordEditHint)
                    },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showStaffPassword = !showStaffPassword }) {
                            Icon(
                                imageVector = if (showStaffPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle staff password visibility"
                            )
                        }
                    },
                    visualTransformation = if (showStaffPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_staff_password")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) },
                    label = { Text(strings.phone) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Production", "Packaging", "Dispatch", "Sales", "Office").forEach { deptOption ->
                        FilterChip(
                            selected = department == deptOption,
                            onClick = { department = deptOption },
                            label = { Text(deptOption) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text(strings.department) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = designation,
                        onValueChange = { designation = it },
                        label = { Text(strings.designation) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dailyWage,
                        onValueChange = {
                            val clean = it.filter { c -> c.isDigit() }
                            dailyWage = clean
                            clean.toIntOrNull()?.let { d -> monthlySalary = (d * 30).toString() }
                        },
                        label = { Text(strings.dailyWage) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = monthlySalary,
                        onValueChange = {
                            val clean = it.filter { c -> c.isDigit() }
                            monthlySalary = clean
                            clean.toIntOrNull()?.let { m -> dailyWage = (m / 30).toString() }
                        },
                        label = { Text(strings.monthlySalary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = strings.shiftTypeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = shiftType == "DAY",
                        onClick = {
                            shiftType = "DAY"
                            shiftStart = defaultShiftStart
                            shiftEnd = defaultShiftEnd
                        },
                        label = { Text(strings.dayShift) },
                        modifier = Modifier.testTag("dialog_day_shift_chip")
                    )
                    FilterChip(
                        selected = shiftType == "NIGHT",
                        onClick = {
                            shiftType = "NIGHT"
                            shiftStart = "21:00"
                            shiftEnd = "06:00"
                        },
                        label = { Text(strings.nightShift) },
                        modifier = Modifier.testTag("dialog_night_shift_chip")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shiftStart,
                        onValueChange = { shiftStart = it },
                        label = { Text(strings.shiftStart) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = shiftEnd,
                        onValueChange = { shiftEnd = it },
                        label = { Text(strings.shiftEnd) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = otHourlyRate,
                    onValueChange = { otHourlyRate = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text(strings.otRateLabel) },
                    placeholder = { Text("Auto (Daily ÷ 8)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_ot_rate")
                )
                OutlinedTextField(
                    value = aadhaarLast4,
                    onValueChange = { aadhaarLast4 = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(strings.aadhaarLast4Local) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = when {
                                capturedFaceBitmap != null -> "New face photo ready to register"
                                initial?.faceRegistered == true -> "Face already registered on device"
                                else -> "Register face photo (kept private on device)"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showCamera = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Camera")
                            }
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Photo")
                            }
                        }
                    }
                }

                if (validationError.isNotBlank()) {
                    Text(
                        text = validationError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.cancel)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val needsPwd = initial == null || initial.passwordHash.isBlank()
                            if (empId.isBlank() || name.isBlank()) {
                                validationError = "Employee ID and Name are required"
                                return@Button
                            }
                            if ((needsPwd || staffPassword.isNotBlank()) && !SecurityUtils.isValidPassword(staffPassword)) {
                                validationError = strings.staffPasswordMinLength
                                return@Button
                            }
                            onSave(
                                empId,
                                name,
                                phone,
                                department,
                                designation,
                                dailyWage.toDoubleOrNull() ?: 500.0,
                                monthlySalary.toDoubleOrNull() ?: 15000.0,
                                shiftStart,
                                shiftEnd,
                                shiftType,
                                otHourlyRate.toDoubleOrNull() ?: 0.0,
                                aadhaarLast4,
                                staffPassword,
                                capturedFaceBitmap
                            )
                        },
                        modifier = Modifier.testTag("save_staff_button")
                    ) {
                        Text(strings.save)
                    }
                }
            }
        }
    }

    if (showCamera) {
        FaceCameraDialog(
            title = strings.registerFace,
            subtitle = "Center staff member's face inside the oval",
            onDismiss = { showCamera = false },
            onFaceCaptured = { bmp ->
                capturedFaceBitmap = bmp
                showCamera = false
            }
        )
    }
}
