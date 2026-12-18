package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class StaffDto(
    val empId: String,
    val name: String,
    val phone: String = "",
    val department: String = "",
    val designation: String = "",
    val dailyWage: Double = 0.0,
    val monthlySalary: Double = 0.0,
    val shiftStart: String = "09:00",
    val shiftEnd: String = "18:00",
    val shiftType: String = "DAY",
    val otHourlyRate: Double = 0.0,
    val faceRegistered: Boolean = false,
    val isActive: Boolean = true,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class AttendanceDto(
    val attendanceId: String,
    val empId: String,
    val staffName: String,
    val date: String,
    val checkInTime: String = "",
    val checkOutTime: String = "",
    val checkInEpoch: Long = 0L,
    val checkOutEpoch: Long = 0L,
    val status: String = "PRESENT",
    val isLate: Boolean = false,
    val lateMinutes: Int = 0,
    val isEarlyExit: Boolean = false,
    val earlyExitMinutes: Int = 0,
    val workedMinutes: Int = 0,
    val overtimeMinutes: Int = 0,
    val shiftType: String = "DAY",
    val gpsVerified: Boolean = false,
    val checkInLat: Double = 0.0,
    val checkInLng: Double = 0.0,
    val checkInDistanceMeters: Int = -1,
    val checkOutLat: Double = 0.0,
    val checkOutLng: Double = 0.0,
    val checkOutDistanceMeters: Int = -1,
    val faceVerified: Boolean = false,
    val notes: String = "",
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class LeaveDto(
    val leaveId: String,
    val empId: String,
    val staffName: String,
    val startDate: String,
    val endDate: String,
    val leaveType: String,
    val reason: String = "",
    val status: String,
    val approvedBy: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class AuditDto(
    val auditId: String,
    val timestamp: Long,
    val actorRole: String,
    val actorId: String,
    val actorName: String,
    val action: String,
    val targetId: String = "",
    val details: String = ""
)

@JsonClass(generateAdapter = true)
data class SettingsDto(
    val workplaceName: String,
    val workplaceLat: Double,
    val workplaceLng: Double,
    val geofenceRadiusMeters: Int,
    val shiftStartTime: String,
    val shiftEndTime: String,
    val lateGraceMinutes: Int,
    val halfDayMinutes: Int,
    val requireGpsVerification: Boolean,
    val requireFaceVerification: Boolean,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class SyncPushRequest(
    val action: String = "push",
    val token: String,
    val staff: List<StaffDto> = emptyList(),
    val attendance: List<AttendanceDto> = emptyList(),
    val leaves: List<LeaveDto> = emptyList(),
    val audit: List<AuditDto> = emptyList(),
    val settings: SettingsDto? = null
)

@JsonClass(generateAdapter = true)
data class SyncPullRequest(
    val action: String = "pull",
    val token: String
)

@JsonClass(generateAdapter = true)
data class SyncApiResponse(
    val ok: Boolean = false,
    val message: String = "",
    val error: String = "",
    val syncedStaffIds: List<String> = emptyList(),
    val syncedAttendanceIds: List<String> = emptyList(),
    val syncedLeaveIds: List<String> = emptyList(),
    val syncedAuditIds: List<String> = emptyList(),
    val staff: List<StaffDto> = emptyList(),
    val attendance: List<AttendanceDto> = emptyList(),
    val leaves: List<LeaveDto> = emptyList(),
    val audit: List<AuditDto> = emptyList(),
    val settings: SettingsDto? = null,
    val serverTime: Long = 0L
)

@JsonClass(generateAdapter = true)
data class LocalBackupBundle(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val staff: List<StaffDto> = emptyList(),
    val attendance: List<AttendanceDto> = emptyList(),
    val leaves: List<LeaveDto> = emptyList(),
    val audit: List<AuditDto> = emptyList(),
    val settings: SettingsDto? = null
)
