package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
}

object AttendanceStatus {
    const val PRESENT = "PRESENT"
    const val LATE = "LATE"
    const val HALF_DAY = "HALF_DAY"
    const val ABSENT = "ABSENT"
    const val ON_LEAVE = "ON_LEAVE"
}

object LeaveStatus {
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

@Entity(tableName = "staff")
data class StaffEntity(
    @PrimaryKey val empId: String,
    val name: String,
    val phone: String = "",
    val department: String = "Production",
    val designation: String = "Staff",
    val dailyWage: Double = 500.0,
    val monthlySalary: Double = 15000.0,
    val shiftStart: String = "09:00",
    val shiftEnd: String = "18:00",
    val shiftType: String = "DAY", // DAY or NIGHT
    val otHourlyRate: Double = 0.0, // 0 => auto dailyWage / 8
    val faceRegistered: Boolean = false,
    // Kept strictly local on device; never synced to Google Sheets
    val facePhotoPath: String = "",
    val faceSignature: String = "",
    val aadhaarLast4: String = "",
    val passwordHash: String = "",
    val passwordSalt: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING,
    val syncError: String = ""
)

@Entity(tableName = "attendance")
data class AttendanceEntity(
    @PrimaryKey val attendanceId: String, // Deterministic: "${empId}_${date}"
    val empId: String,
    val staffName: String,
    val date: String, // yyyy-MM-dd
    val checkInTime: String = "", // HH:mm:ss
    val checkOutTime: String = "", // HH:mm:ss
    val checkInEpoch: Long = 0L,
    val checkOutEpoch: Long = 0L,
    val status: String = AttendanceStatus.PRESENT,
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
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING,
    val syncError: String = ""
)

@Entity(tableName = "leaves")
data class LeaveEntity(
    @PrimaryKey val leaveId: String,
    val empId: String,
    val staffName: String,
    val startDate: String, // yyyy-MM-dd
    val endDate: String, // yyyy-MM-dd
    val leaveType: String = "CASUAL",
    val reason: String = "",
    val status: String = LeaveStatus.PENDING,
    val approvedBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING,
    val syncError: String = ""
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val auditId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actorRole: String, // OWNER or STAFF
    val actorId: String,
    val actorName: String,
    val action: String,
    val targetId: String = "",
    val details: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val syncError: String = ""
)
