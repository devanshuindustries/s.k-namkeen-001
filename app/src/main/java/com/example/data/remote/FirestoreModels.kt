package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.local.AppSettings
import com.example.data.local.AttendanceEntity
import com.example.data.local.AttendanceStatus
import com.example.data.local.AuditLogEntity
import com.example.data.local.LeaveEntity
import com.example.data.local.LeaveStatus
import com.example.data.local.StaffEntity
import com.example.data.local.SyncStatus
import com.example.security.SecurityUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "email" to email.take(160),
        "displayName" to displayName.take(100),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "email" to email.take(160),
        "displayName" to displayName.take(100),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreStaffRecord(
    @DocumentId val id: String = "",
    val empId: String = "",
    val name: String = "",
    val phone: String = "",
    val department: String = "Production",
    val designation: String = "Staff",
    val dailyWage: Double = 500.0,
    val monthlySalary: Double = 15000.0,
    val shiftStart: String = "09:00",
    val shiftEnd: String = "18:00",
    val shiftType: String = "DAY",
    val otHourlyRate: Double = 0.0,
    val faceRegistered: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "empId" to empId.take(32),
        "name" to name.take(80).ifBlank { empId.take(32) },
        "phone" to phone.take(20),
        "department" to department.take(60),
        "designation" to designation.take(60),
        "dailyWage" to dailyWage.coerceIn(0.0, 100000.0),
        "monthlySalary" to monthlySalary.coerceIn(0.0, 5000000.0),
        "shiftStart" to shiftStart.take(10).ifBlank { "09:00" },
        "shiftEnd" to shiftEnd.take(10).ifBlank { "18:00" },
        "shiftType" to if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
        "otHourlyRate" to otHourlyRate.coerceIn(0.0, 50000.0),
        "faceRegistered" to faceRegistered,
        "active" to active,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.take(80).ifBlank { empId.take(32) },
        "phone" to phone.take(20),
        "department" to department.take(60),
        "designation" to designation.take(60),
        "dailyWage" to dailyWage.coerceIn(0.0, 100000.0),
        "monthlySalary" to monthlySalary.coerceIn(0.0, 5000000.0),
        "shiftStart" to shiftStart.take(10).ifBlank { "09:00" },
        "shiftEnd" to shiftEnd.take(10).ifBlank { "18:00" },
        "shiftType" to if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
        "otHourlyRate" to otHourlyRate.coerceIn(0.0, 50000.0),
        "faceRegistered" to faceRegistered,
        "active" to active,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toLocalEntity(existingLocal: StaffEntity?): StaffEntity {
        val remoteUpdatedMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        val remoteCreatedMs = createdAt?.toDate()?.time ?: existingLocal?.createdAt ?: remoteUpdatedMs
        return StaffEntity(
            empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
            name = SecurityUtils.sanitizeInput(name, 80),
            phone = SecurityUtils.sanitizeInput(phone, 20),
            department = SecurityUtils.sanitizeInput(department, 60),
            designation = SecurityUtils.sanitizeInput(designation, 60),
            dailyWage = dailyWage.coerceAtLeast(0.0),
            monthlySalary = monthlySalary.coerceAtLeast(0.0),
            shiftStart = SecurityUtils.sanitizeInput(shiftStart, 10).ifBlank { "09:00" },
            shiftEnd = SecurityUtils.sanitizeInput(shiftEnd, 10).ifBlank { "18:00" },
            shiftType = if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
            otHourlyRate = otHourlyRate.coerceAtLeast(0.0),
            faceRegistered = (existingLocal?.faceRegistered == true) || faceRegistered,
            // Preserve strictly local-only PII, password hash, and biometric template
            facePhotoPath = existingLocal?.facePhotoPath ?: "",
            faceSignature = existingLocal?.faceSignature ?: "",
            aadhaarLast4 = existingLocal?.aadhaarLast4 ?: "",
            passwordHash = existingLocal?.passwordHash ?: "",
            passwordSalt = existingLocal?.passwordSalt ?: "",
            isActive = active,
            createdAt = remoteCreatedMs,
            updatedAt = remoteUpdatedMs,
            syncStatus = SyncStatus.SYNCED,
            syncError = ""
        )
    }
}

fun StaffEntity.toFirestoreRecord(): FirestoreStaffRecord = FirestoreStaffRecord(
    empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
    name = SecurityUtils.sanitizeInput(name, 80),
    phone = SecurityUtils.sanitizeInput(phone, 20),
    department = SecurityUtils.sanitizeInput(department, 60),
    designation = SecurityUtils.sanitizeInput(designation, 60),
    dailyWage = dailyWage.coerceIn(0.0, 100000.0),
    monthlySalary = monthlySalary.coerceIn(0.0, 5000000.0),
    shiftStart = shiftStart.take(10).ifBlank { "09:00" },
    shiftEnd = shiftEnd.take(10).ifBlank { "18:00" },
    shiftType = if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
    otHourlyRate = otHourlyRate.coerceIn(0.0, 50000.0),
    faceRegistered = faceRegistered,
    active = isActive
)

@Keep
@IgnoreExtraProperties
data class FirestoreAttendanceRecord(
    @DocumentId val id: String = "",
    val attendanceId: String = "",
    val empId: String = "",
    val staffName: String = "",
    val date: String = "",
    val checkInTime: String = "",
    val checkOutTime: String = "",
    val checkInEpoch: Long = 0L,
    val checkOutEpoch: Long = 0L,
    val status: String = AttendanceStatus.PRESENT,
    val late: Boolean = false,
    val lateMinutes: Long = 0L,
    val earlyExit: Boolean = false,
    val earlyExitMinutes: Long = 0L,
    val workedMinutes: Long = 0L,
    val overtimeMinutes: Long = 0L,
    val shiftType: String = "DAY",
    val gpsVerified: Boolean = false,
    val checkInLat: Double = 0.0,
    val checkInLng: Double = 0.0,
    val checkInDistanceMeters: Long = -1L,
    val checkOutLat: Double = 0.0,
    val checkOutLng: Double = 0.0,
    val checkOutDistanceMeters: Long = -1L,
    val faceVerified: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    private fun safeStatus(): String = when (status) {
        AttendanceStatus.PRESENT,
        AttendanceStatus.LATE,
        AttendanceStatus.HALF_DAY,
        AttendanceStatus.ABSENT,
        AttendanceStatus.ON_LEAVE -> status
        else -> AttendanceStatus.PRESENT
    }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "attendanceId" to attendanceId.take(64),
        "empId" to empId.take(32),
        "staffName" to staffName.take(80).ifBlank { empId.take(32) },
        "date" to date.take(16).ifBlank { "1970-01-01" },
        "checkInTime" to checkInTime.take(16),
        "checkOutTime" to checkOutTime.take(16),
        "checkInEpoch" to checkInEpoch.coerceAtLeast(0L),
        "checkOutEpoch" to checkOutEpoch.coerceAtLeast(0L),
        "status" to safeStatus(),
        "late" to late,
        "lateMinutes" to lateMinutes.coerceIn(0L, 1440L),
        "earlyExit" to earlyExit,
        "earlyExitMinutes" to earlyExitMinutes.coerceIn(0L, 1440L),
        "workedMinutes" to workedMinutes.coerceIn(0L, 1440L),
        "overtimeMinutes" to overtimeMinutes.coerceIn(0L, 720L),
        "shiftType" to if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
        "gpsVerified" to gpsVerified,
        "checkInLat" to checkInLat.coerceIn(-90.0, 90.0),
        "checkInLng" to checkInLng.coerceIn(-180.0, 180.0),
        "checkInDistanceMeters" to checkInDistanceMeters.coerceIn(-1L, 20000000L),
        "checkOutLat" to checkOutLat.coerceIn(-90.0, 90.0),
        "checkOutLng" to checkOutLng.coerceIn(-180.0, 180.0),
        "checkOutDistanceMeters" to checkOutDistanceMeters.coerceIn(-1L, 20000000L),
        "faceVerified" to faceVerified,
        "notes" to notes.take(300),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "staffName" to staffName.take(80).ifBlank { empId.take(32) },
        "checkInTime" to checkInTime.take(16),
        "checkOutTime" to checkOutTime.take(16),
        "checkInEpoch" to checkInEpoch.coerceAtLeast(0L),
        "checkOutEpoch" to checkOutEpoch.coerceAtLeast(0L),
        "status" to safeStatus(),
        "late" to late,
        "lateMinutes" to lateMinutes.coerceIn(0L, 1440L),
        "earlyExit" to earlyExit,
        "earlyExitMinutes" to earlyExitMinutes.coerceIn(0L, 1440L),
        "workedMinutes" to workedMinutes.coerceIn(0L, 1440L),
        "overtimeMinutes" to overtimeMinutes.coerceIn(0L, 720L),
        "shiftType" to if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
        "gpsVerified" to gpsVerified,
        "checkInLat" to checkInLat.coerceIn(-90.0, 90.0),
        "checkInLng" to checkInLng.coerceIn(-180.0, 180.0),
        "checkInDistanceMeters" to checkInDistanceMeters.coerceIn(-1L, 20000000L),
        "checkOutLat" to checkOutLat.coerceIn(-90.0, 90.0),
        "checkOutLng" to checkOutLng.coerceIn(-180.0, 180.0),
        "checkOutDistanceMeters" to checkOutDistanceMeters.coerceIn(-1L, 20000000L),
        "faceVerified" to faceVerified,
        "notes" to notes.take(300),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toLocalEntity(): AttendanceEntity {
        val remoteUpdatedMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        return AttendanceEntity(
            attendanceId = SecurityUtils.sanitizeInput(attendanceId.ifBlank { id }, 64),
            empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
            staffName = SecurityUtils.sanitizeInput(staffName, 80),
            date = SecurityUtils.sanitizeInput(date, 16),
            checkInTime = SecurityUtils.sanitizeInput(checkInTime, 16),
            checkOutTime = SecurityUtils.sanitizeInput(checkOutTime, 16),
            checkInEpoch = checkInEpoch.coerceAtLeast(0L),
            checkOutEpoch = checkOutEpoch.coerceAtLeast(0L),
            status = safeStatus(),
            isLate = late,
            lateMinutes = lateMinutes.toInt().coerceIn(0, 1440),
            isEarlyExit = earlyExit,
            earlyExitMinutes = earlyExitMinutes.toInt().coerceIn(0, 1440),
            workedMinutes = workedMinutes.toInt().coerceIn(0, 1440),
            overtimeMinutes = overtimeMinutes.toInt().coerceIn(0, 720),
            shiftType = if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
            gpsVerified = gpsVerified,
            checkInLat = checkInLat.coerceIn(-90.0, 90.0),
            checkInLng = checkInLng.coerceIn(-180.0, 180.0),
            checkInDistanceMeters = checkInDistanceMeters.toInt(),
            checkOutLat = checkOutLat.coerceIn(-90.0, 90.0),
            checkOutLng = checkOutLng.coerceIn(-180.0, 180.0),
            checkOutDistanceMeters = checkOutDistanceMeters.toInt(),
            faceVerified = faceVerified,
            notes = SecurityUtils.sanitizeInput(notes, 300),
            updatedAt = remoteUpdatedMs,
            syncStatus = SyncStatus.SYNCED,
            syncError = ""
        )
    }
}

fun AttendanceEntity.toFirestoreRecord(): FirestoreAttendanceRecord = FirestoreAttendanceRecord(
    attendanceId = SecurityUtils.sanitizeInput(attendanceId, 64),
    empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
    staffName = SecurityUtils.sanitizeInput(staffName, 80),
    date = date.take(16),
    checkInTime = checkInTime.take(16),
    checkOutTime = checkOutTime.take(16),
    checkInEpoch = checkInEpoch.coerceAtLeast(0L),
    checkOutEpoch = checkOutEpoch.coerceAtLeast(0L),
    status = status,
    late = isLate,
    lateMinutes = lateMinutes.toLong().coerceIn(0L, 1440L),
    earlyExit = isEarlyExit,
    earlyExitMinutes = earlyExitMinutes.toLong().coerceIn(0L, 1440L),
    workedMinutes = workedMinutes.toLong().coerceIn(0L, 1440L),
    overtimeMinutes = overtimeMinutes.toLong().coerceIn(0L, 720L),
    shiftType = if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
    gpsVerified = gpsVerified,
    checkInLat = checkInLat.coerceIn(-90.0, 90.0),
    checkInLng = checkInLng.coerceIn(-180.0, 180.0),
    checkInDistanceMeters = checkInDistanceMeters.toLong().coerceIn(-1L, 20000000L),
    checkOutLat = checkOutLat.coerceIn(-90.0, 90.0),
    checkOutLng = checkOutLng.coerceIn(-180.0, 180.0),
    checkOutDistanceMeters = checkOutDistanceMeters.toLong().coerceIn(-1L, 20000000L),
    faceVerified = faceVerified,
    notes = SecurityUtils.sanitizeInput(notes, 300)
)

@Keep
@IgnoreExtraProperties
data class FirestoreLeaveRecord(
    @DocumentId val id: String = "",
    val leaveId: String = "",
    val empId: String = "",
    val staffName: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val leaveType: String = "CASUAL",
    val reason: String = "",
    val status: String = LeaveStatus.PENDING,
    val approvedBy: String = "",
    val clientCreatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    private fun safeStatus(): String = when (status) {
        LeaveStatus.PENDING, LeaveStatus.APPROVED, LeaveStatus.REJECTED -> status
        else -> LeaveStatus.PENDING
    }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "leaveId" to leaveId.take(64),
        "empId" to empId.take(32),
        "staffName" to staffName.take(80).ifBlank { empId.take(32) },
        "startDate" to startDate.take(16).ifBlank { "1970-01-01" },
        "endDate" to endDate.take(16).ifBlank { "1970-01-01" },
        "leaveType" to leaveType.take(24).ifBlank { "CASUAL" },
        "reason" to reason.take(300),
        "status" to safeStatus(),
        "approvedBy" to approvedBy.take(80),
        "clientCreatedAt" to clientCreatedAt.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "staffName" to staffName.take(80).ifBlank { empId.take(32) },
        "startDate" to startDate.take(16).ifBlank { "1970-01-01" },
        "endDate" to endDate.take(16).ifBlank { "1970-01-01" },
        "leaveType" to leaveType.take(24).ifBlank { "CASUAL" },
        "reason" to reason.take(300),
        "status" to safeStatus(),
        "approvedBy" to approvedBy.take(80),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toLocalEntity(): LeaveEntity {
        val remoteUpdatedMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        return LeaveEntity(
            leaveId = SecurityUtils.sanitizeInput(leaveId.ifBlank { id }, 64),
            empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
            staffName = SecurityUtils.sanitizeInput(staffName, 80),
            startDate = SecurityUtils.sanitizeInput(startDate, 16),
            endDate = SecurityUtils.sanitizeInput(endDate, 16),
            leaveType = SecurityUtils.sanitizeInput(leaveType, 24),
            reason = SecurityUtils.sanitizeInput(reason, 300),
            status = safeStatus(),
            approvedBy = SecurityUtils.sanitizeInput(approvedBy, 80),
            createdAt = if (clientCreatedAt > 0L) clientCreatedAt else remoteUpdatedMs,
            updatedAt = remoteUpdatedMs,
            syncStatus = SyncStatus.SYNCED,
            syncError = ""
        )
    }
}

fun LeaveEntity.toFirestoreRecord(): FirestoreLeaveRecord = FirestoreLeaveRecord(
    leaveId = SecurityUtils.sanitizeInput(leaveId, 64),
    empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
    staffName = SecurityUtils.sanitizeInput(staffName, 80),
    startDate = startDate.take(16),
    endDate = endDate.take(16),
    leaveType = leaveType.take(24).ifBlank { "CASUAL" },
    reason = SecurityUtils.sanitizeInput(reason, 300),
    status = status,
    approvedBy = SecurityUtils.sanitizeInput(approvedBy, 80),
    clientCreatedAt = createdAt.coerceAtLeast(0L)
)

@Keep
@IgnoreExtraProperties
data class FirestoreAuditRecord(
    @DocumentId val id: String = "",
    val auditId: String = "",
    val timestamp: Long = 0L,
    val actorRole: String = "OWNER",
    val actorId: String = "OWNER",
    val actorName: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    private fun safeRole(): String = if (actorRole == "STAFF") "STAFF" else "OWNER"

    fun toCreateMap(): Map<String, Any> = mapOf(
        "auditId" to auditId.take(80),
        "timestamp" to timestamp.coerceAtLeast(0L),
        "actorRole" to safeRole(),
        "actorId" to actorId.take(32).ifBlank { "OWNER" },
        "actorName" to actorName.take(80),
        "action" to action.take(64).ifBlank { "EVENT" },
        "targetId" to targetId.take(80),
        "details" to details.take(300),
        "createdAt" to FieldValue.serverTimestamp()
    )

    fun toLocalEntity(): AuditLogEntity = AuditLogEntity(
        auditId = SecurityUtils.sanitizeInput(auditId.ifBlank { id }, 80),
        timestamp = timestamp.coerceAtLeast(0L),
        actorRole = safeRole(),
        actorId = SecurityUtils.sanitizeInput(actorId, 32),
        actorName = SecurityUtils.sanitizeInput(actorName, 80),
        action = SecurityUtils.sanitizeInput(action, 64),
        targetId = SecurityUtils.sanitizeInput(targetId, 80),
        details = SecurityUtils.sanitizeInput(details, 300),
        syncStatus = SyncStatus.SYNCED,
        syncError = ""
    )
}

fun AuditLogEntity.toFirestoreRecord(): FirestoreAuditRecord = FirestoreAuditRecord(
    auditId = SecurityUtils.sanitizeInput(auditId, 80),
    timestamp = timestamp.coerceAtLeast(0L),
    actorRole = if (actorRole == "STAFF") "STAFF" else "OWNER",
    actorId = SecurityUtils.sanitizeInput(actorId, 32).ifBlank { "OWNER" },
    actorName = SecurityUtils.sanitizeInput(actorName, 80),
    action = SecurityUtils.sanitizeInput(action, 64).ifBlank { "EVENT" },
    targetId = SecurityUtils.sanitizeInput(targetId, 80),
    details = SecurityUtils.sanitizeInput(details, 300)
)

@Keep
@IgnoreExtraProperties
data class FirestoreWorkplaceSettings(
    @DocumentId val id: String = "",
    val workplaceName: String = "SK Namkeen Unit",
    val workplaceLat: Double = 0.0,
    val workplaceLng: Double = 0.0,
    val geofenceRadiusMeters: Long = 150L,
    val shiftStartTime: String = "09:00",
    val shiftEndTime: String = "18:00",
    val lateGraceMinutes: Long = 15L,
    val halfDayMinutes: Long = 270L,
    val requireGpsVerification: Boolean = true,
    val requireFaceVerification: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "workplaceName" to workplaceName.take(80).ifBlank { "SK Namkeen Unit" },
        "workplaceLat" to workplaceLat.coerceIn(-90.0, 90.0),
        "workplaceLng" to workplaceLng.coerceIn(-180.0, 180.0),
        "geofenceRadiusMeters" to geofenceRadiusMeters.coerceIn(25L, 5000L),
        "shiftStartTime" to shiftStartTime.take(10).ifBlank { "09:00" },
        "shiftEndTime" to shiftEndTime.take(10).ifBlank { "18:00" },
        "lateGraceMinutes" to lateGraceMinutes.coerceIn(0L, 180L),
        "halfDayMinutes" to halfDayMinutes.coerceIn(60L, 480L),
        "requireGpsVerification" to requireGpsVerification,
        "requireFaceVerification" to requireFaceVerification,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "workplaceName" to workplaceName.take(80).ifBlank { "SK Namkeen Unit" },
        "workplaceLat" to workplaceLat.coerceIn(-90.0, 90.0),
        "workplaceLng" to workplaceLng.coerceIn(-180.0, 180.0),
        "geofenceRadiusMeters" to geofenceRadiusMeters.coerceIn(25L, 5000L),
        "shiftStartTime" to shiftStartTime.take(10).ifBlank { "09:00" },
        "shiftEndTime" to shiftEndTime.take(10).ifBlank { "18:00" },
        "lateGraceMinutes" to lateGraceMinutes.coerceIn(0L, 180L),
        "halfDayMinutes" to halfDayMinutes.coerceIn(60L, 480L),
        "requireGpsVerification" to requireGpsVerification,
        "requireFaceVerification" to requireFaceVerification,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun AppSettings.toFirestoreWorkplaceSettings(): FirestoreWorkplaceSettings = FirestoreWorkplaceSettings(
    workplaceName = SecurityUtils.sanitizeInput(workplaceName, 80).ifBlank { "SK Namkeen Unit" },
    workplaceLat = workplaceLat.coerceIn(-90.0, 90.0),
    workplaceLng = workplaceLng.coerceIn(-180.0, 180.0),
    geofenceRadiusMeters = geofenceRadiusMeters.toLong().coerceIn(25L, 5000L),
    shiftStartTime = shiftStartTime.take(10).ifBlank { "09:00" },
    shiftEndTime = shiftEndTime.take(10).ifBlank { "18:00" },
    lateGraceMinutes = lateGraceMinutes.toLong().coerceIn(0L, 180L),
    halfDayMinutes = halfDayMinutes.toLong().coerceIn(60L, 480L),
    requireGpsVerification = requireGpsVerification,
    requireFaceVerification = requireFaceVerification
)
