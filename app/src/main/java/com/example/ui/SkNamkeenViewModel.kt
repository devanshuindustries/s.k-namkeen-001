package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.AttendanceEntity
import com.example.data.local.AttendanceStatus
import com.example.data.local.AuditLogEntity
import com.example.data.local.LeaveEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.StaffEntity
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.SyncOutcome
import com.example.hardware.FaceVerificationHelper
import com.example.hardware.GpsReading
import com.example.hardware.LocationHelper
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.i18n.stringsFor
import com.example.reports.ReportGenerator
import com.example.reports.SalaryRow
import com.example.reports.ShiftCalculator
import com.example.security.SecurityUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

data class DashboardStats(
    val totalActiveStaff: Int = 0,
    val presentToday: Int = 0,
    val absentToday: Int = 0,
    val lateToday: Int = 0,
    val onLeaveToday: Int = 0,
    val pendingSyncCount: Int = 0,
    val monthlyPresent: Int = 0,
    val monthlyLate: Int = 0,
    val monthlyHalfDay: Int = 0,
    val monthlyLeaves: Int = 0
)

data class CheckActionFeedback(
    val inProgress: Boolean = false,
    val message: String = "",
    val isError: Boolean = false
)

class SkNamkeenViewModel(
    appContext: Context,
    private val firestoreRepo: FirestoreRepository,
    val currentUserId: String,
    val userEmail: String = "",
    val userDisplayName: String = ""
) : ViewModel() {

    private val appContext = appContext.applicationContext
    private val db = AppDatabase.getInstance(this.appContext)
    private val prefs = PreferencesManager(this.appContext)
    private val repository = AttendanceRepository(db, prefs)
    private val firestoreJobs = mutableListOf<Job>()

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val allStaff: StateFlow<List<StaffEntity>> = repository.allStaffFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeStaff: StateFlow<List<StaffEntity>> = repository.activeStaffFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAttendance: StateFlow<List<AttendanceEntity>> = repository.allAttendanceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLeaves: StateFlow<List<LeaveEntity>> = repository.allLeavesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentAuditLogs: StateFlow<List<AuditLogEntity>> = repository.recentAuditFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val dashboardStats: StateFlow<DashboardStats> = combine(
        activeStaff,
        allAttendance,
        pendingSyncCount
    ) { staff, attendance, pending ->
        val today = ReportGenerator.todayString()
        val month = ReportGenerator.currentMonthPrefix()
        val activeIds = staff.map { it.empId }.toSet()
        val todayRecords = attendance.filter { it.date == today && it.empId in activeIds }
        val present = todayRecords.count {
            it.status == AttendanceStatus.PRESENT || it.status == AttendanceStatus.HALF_DAY
        }
        val late = todayRecords.count { it.status == AttendanceStatus.LATE || it.isLate }
        val onLeave = todayRecords.count { it.status == AttendanceStatus.ON_LEAVE }
        val recordedEmpIds = todayRecords.map { it.empId }.toSet()
        val absent = staff.count { it.empId !in recordedEmpIds } +
            todayRecords.count { it.status == AttendanceStatus.ABSENT }

        val monthRecords = attendance.filter { it.date.startsWith(month) }
        DashboardStats(
            totalActiveStaff = staff.size,
            presentToday = present + todayRecords.count { it.status == AttendanceStatus.LATE },
            absentToday = absent.coerceAtLeast(0),
            lateToday = late,
            onLeaveToday = onLeave,
            pendingSyncCount = pending,
            monthlyPresent = monthRecords.count { it.status == AttendanceStatus.PRESENT },
            monthlyLate = monthRecords.count { it.status == AttendanceStatus.LATE },
            monthlyHalfDay = monthRecords.count { it.status == AttendanceStatus.HALF_DAY },
            monthlyLeaves = monthRecords.count { it.status == AttendanceStatus.ON_LEAVE }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardStats())

    private val _syncInProgress = MutableStateFlow(false)
    val syncInProgress: StateFlow<Boolean> = _syncInProgress.asStateFlow()

    private val _bannerMessage = MutableStateFlow<Pair<String, Boolean>?>(null)
    val bannerMessage: StateFlow<Pair<String, Boolean>?> = _bannerMessage.asStateFlow()

    private val _loginError = MutableStateFlow("")
    val loginError: StateFlow<String> = _loginError.asStateFlow()

    private val _lockRemainingSeconds = MutableStateFlow(0L)
    val lockRemainingSeconds: StateFlow<Long> = _lockRemainingSeconds.asStateFlow()

    private val _checkFeedback = MutableStateFlow(CheckActionFeedback())
    val checkFeedback: StateFlow<CheckActionFeedback> = _checkFeedback.asStateFlow()

    init {
        startAutoSyncLoop()
        startLockCountdownLoop()
        startFirestoreSync()
        viewModelScope.launch {
            val snap = prefs.getSnapshot()
            if (SecurityUtils.isValidUrl(snap.sheetsWebAppUrl) && snap.sheetsApiToken.isNotBlank()) {
                repository.pullFromSheets()
            }
        }
    }

    private fun startFirestoreSync() {
        viewModelScope.launch {
            firestoreRepo.upsertUserProfile(
                userId = currentUserId,
                email = userEmail,
                displayName = userDisplayName.ifBlank { "SK Namkeen Owner" }
            )
            repository.syncPendingToFirestore(firestoreRepo, currentUserId, includeSettings = true)
        }

        observeStream(
            flow = firestoreRepo.observeStaff(currentUserId),
            path = "users/$currentUserId/staff"
        ) { remoteStaff ->
            repository.mergeStaffFromFirestore(remoteStaff)
        }

        observeStream(
            flow = firestoreRepo.observeAttendance(currentUserId),
            path = "users/$currentUserId/attendance"
        ) { remoteAttendance ->
            repository.mergeAttendanceFromFirestore(remoteAttendance)
        }

        observeStream(
            flow = firestoreRepo.observeLeaves(currentUserId),
            path = "users/$currentUserId/leaves"
        ) { remoteLeaves ->
            repository.mergeLeavesFromFirestore(remoteLeaves)
        }

        observeStream(
            flow = firestoreRepo.observeAuditLogs(currentUserId),
            path = "users/$currentUserId/auditLogs"
        ) { remoteAudit ->
            repository.mergeAuditFromFirestore(remoteAudit)
        }

        observeStream(
            flow = firestoreRepo.observeWorkplaceSettings(currentUserId),
            path = "users/$currentUserId/settings/workplace"
        ) { remoteSettings ->
            if (remoteSettings != null) {
                repository.mergeWorkplaceSettingsFromFirestore(remoteSettings)
            }
        }
    }

    private fun <T> observeStream(
        flow: Flow<T>,
        path: String,
        onData: suspend (T) -> Unit
    ) {
        val job = viewModelScope.launch {
            flow
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    handleFirestoreError(rootError, OperationType.LIST, path)
                    Log.w("SkNamkeenVM", "Firestore stream error at $path", rootError)
                }
                .collectLatest { value ->
                    onData(value)
                }
        }
        firestoreJobs.add(job)
    }

    fun detachFirestoreListeners() {
        firestoreJobs.forEach { it.cancel() }
        firestoreJobs.clear()
    }

    override fun onCleared() {
        super.onCleared()
        detachFirestoreListeners()
    }

    fun strings(): AppStrings = stringsFor(settings.value.language)

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (settings.value.language == AppLanguage.ENGLISH) {
                AppLanguage.HINDI
            } else {
                AppLanguage.ENGLISH
            }
            prefs.setLanguage(next)
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun clearLoginError() {
        _loginError.value = ""
    }

    fun clearCheckFeedback() {
        _checkFeedback.value = CheckActionFeedback()
    }

    private fun startLockCountdownLoop() {
        viewModelScope.launch {
            while (isActive) {
                val s = settings.value
                val lockUntil = maxOf(s.pinLockUntilEpoch, s.staffLockUntilEpoch)
                val now = System.currentTimeMillis()
                _lockRemainingSeconds.value = if (lockUntil > now) {
                    ((lockUntil - now) / 1000L) + 1L
                } else {
                    0L
                }
                delay(1000L)
            }
        }
    }

    /**
     * Mandatory 30-second automatic Cloud (Firebase + optional Google Sheets) sync loop.
     */
    private fun startAutoSyncLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                val s = settings.value
                if (s.autoSyncEnabled && s.sessionRole != "NONE") {
                    performSync(pushSettings = false, silent = true)
                    if (SecurityUtils.isValidUrl(s.sheetsWebAppUrl) && s.sheetsApiToken.isNotBlank()) {
                        repository.pullFromSheets()
                    }
                }
            }
        }
    }

    fun setupOwnerPin(pin: String, confirmPin: String) {
        val st = strings()
        if (!SecurityUtils.isValidPinFormat(pin)) {
            _loginError.value = st.pinMinLength
            return
        }
        if (pin != confirmPin) {
            _loginError.value = st.pinMismatch
            return
        }
        viewModelScope.launch {
            val salt = SecurityUtils.generateSalt()
            val hash = SecurityUtils.hashPin(pin, salt)
            prefs.saveOwnerPin(hash, salt)
            prefs.setSession("OWNER", "OWNER", "Owner")
            repository.logAudit("OWNER", "OWNER", "Owner", "OWNER_PIN_CREATED", "OWNER", "Initial security PIN set")
            _loginError.value = ""
        }
    }

    fun loginOwner(pin: String) {
        val st = strings()
        val s = settings.value
        val now = System.currentTimeMillis()
        if (s.pinLockUntilEpoch > now) {
            val secs = ((s.pinLockUntilEpoch - now) / 1000L) + 1L
            _loginError.value = "${st.lockedMessagePrefix} ${secs}s"
            return
        }
        if (!SecurityUtils.isValidPinFormat(pin)) {
            _loginError.value = st.pinMinLength
            return
        }
        viewModelScope.launch {
            if (SecurityUtils.verifyPin(pin, s.ownerPinSalt, s.ownerPinHash)) {
                prefs.clearPinFailures()
                prefs.setSession("OWNER", "OWNER", "Owner")
                repository.logAudit("OWNER", "OWNER", "Owner", "OWNER_LOGIN", "OWNER", "Signed in to Admin Panel")
                _loginError.value = ""
            } else {
                val nextAttempts = s.failedPinAttempts + 1
                val lockUntil = when {
                    nextAttempts >= 5 -> now + 300_000L // 5 min lock
                    nextAttempts >= 3 -> now + 60_000L  // 60 sec lock
                    else -> 0L
                }
                prefs.recordPinFailure(nextAttempts, lockUntil)
                repository.logAudit(
                    "OWNER",
                    "OWNER",
                    "Owner",
                    if (lockUntil > now) "OWNER_PIN_LOCKED" else "OWNER_PIN_FAILED",
                    "OWNER",
                    "Failed PIN attempt ($nextAttempts)"
                )
                _loginError.value = if (lockUntil > now) {
                    "${st.lockedMessagePrefix} ${(lockUntil - now) / 1000L}s"
                } else {
                    "${st.wrongPinError} ($nextAttempts/3)"
                }
            }
        }
    }

    fun changeOwnerPin(currentPin: String, newPin: String, confirmPin: String) {
        if (settings.value.sessionRole != "OWNER") return
        val st = strings()
        val s = settings.value
        if (!SecurityUtils.verifyPin(currentPin, s.ownerPinSalt, s.ownerPinHash)) {
            _bannerMessage.value = st.wrongPinError to true
            return
        }
        if (!SecurityUtils.isValidPinFormat(newPin)) {
            _bannerMessage.value = st.pinMinLength to true
            return
        }
        if (newPin != confirmPin) {
            _bannerMessage.value = st.pinMismatch to true
            return
        }
        viewModelScope.launch {
            val salt = SecurityUtils.generateSalt()
            val hash = SecurityUtils.hashPin(newPin, salt)
            prefs.saveOwnerPin(hash, salt)
            repository.logAudit("OWNER", "OWNER", "Owner", "OWNER_PIN_CHANGED", "OWNER", "Admin PIN updated")
            _bannerMessage.value = "Owner PIN updated successfully" to false
        }
    }

    private fun normalizeStaffKey(raw: String): String =
        raw.trim().uppercase().replace("-", "").replace(" ", "")

    fun loginStaff(empIdOrPhoneInput: String, passwordInput: String) {
        val st = strings()
        val s = settings.value
        val now = System.currentTimeMillis()
        if (s.staffLockUntilEpoch > now) {
            val secs = ((s.staffLockUntilEpoch - now) / 1000L) + 1L
            _loginError.value = "${st.lockedMessagePrefix} ${secs}s"
            return
        }
        val cleanInput = SecurityUtils.sanitizeInput(empIdOrPhoneInput, 32).trim()
        val cleanPassword = passwordInput.trim()
        if (cleanInput.isBlank() || cleanPassword.isBlank()) {
            _loginError.value = st.invalidStaffCredentials
            return
        }
        viewModelScope.launch {
            val allStaffList = repository.getAllStaffOnce()
            val normalizedInput = normalizeStaffKey(cleanInput)
            val inputDigits = cleanInput.filter { it.isDigit() }

            val matchingList = allStaffList.filter { stf ->
                stf.empId.equals(cleanInput, ignoreCase = true) ||
                    normalizeStaffKey(stf.empId) == normalizedInput ||
                    (inputDigits.length >= 10 && stf.phone.filter { it.isDigit() }.takeLast(10) == inputDigits.takeLast(10))
            }

            val staff = matchingList.firstOrNull { it.isActive }
                ?: if (matchingList.isEmpty() && inputDigits.length in 3..5) {
                    val suffixMatches = allStaffList.filter {
                        it.isActive && normalizeStaffKey(it.empId).endsWith(inputDigits)
                    }
                    if (suffixMatches.size == 1) suffixMatches.first() else null
                } else {
                    null
                }

            if (staff == null) {
                val inactiveMatch = matchingList.firstOrNull { !it.isActive }
                val nextAttempts = s.staffFailedAttempts + 1
                val lockUntil = when {
                    nextAttempts >= 5 -> now + 300_000L
                    nextAttempts >= 3 -> now + 60_000L
                    else -> 0L
                }
                prefs.recordStaffLoginFailure(nextAttempts, lockUntil)
                _loginError.value = when {
                    lockUntil > now -> "${st.lockedMessagePrefix} ${(lockUntil - now) / 1000L}s"
                    inactiveMatch != null -> "Account is deactivated. Contact Owner."
                    else -> st.invalidStaffCredentials
                }
                return@launch
            }

            // If staff was added before passwords or pulled from Google Sheets without a local hash,
            // allow first-time password activation on this device when valid password is entered.
            if (staff.passwordHash.isBlank()) {
                if (!SecurityUtils.isValidPassword(cleanPassword)) {
                    _loginError.value = st.staffPasswordMinLength
                    return@launch
                }
                val newSalt = SecurityUtils.generateSalt()
                val newHash = SecurityUtils.hashPassword(cleanPassword, newSalt)
                repository.saveStaff(
                    staff = staff.copy(passwordSalt = newSalt, passwordHash = newHash),
                    actorRole = "STAFF",
                    actorId = staff.empId,
                    actorName = staff.name,
                    actionLabel = "STAFF_PASSWORD_ACTIVATED"
                )
                prefs.clearStaffLoginFailures()
                prefs.setSession("STAFF", staff.empId, staff.name)
                repository.logAudit("STAFF", staff.empId, staff.name, "STAFF_LOGIN", staff.empId, "Activated password & signed in")
                _loginError.value = ""
                return@launch
            }

            if (SecurityUtils.verifyPassword(cleanPassword, staff.passwordSalt, staff.passwordHash)) {
                prefs.clearStaffLoginFailures()
                prefs.setSession("STAFF", staff.empId, staff.name)
                repository.logAudit("STAFF", staff.empId, staff.name, "STAFF_LOGIN", staff.empId, "Signed in with ID & Password")
                _loginError.value = ""
            } else {
                val nextAttempts = s.staffFailedAttempts + 1
                val lockUntil = when {
                    nextAttempts >= 5 -> now + 300_000L
                    nextAttempts >= 3 -> now + 60_000L
                    else -> 0L
                }
                prefs.recordStaffLoginFailure(nextAttempts, lockUntil)
                repository.logAudit(
                    "STAFF",
                    staff.empId,
                    staff.name,
                    if (lockUntil > now) "STAFF_LOGIN_LOCKED" else "STAFF_LOGIN_FAILED",
                    staff.empId,
                    "Invalid password attempt ($nextAttempts)"
                )
                _loginError.value = if (lockUntil > now) {
                    "${st.lockedMessagePrefix} ${(lockUntil - now) / 1000L}s"
                } else {
                    st.invalidStaffCredentials
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            val s = settings.value
            if (s.sessionRole != "NONE") {
                repository.logAudit(s.sessionRole, s.sessionEmpId.ifBlank { "OWNER" }, s.sessionEmpName.ifBlank { "Owner" }, "LOGOUT", "", "Signed out")
            }
            prefs.setSession("NONE", "", "")
            _loginError.value = ""
        }
    }

    fun addOrUpdateStaff(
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
    ) {
        if (settings.value.sessionRole != "OWNER") return
        viewModelScope.launch {
            val st = strings()
            val cleanId = SecurityUtils.sanitizeInput(empId, 32).uppercase()
            val cleanName = SecurityUtils.sanitizeInput(name, 80)
            if (cleanId.isBlank() || cleanName.isBlank()) {
                _bannerMessage.value = "Employee ID and Name are required" to true
                return@launch
            }
            val existing = repository.getStaffById(cleanId)
            val cleanPassword = password.trim()
            val needsNewPassword = !isEdit || existing == null || existing.passwordHash.isBlank() || cleanPassword.isNotBlank()
            if (needsNewPassword && !SecurityUtils.isValidPassword(cleanPassword)) {
                _bannerMessage.value = st.staffPasswordMinLength to true
                return@launch
            }

            val passwordSalt: String
            val passwordHash: String
            if (cleanPassword.isNotBlank()) {
                passwordSalt = SecurityUtils.generateSalt()
                passwordHash = SecurityUtils.hashPassword(cleanPassword, passwordSalt)
            } else {
                passwordSalt = existing?.passwordSalt ?: ""
                passwordHash = existing?.passwordHash ?: ""
            }

            var faceRegistered = existing?.faceRegistered ?: false
            var facePhotoPath = existing?.facePhotoPath ?: ""
            var faceSignature = existing?.faceSignature ?: ""

            if (faceBitmap != null) {
                val res = withContext(Dispatchers.Default) {
                    FaceVerificationHelper.extractFaceAndSaveProfile(appContext, cleanId, faceBitmap)
                }
                if (!res.success) {
                    _bannerMessage.value = res.errorMessage to true
                    return@launch
                }
                faceRegistered = true
                facePhotoPath = res.photoPath
                faceSignature = res.signature
            }

            val normalizedShiftType = if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY"
            val defaultStart = if (normalizedShiftType == "NIGHT") "21:00" else settings.value.shiftStartTime
            val defaultEnd = if (normalizedShiftType == "NIGHT") "06:00" else settings.value.shiftEndTime
            val cleanShiftStart = normalizeShiftTime(shiftStart, defaultStart)
            val cleanShiftEnd = normalizeShiftTime(shiftEnd, defaultEnd)

            val entity = StaffEntity(
                empId = cleanId,
                name = cleanName,
                phone = phone,
                department = department.ifBlank { "Production" },
                designation = designation.ifBlank { "Staff" },
                dailyWage = dailyWage,
                monthlySalary = monthlySalary,
                shiftStart = cleanShiftStart,
                shiftEnd = cleanShiftEnd,
                shiftType = normalizedShiftType,
                otHourlyRate = otHourlyRate.coerceAtLeast(0.0),
                faceRegistered = faceRegistered,
                facePhotoPath = facePhotoPath,
                faceSignature = faceSignature,
                aadhaarLast4 = aadhaarLast4.filter { it.isDigit() }.take(4),
                passwordHash = passwordHash,
                passwordSalt = passwordSalt,
                isActive = existing?.isActive ?: true,
                createdAt = existing?.createdAt ?: System.currentTimeMillis()
            )
            repository.saveStaff(
                staff = entity,
                actorRole = "OWNER",
                actorId = "OWNER",
                actorName = "Owner",
                actionLabel = if (isEdit) "STAFF_UPDATED" else "STAFF_ADDED"
            )
            _bannerMessage.value = "${entity.name} saved (${entity.empId})" to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun registerStaffFace(empId: String, faceBitmap: Bitmap) {
        if (settings.value.sessionRole != "OWNER") return
        viewModelScope.launch {
            val staff = repository.getStaffById(empId) ?: return@launch
            val res = withContext(Dispatchers.Default) {
                FaceVerificationHelper.extractFaceAndSaveProfile(appContext, empId, faceBitmap)
            }
            if (!res.success) {
                _bannerMessage.value = res.errorMessage to true
                return@launch
            }
            repository.saveStaff(
                staff = staff.copy(
                    faceRegistered = true,
                    facePhotoPath = res.photoPath,
                    faceSignature = res.signature
                ),
                actorRole = "OWNER",
                actorId = "OWNER",
                actorName = "Owner",
                actionLabel = "FACE_REGISTERED"
            )
            _bannerMessage.value = "Face registered for ${staff.name}" to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun selfRegisterStaffFace(faceBitmap: Bitmap) {
        val empId = settings.value.sessionEmpId
        if (empId.isBlank() || settings.value.sessionRole != "STAFF") return
        viewModelScope.launch {
            val staff = repository.getStaffById(empId) ?: return@launch
            if (!staff.isActive) return@launch
            if (staff.faceRegistered) {
                _bannerMessage.value = "Face already registered. Contact Owner to reset." to true
                return@launch
            }
            val res = withContext(Dispatchers.Default) {
                FaceVerificationHelper.extractFaceAndSaveProfile(appContext, empId, faceBitmap)
            }
            if (!res.success) {
                _bannerMessage.value = res.errorMessage to true
                return@launch
            }
            repository.saveStaff(
                staff = staff.copy(
                    faceRegistered = true,
                    facePhotoPath = res.photoPath,
                    faceSignature = res.signature
                ),
                actorRole = "STAFF",
                actorId = staff.empId,
                actorName = staff.name,
                actionLabel = "STAFF_SELF_FACE_REGISTERED"
            )
            _bannerMessage.value = "Face registered! You can now mark attendance." to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun updateOwnStaffProfile(phone: String, aadhaarLast4: String, newPassword: String = "") {
        val empId = settings.value.sessionEmpId
        if (empId.isBlank() || settings.value.sessionRole != "STAFF") return
        val cleanPwd = newPassword.trim()
        if (cleanPwd.isNotBlank() && !SecurityUtils.isValidPassword(cleanPwd)) {
            _bannerMessage.value = strings().staffPasswordMinLength to true
            return
        }
        viewModelScope.launch {
            val staff = repository.getStaffById(empId) ?: return@launch
            if (!staff.isActive) return@launch
            val nextSalt = if (cleanPwd.isNotBlank()) SecurityUtils.generateSalt() else staff.passwordSalt
            val nextHash = if (cleanPwd.isNotBlank()) SecurityUtils.hashPassword(cleanPwd, nextSalt) else staff.passwordHash
            repository.saveStaff(
                staff = staff.copy(
                    phone = phone.filter { it.isDigit() || it == '+' }.take(13),
                    aadhaarLast4 = aadhaarLast4.filter { it.isDigit() }.take(4),
                    passwordSalt = nextSalt,
                    passwordHash = nextHash
                ),
                actorRole = "STAFF",
                actorId = staff.empId,
                actorName = staff.name,
                actionLabel = if (cleanPwd.isNotBlank()) "STAFF_PROFILE_AND_PASSWORD_UPDATED" else "STAFF_PROFILE_UPDATED"
            )
            _bannerMessage.value = strings().profileSaved to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun toggleStaffActive(empId: String) {
        if (settings.value.sessionRole != "OWNER") return
        viewModelScope.launch {
            val staff = repository.getStaffById(empId) ?: return@launch
            val nextActive = !staff.isActive
            repository.saveStaff(
                staff = staff.copy(isActive = nextActive),
                actorRole = "OWNER",
                actorId = "OWNER",
                actorName = "Owner",
                actionLabel = if (nextActive) "STAFF_RESTORED" else "STAFF_ARCHIVED"
            )
            _bannerMessage.value = "${staff.name} ${if (nextActive) "restored" else "deactivated"}" to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun markOwnerAttendanceOverride(
        empId: String,
        status: String,
        date: String = ReportGenerator.todayString()
    ) {
        if (settings.value.sessionRole != "OWNER") return
        viewModelScope.launch {
            val staff = repository.getStaffById(empId) ?: return@launch
            val targetDate = date.ifBlank { ReportGenerator.todayString() }
            val attendanceId = "${empId}_${targetDate}"
            val existing = repository.getAttendanceById(attendanceId)
            val nowTime = ReportGenerator.currentTimeString()
            val nowEpoch = System.currentTimeMillis()

            val record = if (existing != null) {
                existing.copy(
                    status = status,
                    isLate = status == AttendanceStatus.LATE,
                    shiftType = staff.shiftType,
                    notes = "Marked by Owner"
                )
            } else {
                AttendanceEntity(
                    attendanceId = attendanceId,
                    empId = staff.empId,
                    staffName = staff.name,
                    date = targetDate,
                    checkInTime = if (status == AttendanceStatus.ABSENT || status == AttendanceStatus.ON_LEAVE) "" else nowTime,
                    checkInEpoch = if (status == AttendanceStatus.ABSENT || status == AttendanceStatus.ON_LEAVE) 0L else nowEpoch,
                    status = status,
                    isLate = status == AttendanceStatus.LATE,
                    shiftType = staff.shiftType,
                    notes = "Marked by Owner"
                )
            }

            repository.saveAttendance(
                record = record,
                actorRole = "OWNER",
                actorId = "OWNER",
                actorName = "Owner",
                actionLabel = "OWNER_MARKED_$status"
            )
            _bannerMessage.value = "${staff.name}: $status" to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun setOwnerOvertimeMinutes(
        empId: String,
        overtimeMinutes: Int,
        date: String = ReportGenerator.todayString()
    ) {
        if (settings.value.sessionRole != "OWNER") return
        viewModelScope.launch {
            val staff = repository.getStaffById(empId) ?: return@launch
            val targetDate = date.ifBlank { ReportGenerator.todayString() }
            val attendanceId = "${empId}_${targetDate}"
            val existing = repository.getAttendanceById(attendanceId)
            val cleanOt = overtimeMinutes.coerceIn(0, 720)
            val nowTime = ReportGenerator.currentTimeString()
            val nowEpoch = System.currentTimeMillis()

            val record = existing?.copy(
                overtimeMinutes = cleanOt,
                shiftType = staff.shiftType,
                notes = if (cleanOt > 0) "OT ${cleanOt}m added by Owner" else existing.notes
            ) ?: AttendanceEntity(
                attendanceId = attendanceId,
                empId = staff.empId,
                staffName = staff.name,
                date = targetDate,
                checkInTime = nowTime,
                checkInEpoch = nowEpoch,
                status = AttendanceStatus.PRESENT,
                overtimeMinutes = cleanOt,
                shiftType = staff.shiftType,
                notes = "OT ${cleanOt}m added by Owner"
            )

            repository.saveAttendance(
                record = record,
                actorRole = "OWNER",
                actorId = "OWNER",
                actorName = "Owner",
                actionLabel = "OWNER_SET_OT_${cleanOt}M"
            )
            val hrsText = String.format(Locale.US, "%.1f", cleanOt / 60.0)
            _bannerMessage.value = "${staff.name}: OT ${hrsText}h saved" to false
            performSync(pushSettings = false, silent = true)
        }
    }

    /**
     * Marks Check-In or Check-Out for the logged-in staff member with:
     * 1) Duplicate prevention & overnight Night Shift open-record lookup
     * 2) Registered Face verification
     * 3) Live GPS geofence verification
     * 4) Automatic Late / Early Exit / Half-Day / Overtime (OT) calculation
     */
    fun performStaffAttendanceAction(
        isCheckOut: Boolean,
        capturedFaceBitmap: Bitmap?
    ) {
        val st = strings()
        val s = settings.value
        val empId = s.sessionEmpId
        if (s.sessionRole != "STAFF" || empId.isBlank()) return

        viewModelScope.launch {
            _checkFeedback.value = CheckActionFeedback(inProgress = true, message = st.verifyingGps)
            val staff = repository.getStaffById(empId)
            if (staff == null || !staff.isActive) {
                _checkFeedback.value = CheckActionFeedback(false, st.invalidStaffCredentials, true)
                return@launch
            }

            // 1. Face registration & verification enforcement
            if (s.requireFaceVerification) {
                if (!staff.faceRegistered || staff.faceSignature.isBlank()) {
                    _checkFeedback.value = CheckActionFeedback(false, st.faceNotRegisteredMsg, true)
                    return@launch
                }
                if (capturedFaceBitmap == null) {
                    _checkFeedback.value = CheckActionFeedback(false, st.faceMismatch, true)
                    return@launch
                }
                val match = withContext(Dispatchers.Default) {
                    FaceVerificationHelper.verifyFaceAgainstSignature(capturedFaceBitmap, staff.faceSignature)
                }
                if (!match.matched) {
                    _checkFeedback.value = CheckActionFeedback(false, match.errorMessage, true)
                    return@launch
                }
            }

            // 2. Duplicate attendance check (also check yesterday's open Night Shift record for Check-Out)
            val today = ReportGenerator.todayString()
            val todayAttendanceId = "${empId}_${today}"
            val todayExisting = repository.getAttendanceById(todayAttendanceId)

            val isNightShift = ShiftCalculator.isNightShift(staff.shiftStart, staff.shiftEnd, staff.shiftType)
            val targetExisting: AttendanceEntity? = if (isCheckOut && (todayExisting == null || todayExisting.checkInTime.isBlank()) && isNightShift) {
                val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                val yesterday = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                val yRec = repository.getAttendanceById("${empId}_$yesterday")
                if (yRec != null && yRec.checkInTime.isNotBlank() && yRec.checkOutTime.isBlank()) yRec else todayExisting
            } else {
                todayExisting
            }

            if (!isCheckOut && targetExisting != null && targetExisting.checkInTime.isNotBlank()) {
                _checkFeedback.value = CheckActionFeedback(false, "${st.duplicateBlocked}: ${targetExisting.checkInTime}", true)
                return@launch
            }
            if (isCheckOut) {
                if (targetExisting == null || targetExisting.checkInTime.isBlank()) {
                    _checkFeedback.value = CheckActionFeedback(false, "Please Check In first before Check Out.", true)
                    return@launch
                }
                if (targetExisting.checkOutTime.isNotBlank()) {
                    _checkFeedback.value = CheckActionFeedback(false, "${st.duplicateBlocked}: ${targetExisting.checkOutTime}", true)
                    return@launch
                }
            }

            // 3. GPS Location Verification
            var gpsReading: GpsReading? = null
            var distanceMeters = -1
            var gpsVerified = false

            if (s.requireGpsVerification) {
                gpsReading = LocationHelper.fetchCurrentLocation(appContext)
                if (gpsReading == null) {
                    _checkFeedback.value = CheckActionFeedback(false, st.gpsUnavailable, true)
                    return@launch
                }
                if (gpsReading.isMock) {
                    repository.logAudit(
                        "STAFF",
                        staff.empId,
                        staff.name,
                        "MOCK_GPS_BLOCKED",
                        staff.empId,
                        "Blocked spoofed/mock GPS attendance attempt"
                    )
                    _checkFeedback.value = CheckActionFeedback(
                        inProgress = false,
                        message = "Fake / Mock GPS detected. Turn off mock location apps to mark attendance.",
                        isError = true
                    )
                    return@launch
                }
                if (s.workplaceLat != 0.0 || s.workplaceLng != 0.0) {
                    distanceMeters = LocationHelper.distanceInMeters(
                        gpsReading.latitude,
                        gpsReading.longitude,
                        s.workplaceLat,
                        s.workplaceLng
                    )
                    if (distanceMeters > s.geofenceRadiusMeters) {
                        _checkFeedback.value = CheckActionFeedback(
                            inProgress = false,
                            message = "${st.gpsOutOfRange} (${distanceMeters}m > ${s.geofenceRadiusMeters}m)",
                            isError = true
                        )
                        return@launch
                    }
                }
                gpsVerified = true
            }

            // 4. Time, Day/Night Shift Late Entry, Early Exit, Half-Day & Overtime calculation
            val nowEpoch = System.currentTimeMillis()
            val nowTime = ReportGenerator.currentTimeString()
            val effStart = staff.shiftStart.ifBlank { s.shiftStartTime }
            val effEnd = staff.shiftEnd.ifBlank { s.shiftEndTime }
            val effShiftType = if (isNightShift) "NIGHT" else "DAY"

            if (!isCheckOut) {
                val nowMins = currentMinutesOfDay()
                val lateMinutes = ShiftCalculator.computeLateMinutes(
                    checkInMinutesOfDay = nowMins,
                    shiftStart = effStart,
                    shiftEnd = effEnd,
                    graceMinutes = s.lateGraceMinutes
                )
                val isLate = lateMinutes > 0
                val status = if (isLate) AttendanceStatus.LATE else AttendanceStatus.PRESENT

                val record = AttendanceEntity(
                    attendanceId = todayAttendanceId,
                    empId = staff.empId,
                    staffName = staff.name,
                    date = today,
                    checkInTime = nowTime,
                    checkInEpoch = nowEpoch,
                    status = status,
                    isLate = isLate,
                    lateMinutes = lateMinutes,
                    shiftType = effShiftType,
                    gpsVerified = gpsVerified,
                    checkInLat = gpsReading?.latitude ?: 0.0,
                    checkInLng = gpsReading?.longitude ?: 0.0,
                    checkInDistanceMeters = distanceMeters,
                    faceVerified = s.requireFaceVerification
                )
                repository.saveAttendance(record, "STAFF", staff.empId, staff.name, "CHECK_IN")
                _checkFeedback.value = CheckActionFeedback(
                    inProgress = false,
                    message = "${st.checkedInAt}: $nowTime ($effShiftType • $status)",
                    isError = false
                )
            } else {
                val prev = targetExisting!!
                val workedMins = ((nowEpoch - prev.checkInEpoch) / 60_000L).toInt().coerceAtLeast(0)
                val nowMins = currentMinutesOfDay()
                val earlyMins = ShiftCalculator.computeEarlyExitMinutes(nowMins, effStart, effEnd)
                val isEarly = earlyMins > 15
                val shiftDuration = ShiftCalculator.computeShiftDurationMinutes(effStart, effEnd)
                val autoOtMins = ShiftCalculator.computeOvertimeMinutes(workedMins, shiftDuration)
                val finalOtMins = maxOf(prev.overtimeMinutes, autoOtMins)

                val finalStatus = when {
                    workedMins < s.halfDayMinutes -> AttendanceStatus.HALF_DAY
                    prev.isLate -> AttendanceStatus.LATE
                    else -> AttendanceStatus.PRESENT
                }

                val updated = prev.copy(
                    checkOutTime = nowTime,
                    checkOutEpoch = nowEpoch,
                    workedMinutes = workedMins,
                    overtimeMinutes = finalOtMins,
                    shiftType = effShiftType,
                    isEarlyExit = isEarly,
                    earlyExitMinutes = if (isEarly) earlyMins else 0,
                    status = finalStatus,
                    checkOutLat = gpsReading?.latitude ?: 0.0,
                    checkOutLng = gpsReading?.longitude ?: 0.0,
                    checkOutDistanceMeters = distanceMeters,
                    gpsVerified = prev.gpsVerified && gpsVerified,
                    faceVerified = prev.faceVerified || s.requireFaceVerification
                )
                repository.saveAttendance(updated, "STAFF", staff.empId, staff.name, "CHECK_OUT")
                val otMsg = if (finalOtMins > 0) " • OT ${finalOtMins}m" else ""
                _checkFeedback.value = CheckActionFeedback(
                    inProgress = false,
                    message = "${st.checkedOutAt}: $nowTime (${workedMins} mins$otMsg)",
                    isError = false
                )
            }

            performSync(pushSettings = false, silent = true)
        }
    }

    fun submitStaffLeave(startDate: String, endDate: String, leaveType: String, reason: String) {
        val s = settings.value
        if (s.sessionRole != "STAFF" || s.sessionEmpId.isBlank()) return
        val cleanStart = startDate.trim()
        val cleanEnd = endDate.trim()
        if (!ReportGenerator.isValidIsoDate(cleanStart) || !ReportGenerator.isValidIsoDate(cleanEnd) || cleanEnd < cleanStart) {
            _bannerMessage.value = "Please enter valid dates (YYYY-MM-DD, end >= start)" to true
            return
        }
        viewModelScope.launch {
            repository.submitLeave(
                empId = s.sessionEmpId,
                staffName = s.sessionEmpName,
                startDate = cleanStart,
                endDate = cleanEnd,
                leaveType = leaveType,
                reason = reason
            )
            _bannerMessage.value = "Leave request submitted" to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun updateLeaveApproval(leaveId: String, newStatus: String) {
        if (settings.value.sessionRole != "OWNER") return
        viewModelScope.launch {
            repository.updateLeaveStatus(leaveId, newStatus, "Owner")
            _bannerMessage.value = "Leave marked $newStatus" to false
            performSync(pushSettings = false, silent = true)
        }
    }

    fun saveSheetsSettings(url: String, token: String, autoSync: Boolean) {
        if (settings.value.sessionRole != "OWNER") return
        if (url.isNotBlank() && !SecurityUtils.isValidUrl(url)) {
            _bannerMessage.value = "Enter a valid public https:// URL" to true
            return
        }
        viewModelScope.launch {
            prefs.updateSheetsConfig(url, token, autoSync)
            repository.logAudit("OWNER", "OWNER", "Owner", "SHEETS_CONFIG_UPDATED", "SETTINGS", "Updated Apps Script URL & AutoSync=$autoSync")
            if (SecurityUtils.isValidUrl(url) && token.isNotBlank()) {
                _syncInProgress.value = true
                val pushRes = repository.pushPendingToSheets(includeSettings = true)
                val pullRes = repository.pullFromSheets()
                _syncInProgress.value = false
                when {
                    pushRes is SyncOutcome.Error ->
                        _bannerMessage.value = "Saved, sync error: ${pushRes.reason}" to true
                    pullRes is SyncOutcome.Error ->
                        _bannerMessage.value = "Saved, pull error: ${pullRes.reason}" to true
                    else ->
                        _bannerMessage.value = "Google Sheet linked & synced for all staff!" to false
                }
            } else {
                _bannerMessage.value = "Google Sheets settings saved" to false
            }
        }
    }

    fun connectViaCompanyPayload(rawInput: String, silentIfInvalid: Boolean = false) {
        val parsed = SecurityUtils.parseCompanyConnectInput(rawInput)
        if (parsed == null) {
            if (!silentIfInvalid) {
                _bannerMessage.value = "Invalid company link or SKLINK code" to true
            }
            return
        }
        viewModelScope.launch {
            prefs.updateSheetsConfig(parsed.url, parsed.token, autoSync = true)
            _syncInProgress.value = true
            val res = repository.pullFromSheets()
            _syncInProgress.value = false
            repository.logAudit("STAFF", "DEVICE", "Device", "COMPANY_SHEET_LINKED", "SETTINGS", "Linked via 1-tap company setup")
            when (res) {
                is SyncOutcome.Success ->
                    _bannerMessage.value = "Google Sheet linked! Staff synced." to false
                is SyncOutcome.Error ->
                    _bannerMessage.value = "Linked, sync retry: ${res.reason}" to true
                SyncOutcome.NotConfigured ->
                    _bannerMessage.value = strings().notConfigured to true
            }
        }
    }

    fun refreshStaffFromSheets(silent: Boolean = false) {
        viewModelScope.launch {
            val snap = prefs.getSnapshot()
            if (!SecurityUtils.isValidUrl(snap.sheetsWebAppUrl) || snap.sheetsApiToken.isBlank()) {
                if (!silent) _bannerMessage.value = strings().notConfigured to true
                return@launch
            }
            _syncInProgress.value = true
            val res = repository.pullFromSheets()
            _syncInProgress.value = false
            if (!silent) {
                when (res) {
                    is SyncOutcome.Success -> _bannerMessage.value = res.message to false
                    is SyncOutcome.Error -> _bannerMessage.value = "Refresh failed: ${res.reason}" to true
                    SyncOutcome.NotConfigured -> _bannerMessage.value = strings().notConfigured to true
                }
            }
        }
    }

    fun saveWorkplaceAndRules(
        workplaceName: String,
        lat: Double,
        lng: Double,
        radiusMeters: Int,
        shiftStart: String,
        shiftEnd: String,
        graceMinutes: Int,
        halfDayMinutes: Int,
        requireGps: Boolean,
        requireFace: Boolean
    ) {
        if (settings.value.sessionRole != "OWNER") return
        val cleanStart = normalizeShiftTime(shiftStart, "09:00")
        val cleanEnd = normalizeShiftTime(shiftEnd, "18:00")
        viewModelScope.launch {
            prefs.updateWorkplaceAndRules(
                workplaceName = SecurityUtils.sanitizeInput(workplaceName, 80).ifBlank { "SK Namkeen Unit" },
                lat = lat,
                lng = lng,
                radiusMeters = radiusMeters,
                shiftStart = cleanStart,
                shiftEnd = cleanEnd,
                graceMinutes = graceMinutes,
                halfDayMinutes = halfDayMinutes,
                requireGps = requireGps,
                requireFace = requireFace
            )
            repository.logAudit(
                "OWNER",
                "OWNER",
                "Owner",
                "WORKPLACE_RULES_UPDATED",
                "SETTINGS",
                "$workplaceName (${String.format(Locale.US, "%.4f,%.4f", lat, lng)}, ${radiusMeters}m)"
            )
            _bannerMessage.value = "Workplace & shift rules saved" to false
            performSync(pushSettings = true, silent = true)
        }
    }

    suspend fun captureCurrentGpsForWorkplace(): GpsReading? {
        return LocationHelper.fetchCurrentLocation(appContext)
    }

    fun syncNow() {
        viewModelScope.launch {
            performSync(pushSettings = settings.value.sessionRole == "OWNER", silent = false)
        }
    }

    fun pullFromSheets() {
        viewModelScope.launch {
            _syncInProgress.value = true
            when (val res = repository.pullFromSheets()) {
                is SyncOutcome.Success -> _bannerMessage.value = res.message to false
                is SyncOutcome.Error -> _bannerMessage.value = "Pull failed: ${res.reason}" to true
                SyncOutcome.NotConfigured -> _bannerMessage.value = strings().notConfigured to true
            }
            _syncInProgress.value = false
        }
    }

    private suspend fun performSync(pushSettings: Boolean, silent: Boolean) {
        _syncInProgress.value = true
        val firestoreRes = repository.syncPendingToFirestore(
            firestoreRepo = firestoreRepo,
            userId = currentUserId,
            includeSettings = pushSettings
        )
        val sheetsRes = repository.pushPendingToSheets(includeSettings = pushSettings)
        when (sheetsRes) {
            is SyncOutcome.Success -> {
                if (!silent) _bannerMessage.value = "${sheetsRes.message} (${sheetsRes.pushedCount} items)" to false
            }
            is SyncOutcome.Error -> {
                if (!silent) _bannerMessage.value = "${strings().syncFailed}: ${sheetsRes.reason}" to true
            }
            SyncOutcome.NotConfigured -> {
                if (!silent) {
                    firestoreRes.onSuccess { count ->
                        _bannerMessage.value = "Synced with Firebase Cloud ($count items)" to false
                    }.onFailure { err ->
                        _bannerMessage.value = "${strings().syncFailed}: ${err.localizedMessage ?: "Cloud error"}" to true
                    }
                }
            }
        }
        _syncInProgress.value = false
    }

    fun computeMonthlySalaryRows(monthPrefix: String = ReportGenerator.currentMonthPrefix()): List<SalaryRow> {
        return ReportGenerator.computeSalarySummary(
            staffList = allStaff.value,
            attendanceList = allAttendance.value,
            leavesList = allLeaves.value,
            monthPrefix = monthPrefix
        )
    }

    suspend fun exportBackupJson(): String {
        if (settings.value.sessionRole != "OWNER") return ""
        return repository.exportLocalBackupJson()
    }

    fun restoreBackupJson(json: String) {
        if (settings.value.sessionRole != "OWNER") return
        viewModelScope.launch {
            val res = repository.restoreLocalBackupJson(json)
            res.onSuccess { count ->
                repository.logAudit("OWNER", "OWNER", "Owner", "BACKUP_RESTORED", "DB", "Restored $count records")
                _bannerMessage.value = "Restored $count records safely" to false
            }.onFailure { err ->
                _bannerMessage.value = "Restore failed: ${err.localizedMessage}" to true
            }
        }
    }

    private fun normalizeShiftTime(raw: String, fallback: String): String {
        val parts = raw.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()
        val m = parts.getOrNull(1)?.toIntOrNull()
        if (h == null || m == null || h !in 0..23 || m !in 0..59) return fallback
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private fun parseMinutesOfDay(hhmm: String): Int {
        val parts = hhmm.trim().split(":")
        val h = (parts.getOrNull(0)?.toIntOrNull() ?: 9).coerceIn(0, 23)
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, 59)
        return (h * 60) + m
    }

    private fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return (cal.get(Calendar.HOUR_OF_DAY) * 60) + cal.get(Calendar.MINUTE)
    }
}
