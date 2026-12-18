package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.AttendanceEntity
import com.example.data.local.AttendanceStatus
import com.example.data.local.AuditLogEntity
import com.example.data.local.LeaveEntity
import com.example.data.local.LeaveStatus
import com.example.data.local.PreferencesManager
import com.example.data.local.StaffEntity
import com.example.data.local.SyncStatus
import com.example.data.remote.AttendanceDto
import com.example.data.remote.AuditDto
import com.example.data.remote.FirestoreAttendanceRecord
import com.example.data.remote.FirestoreAuditRecord
import com.example.data.remote.FirestoreLeaveRecord
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.FirestoreStaffRecord
import com.example.data.remote.FirestoreWorkplaceSettings
import com.example.data.remote.LeaveDto
import com.example.data.remote.LocalBackupBundle
import com.example.data.remote.SettingsDto
import com.example.data.remote.SheetsApiFactory
import com.example.data.remote.StaffDto
import com.example.data.remote.SyncPullRequest
import com.example.data.remote.SyncPushRequest
import com.example.data.remote.toFirestoreRecord
import com.example.data.remote.toFirestoreWorkplaceSettings
import com.example.reports.ReportGenerator
import com.example.security.SecurityUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

sealed class SyncOutcome {
    data class Success(val pushedCount: Int, val message: String) : SyncOutcome()
    data class Error(val reason: String) : SyncOutcome()
    data object NotConfigured : SyncOutcome()
}

class AttendanceRepository(
    private val db: AppDatabase,
    private val prefs: PreferencesManager
) {
    private val syncMutex = Mutex()
    private val staffDao = db.staffDao()
    private val attendanceDao = db.attendanceDao()
    private val leaveDao = db.leaveDao()
    private val auditDao = db.auditDao()

    val settingsFlow: Flow<AppSettings> = prefs.settingsFlow
    val allStaffFlow: Flow<List<StaffEntity>> = staffDao.observeAllStaff()
    val activeStaffFlow: Flow<List<StaffEntity>> = staffDao.observeActiveStaff()
    val allAttendanceFlow: Flow<List<AttendanceEntity>> = attendanceDao.observeAllAttendance()
    val allLeavesFlow: Flow<List<LeaveEntity>> = leaveDao.observeAllLeaves()
    val recentAuditFlow: Flow<List<AuditLogEntity>> = auditDao.observeRecentLogs()

    val pendingSyncCountFlow: Flow<Int> = combine(
        allStaffFlow,
        allAttendanceFlow,
        allLeavesFlow,
        recentAuditFlow
    ) { staff, att, leaves, audit ->
        staff.count { it.syncStatus != SyncStatus.SYNCED } +
            att.count { it.syncStatus != SyncStatus.SYNCED } +
            leaves.count { it.syncStatus != SyncStatus.SYNCED } +
            audit.count { it.syncStatus != SyncStatus.SYNCED }
    }

    suspend fun getStaffById(empId: String): StaffEntity? = staffDao.getById(empId)

    suspend fun getAllStaffOnce(): List<StaffEntity> = staffDao.getAllOnce()

    suspend fun getAttendanceById(attendanceId: String): AttendanceEntity? =
        attendanceDao.getById(attendanceId)

    suspend fun saveStaff(
        staff: StaffEntity,
        actorRole: String,
        actorId: String,
        actorName: String,
        actionLabel: String
    ) {
        val now = System.currentTimeMillis()
        val sanitized = staff.copy(
            empId = SecurityUtils.sanitizeInput(staff.empId, 32).uppercase(),
            name = SecurityUtils.sanitizeInput(staff.name, 80),
            phone = SecurityUtils.sanitizeInput(staff.phone, 20),
            department = SecurityUtils.sanitizeInput(staff.department, 60),
            designation = SecurityUtils.sanitizeInput(staff.designation, 60),
            aadhaarLast4 = SecurityUtils.sanitizeInput(staff.aadhaarLast4, 4),
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
            syncError = ""
        )
        staffDao.upsert(sanitized)
        logAudit(
            actorRole = actorRole,
            actorId = actorId,
            actorName = actorName,
            action = actionLabel,
            targetId = sanitized.empId,
            details = "${sanitized.name} (${sanitized.department}) Active=${sanitized.isActive} Face=${sanitized.faceRegistered}"
        )
    }

    suspend fun saveAttendance(
        record: AttendanceEntity,
        actorRole: String,
        actorId: String,
        actorName: String,
        actionLabel: String
    ) {
        val sanitized = record.copy(
            notes = SecurityUtils.sanitizeInput(record.notes, 200),
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING,
            syncError = ""
        )
        attendanceDao.upsert(sanitized)
        logAudit(
            actorRole = actorRole,
            actorId = actorId,
            actorName = actorName,
            action = actionLabel,
            targetId = sanitized.attendanceId,
            details = "Date=${sanitized.date} Status=${sanitized.status} In=${sanitized.checkInTime} Out=${sanitized.checkOutTime} GPS=${sanitized.gpsVerified} Face=${sanitized.faceVerified}"
        )
    }

    suspend fun submitLeave(
        empId: String,
        staffName: String,
        startDate: String,
        endDate: String,
        leaveType: String,
        reason: String
    ) {
        val now = System.currentTimeMillis()
        val id = "LV-${empId}-${now}"
        val entity = LeaveEntity(
            leaveId = id,
            empId = empId,
            staffName = SecurityUtils.sanitizeInput(staffName, 80),
            startDate = startDate,
            endDate = endDate,
            leaveType = leaveType,
            reason = SecurityUtils.sanitizeInput(reason, 200),
            status = LeaveStatus.PENDING,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING
        )
        leaveDao.upsert(entity)
        logAudit(
            actorRole = "STAFF",
            actorId = empId,
            actorName = staffName,
            action = "LEAVE_REQUEST",
            targetId = id,
            details = "$leaveType from $startDate to $endDate"
        )
    }

    suspend fun updateLeaveStatus(
        leaveId: String,
        newStatus: String,
        ownerName: String
    ) {
        val existing = leaveDao.getById(leaveId) ?: return
        val updated = existing.copy(
            status = newStatus,
            approvedBy = ownerName,
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING,
            syncError = ""
        )
        leaveDao.upsert(updated)

        // When approved, mark ON_LEAVE attendance for each date in range if not already recorded
        if (newStatus == LeaveStatus.APPROVED) {
            val dates = ReportGenerator.expandDateRange(existing.startDate, existing.endDate)
            dates.forEach { leaveDate ->
                val attId = "${existing.empId}_$leaveDate"
                if (attendanceDao.getById(attId) == null) {
                    attendanceDao.upsert(
                        AttendanceEntity(
                            attendanceId = attId,
                            empId = existing.empId,
                            staffName = existing.staffName,
                            date = leaveDate,
                            status = AttendanceStatus.ON_LEAVE,
                            notes = "Approved ${existing.leaveType} Leave",
                            updatedAt = System.currentTimeMillis(),
                            syncStatus = SyncStatus.PENDING
                        )
                    )
                }
            }
        }

        logAudit(
            actorRole = "OWNER",
            actorId = "OWNER",
            actorName = ownerName,
            action = "LEAVE_$newStatus",
            targetId = leaveId,
            details = "${existing.staffName} (${existing.startDate} to ${existing.endDate})"
        )
    }

    suspend fun logAudit(
        actorRole: String,
        actorId: String,
        actorName: String,
        action: String,
        targetId: String = "",
        details: String = ""
    ) {
        val log = AuditLogEntity(
            auditId = "AUD-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}",
            timestamp = System.currentTimeMillis(),
            actorRole = actorRole,
            actorId = actorId,
            actorName = SecurityUtils.sanitizeInput(actorName, 80),
            action = action,
            targetId = targetId,
            details = SecurityUtils.sanitizeInput(details, 300),
            syncStatus = SyncStatus.PENDING
        )
        auditDao.insert(log)
    }

    /**
     * Pushes all unsynced local records to Google Apps Script.
     * Marks records SYNCED ONLY when server explicitly returns ok=true.
     */
    suspend fun pushPendingToSheets(includeSettings: Boolean = false): SyncOutcome =
        syncMutex.withLock {
            val settings = prefs.getSnapshot()
            if (!SecurityUtils.isValidUrl(settings.sheetsWebAppUrl) || settings.sheetsApiToken.isBlank()) {
                return@withLock SyncOutcome.NotConfigured
            }

            val pendingStaff = staffDao.getUnsynced()
            val pendingAttendance = attendanceDao.getUnsynced()
            val pendingLeaves = leaveDao.getUnsynced()
            val pendingAudit = auditDao.getUnsynced()

            if (!includeSettings &&
                pendingStaff.isEmpty() &&
                pendingAttendance.isEmpty() &&
                pendingLeaves.isEmpty() &&
                pendingAudit.isEmpty()
            ) {
                return@withLock SyncOutcome.Success(0, "All records already synced")
            }

            val request = SyncPushRequest(
                action = "push",
                token = settings.sheetsApiToken,
                staff = pendingStaff.map { it.toSafeDto() },
                attendance = pendingAttendance.map { it.toDto() },
                leaves = pendingLeaves.map { it.toDto() },
                audit = pendingAudit.map { it.toDto() },
                settings = if (includeSettings) settings.toDto() else null
            )

            return@withLock try {
                val response = SheetsApiFactory.service.pushSync(settings.sheetsWebAppUrl, request)
                val now = System.currentTimeMillis()
                if (response.ok) {
                    if (pendingStaff.isNotEmpty()) {
                        staffDao.updateSyncStatus(pendingStaff.map { it.empId }, SyncStatus.SYNCED, "")
                    }
                    if (pendingAttendance.isNotEmpty()) {
                        attendanceDao.updateSyncStatus(
                            pendingAttendance.map { it.attendanceId },
                            SyncStatus.SYNCED,
                            ""
                        )
                    }
                    if (pendingLeaves.isNotEmpty()) {
                        leaveDao.updateSyncStatus(pendingLeaves.map { it.leaveId }, SyncStatus.SYNCED, "")
                    }
                    if (pendingAudit.isNotEmpty()) {
                        auditDao.updateSyncStatus(pendingAudit.map { it.auditId }, SyncStatus.SYNCED, "")
                    }
                    val totalPushed = pendingStaff.size + pendingAttendance.size + pendingLeaves.size + pendingAudit.size
                    prefs.updateSyncResult(now, true, "")
                    SyncOutcome.Success(totalPushed, response.message.ifBlank { "Synced" })
                } else {
                    val errMsg = response.error.ifBlank { response.message.ifBlank { "Server rejected sync" } }
                    markFailed(pendingStaff, pendingAttendance, pendingLeaves, pendingAudit, errMsg)
                    prefs.updateSyncResult(now, false, errMsg)
                    SyncOutcome.Error(errMsg)
                }
            } catch (e: Exception) {
                val now = System.currentTimeMillis()
                val errMsg = e.localizedMessage ?: "Network error"
                markFailed(pendingStaff, pendingAttendance, pendingLeaves, pendingAudit, errMsg)
                prefs.updateSyncResult(now, false, errMsg)
                SyncOutcome.Error(errMsg)
            }
        }

    /**
     * Pulls remote records from Google Sheets and merges safely without
     * overwriting local records that still have PENDING changes.
     */
    suspend fun pullFromSheets(): SyncOutcome = syncMutex.withLock {
        val settings = prefs.getSnapshot()
        if (!SecurityUtils.isValidUrl(settings.sheetsWebAppUrl) || settings.sheetsApiToken.isBlank()) {
            return@withLock SyncOutcome.NotConfigured
        }

        return@withLock try {
            val response = SheetsApiFactory.service.pullSync(
                settings.sheetsWebAppUrl,
                SyncPullRequest(action = "pull", token = settings.sheetsApiToken)
            )
            val now = System.currentTimeMillis()
            if (!response.ok) {
                val errMsg = response.error.ifBlank { "Pull rejected by server" }
                prefs.updateSyncResult(now, false, errMsg)
                return@withLock SyncOutcome.Error(errMsg)
            }

            // Merge Staff while preserving local-only biometric/Aadhaar/photo fields & unsynced edits
            response.staff.forEach { dto ->
                if (dto.empId.isBlank()) return@forEach
                val local = staffDao.getById(dto.empId)
                if (local == null) {
                    staffDao.upsert(dto.toEntity())
                } else if (local.syncStatus == SyncStatus.SYNCED && dto.updatedAt >= local.updatedAt) {
                    staffDao.upsert(
                        dto.toEntity().copy(
                            facePhotoPath = local.facePhotoPath,
                            faceSignature = local.faceSignature,
                            aadhaarLast4 = local.aadhaarLast4,
                            passwordHash = local.passwordHash,
                            passwordSalt = local.passwordSalt,
                            faceRegistered = local.faceRegistered || dto.faceRegistered
                        )
                    )
                }
            }

            // Merge Attendance while protecting unsynced local check-ins/check-outs
            response.attendance.forEach { dto ->
                if (dto.attendanceId.isBlank() || dto.empId.isBlank()) return@forEach
                val local = attendanceDao.getById(dto.attendanceId)
                if (local == null || (local.syncStatus == SyncStatus.SYNCED && dto.updatedAt >= local.updatedAt)) {
                    attendanceDao.upsert(dto.toEntity())
                }
            }

            // Merge Leaves
            response.leaves.forEach { dto ->
                if (dto.leaveId.isBlank() || dto.empId.isBlank()) return@forEach
                val local = leaveDao.getById(dto.leaveId)
                if (local == null || (local.syncStatus == SyncStatus.SYNCED && dto.updatedAt >= local.updatedAt)) {
                    leaveDao.upsert(dto.toEntity())
                }
            }

            // Merge Audit logs (append-only by auditId)
            if (response.audit.isNotEmpty()) {
                auditDao.insertAll(response.audit.filter { it.auditId.isNotBlank() }.map { it.toEntity() })
            }

            // Update Settings if present
            response.settings?.let { remote ->
                prefs.updateWorkplaceAndRules(
                    workplaceName = SecurityUtils.sanitizeInput(remote.workplaceName, 80).ifBlank { "SK Namkeen Unit" },
                    lat = remote.workplaceLat.coerceIn(-90.0, 90.0),
                    lng = remote.workplaceLng.coerceIn(-180.0, 180.0),
                    radiusMeters = remote.geofenceRadiusMeters.coerceIn(25, 5000),
                    shiftStart = remote.shiftStartTime,
                    shiftEnd = remote.shiftEndTime,
                    graceMinutes = remote.lateGraceMinutes.coerceIn(0, 180),
                    halfDayMinutes = remote.halfDayMinutes.coerceIn(60, 480),
                    requireGps = remote.requireGpsVerification,
                    requireFace = remote.requireFaceVerification
                )
            }

            prefs.updateSyncResult(now, true, "")
            SyncOutcome.Success(
                response.staff.size + response.attendance.size + response.leaves.size,
                "Pulled latest data from Google Sheets"
            )
        } catch (e: Exception) {
            val now = System.currentTimeMillis()
            val errMsg = e.localizedMessage ?: "Network error while pulling"
            prefs.updateSyncResult(now, false, errMsg)
            SyncOutcome.Error(errMsg)
        }
    }

    private suspend fun markFailed(
        staff: List<StaffEntity>,
        attendance: List<AttendanceEntity>,
        leaves: List<LeaveEntity>,
        audit: List<AuditLogEntity>,
        errMsg: String
    ) {
        if (staff.isNotEmpty()) staffDao.updateSyncStatus(staff.map { it.empId }, SyncStatus.FAILED, errMsg)
        if (attendance.isNotEmpty()) attendanceDao.updateSyncStatus(attendance.map { it.attendanceId }, SyncStatus.FAILED, errMsg)
        if (leaves.isNotEmpty()) leaveDao.updateSyncStatus(leaves.map { it.leaveId }, SyncStatus.FAILED, errMsg)
        if (audit.isNotEmpty()) auditDao.updateSyncStatus(audit.map { it.auditId }, SyncStatus.FAILED, errMsg)
    }

    suspend fun exportLocalBackupJson(): String {
        val adapter = SheetsApiFactory.moshi.adapter(LocalBackupBundle::class.java)
        val bundle = LocalBackupBundle(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            staff = staffDao.getAllOnce().map { it.toSafeDto() },
            attendance = attendanceDao.getAllOnce().map { it.toDto() },
            leaves = leaveDao.getAllOnce().map { it.toDto() },
            audit = auditDao.getAllOnce().map { it.toDto() },
            settings = prefs.getSnapshot().toDto()
        )
        return adapter.toJson(bundle)
    }

    suspend fun restoreLocalBackupJson(json: String): Result<Int> {
        return try {
            if (json.isBlank() || json.length > 5_000_000) {
                return Result.failure(IllegalArgumentException("Backup file is empty or exceeds safe size limit"))
            }
            val adapter = SheetsApiFactory.moshi.adapter(LocalBackupBundle::class.java)
            val bundle = adapter.fromJson(json) ?: return Result.failure(IllegalArgumentException("Invalid backup file"))
            val validStaff = bundle.staff.filter { it.empId.isNotBlank() }
            val validAttendance = bundle.attendance.filter { it.attendanceId.isNotBlank() && it.empId.isNotBlank() }
            val validLeaves = bundle.leaves.filter { it.leaveId.isNotBlank() && it.empId.isNotBlank() }
            val validAudit = bundle.audit.filter { it.auditId.isNotBlank() }

            validStaff.forEach { dto ->
                val existing = staffDao.getById(dto.empId)
                staffDao.upsert(
                    dto.toEntity().copy(
                        facePhotoPath = existing?.facePhotoPath ?: "",
                        faceSignature = existing?.faceSignature ?: "",
                        aadhaarLast4 = existing?.aadhaarLast4 ?: "",
                        passwordHash = existing?.passwordHash ?: "",
                        passwordSalt = existing?.passwordSalt ?: "",
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
            validAttendance.forEach { dto ->
                attendanceDao.upsert(dto.toEntity().copy(syncStatus = SyncStatus.PENDING))
            }
            validLeaves.forEach { dto ->
                leaveDao.upsert(dto.toEntity().copy(syncStatus = SyncStatus.PENDING))
            }
            if (validAudit.isNotEmpty()) {
                auditDao.insertAll(validAudit.map { it.toEntity().copy(syncStatus = SyncStatus.PENDING) })
            }
            bundle.settings?.let { s ->
                prefs.updateWorkplaceAndRules(
                    workplaceName = SecurityUtils.sanitizeInput(s.workplaceName, 80).ifBlank { "SK Namkeen Unit" },
                    lat = s.workplaceLat.coerceIn(-90.0, 90.0),
                    lng = s.workplaceLng.coerceIn(-180.0, 180.0),
                    radiusMeters = s.geofenceRadiusMeters.coerceIn(25, 5000),
                    shiftStart = s.shiftStartTime,
                    shiftEnd = s.shiftEndTime,
                    graceMinutes = s.lateGraceMinutes.coerceIn(0, 180),
                    halfDayMinutes = s.halfDayMinutes.coerceIn(60, 480),
                    requireGps = s.requireGpsVerification,
                    requireFace = s.requireFaceVerification
                )
            }
            val count = validStaff.size + validAttendance.size + validLeaves.size
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun mergeStaffFromFirestore(remoteList: List<com.example.data.remote.FirestoreStaffRecord>) {
        if (remoteList.isEmpty()) return
        remoteList.forEach { remote ->
            val cleanId = SecurityUtils.sanitizeInput(remote.empId.ifBlank { remote.id }, 32).uppercase()
            if (cleanId.isBlank()) return@forEach
            val local = staffDao.getById(cleanId)
            val remoteUpdatedMs = remote.updatedAt?.toDate()?.time ?: 0L
            if (local == null || (local.syncStatus == SyncStatus.SYNCED && remoteUpdatedMs >= local.updatedAt)) {
                staffDao.upsert(remote.copy(empId = cleanId).toLocalEntity(local))
            }
        }
    }

    suspend fun mergeAttendanceFromFirestore(remoteList: List<com.example.data.remote.FirestoreAttendanceRecord>) {
        if (remoteList.isEmpty()) return
        remoteList.forEach { remote ->
            val cleanId = SecurityUtils.sanitizeInput(remote.attendanceId.ifBlank { remote.id }, 64)
            if (cleanId.isBlank() || remote.empId.isBlank()) return@forEach
            val local = attendanceDao.getById(cleanId)
            val remoteUpdatedMs = remote.updatedAt?.toDate()?.time ?: 0L
            if (local == null || (local.syncStatus == SyncStatus.SYNCED && remoteUpdatedMs >= local.updatedAt)) {
                attendanceDao.upsert(remote.copy(attendanceId = cleanId).toLocalEntity())
            }
        }
    }

    suspend fun mergeLeavesFromFirestore(remoteList: List<com.example.data.remote.FirestoreLeaveRecord>) {
        if (remoteList.isEmpty()) return
        remoteList.forEach { remote ->
            val cleanId = SecurityUtils.sanitizeInput(remote.leaveId.ifBlank { remote.id }, 64)
            if (cleanId.isBlank() || remote.empId.isBlank()) return@forEach
            val local = leaveDao.getById(cleanId)
            val remoteUpdatedMs = remote.updatedAt?.toDate()?.time ?: 0L
            if (local == null || (local.syncStatus == SyncStatus.SYNCED && remoteUpdatedMs >= local.updatedAt)) {
                leaveDao.upsert(remote.copy(leaveId = cleanId).toLocalEntity())
            }
        }
    }

    suspend fun mergeAuditFromFirestore(remoteList: List<com.example.data.remote.FirestoreAuditRecord>) {
        if (remoteList.isEmpty()) return
        val entities = remoteList.mapNotNull { remote ->
            val cleanId = SecurityUtils.sanitizeInput(remote.auditId.ifBlank { remote.id }, 80)
            if (cleanId.isBlank()) null else remote.copy(auditId = cleanId).toLocalEntity()
        }
        if (entities.isNotEmpty()) {
            auditDao.insertAll(entities)
        }
    }

    suspend fun mergeWorkplaceSettingsFromFirestore(remote: com.example.data.remote.FirestoreWorkplaceSettings) {
        prefs.updateWorkplaceAndRules(
            workplaceName = SecurityUtils.sanitizeInput(remote.workplaceName, 80).ifBlank { "SK Namkeen Unit" },
            lat = remote.workplaceLat.coerceIn(-90.0, 90.0),
            lng = remote.workplaceLng.coerceIn(-180.0, 180.0),
            radiusMeters = remote.geofenceRadiusMeters.toInt().coerceIn(25, 5000),
            shiftStart = remote.shiftStartTime.ifBlank { "09:00" },
            shiftEnd = remote.shiftEndTime.ifBlank { "18:00" },
            graceMinutes = remote.lateGraceMinutes.toInt().coerceIn(0, 180),
            halfDayMinutes = remote.halfDayMinutes.toInt().coerceIn(60, 480),
            requireGps = remote.requireGpsVerification,
            requireFace = remote.requireFaceVerification
        )
    }

    suspend fun syncPendingToFirestore(
        firestoreRepo: com.example.data.remote.FirestoreRepository,
        userId: String,
        includeSettings: Boolean = false
    ): Result<Int> {
        var pushed = 0
        var firstFailure: Throwable? = null

        val staffList = staffDao.getUnsynced()
        val attList = attendanceDao.getUnsynced()
        val leaveList = leaveDao.getUnsynced()
        val auditList = auditDao.getUnsynced()

        val syncedStaffIds = mutableListOf<String>()
        staffList.forEach { entity ->
            if (entity.empId.isNotBlank()) {
                val res = firestoreRepo.syncStaff(userId, entity.toFirestoreRecord())
                if (res.isSuccess) {
                    syncedStaffIds += entity.empId
                    pushed++
                } else if (firstFailure == null) {
                    firstFailure = res.exceptionOrNull()
                }
            }
        }

        val syncedAttIds = mutableListOf<String>()
        attList.forEach { entity ->
            if (entity.attendanceId.isNotBlank() && entity.empId.isNotBlank()) {
                val res = firestoreRepo.syncAttendance(userId, entity.toFirestoreRecord())
                if (res.isSuccess) {
                    syncedAttIds += entity.attendanceId
                    pushed++
                } else if (firstFailure == null) {
                    firstFailure = res.exceptionOrNull()
                }
            }
        }

        val syncedLeaveIds = mutableListOf<String>()
        leaveList.forEach { entity ->
            if (entity.leaveId.isNotBlank() && entity.empId.isNotBlank()) {
                val res = firestoreRepo.syncLeave(userId, entity.toFirestoreRecord())
                if (res.isSuccess) {
                    syncedLeaveIds += entity.leaveId
                    pushed++
                } else if (firstFailure == null) {
                    firstFailure = res.exceptionOrNull()
                }
            }
        }

        val syncedAuditIds = mutableListOf<String>()
        auditList.forEach { entity ->
            if (entity.auditId.isNotBlank()) {
                val res = firestoreRepo.appendAudit(userId, entity.toFirestoreRecord())
                if (res.isSuccess) {
                    syncedAuditIds += entity.auditId
                    pushed++
                } else if (firstFailure == null) {
                    firstFailure = res.exceptionOrNull()
                }
            }
        }

        val settings = prefs.getSnapshot()
        if (includeSettings) {
            val res = firestoreRepo.syncWorkplaceSettings(userId, settings.toFirestoreWorkplaceSettings())
            if (res.isSuccess) pushed++ else if (firstFailure == null) firstFailure = res.exceptionOrNull()
        }

        // Only mark local rows SYNCED here if Google Sheets is not configured;
        // otherwise Google Sheets sync still needs to push those pending rows.
        val sheetsConfigured = SecurityUtils.isValidUrl(settings.sheetsWebAppUrl) &&
            settings.sheetsApiToken.isNotBlank()
        if (!sheetsConfigured) {
            if (syncedStaffIds.isNotEmpty()) staffDao.updateSyncStatus(syncedStaffIds, SyncStatus.SYNCED, "")
            if (syncedAttIds.isNotEmpty()) attendanceDao.updateSyncStatus(syncedAttIds, SyncStatus.SYNCED, "")
            if (syncedLeaveIds.isNotEmpty()) leaveDao.updateSyncStatus(syncedLeaveIds, SyncStatus.SYNCED, "")
            if (syncedAuditIds.isNotEmpty()) auditDao.updateSyncStatus(syncedAuditIds, SyncStatus.SYNCED, "")
            val now = System.currentTimeMillis()
            if (firstFailure == null) {
                prefs.updateSyncResult(now, true, "")
            } else {
                prefs.updateSyncResult(now, false, firstFailure?.localizedMessage ?: "Cloud sync error")
            }
        }

        return firstFailure?.let { Result.failure(it) } ?: Result.success(pushed)
    }
}

private fun StaffEntity.toSafeDto(): StaffDto = StaffDto(
    empId = empId,
    name = SecurityUtils.sanitizeSpreadsheetCell(name),
    phone = SecurityUtils.sanitizeSpreadsheetCell(phone),
    department = SecurityUtils.sanitizeSpreadsheetCell(department),
    designation = SecurityUtils.sanitizeSpreadsheetCell(designation),
    dailyWage = dailyWage,
    monthlySalary = monthlySalary,
    shiftStart = shiftStart,
    shiftEnd = shiftEnd,
    shiftType = shiftType,
    otHourlyRate = otHourlyRate,
    faceRegistered = faceRegistered,
    isActive = isActive,
    updatedAt = updatedAt
)

private fun StaffDto.toEntity(): StaffEntity = StaffEntity(
    empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
    name = SecurityUtils.sanitizeInput(name, 80),
    phone = SecurityUtils.sanitizeInput(phone, 20),
    department = SecurityUtils.sanitizeInput(department, 60),
    designation = SecurityUtils.sanitizeInput(designation, 60),
    dailyWage = dailyWage.coerceAtLeast(0.0),
    monthlySalary = monthlySalary.coerceAtLeast(0.0),
    shiftStart = SecurityUtils.sanitizeInput(shiftStart, 10),
    shiftEnd = SecurityUtils.sanitizeInput(shiftEnd, 10),
    shiftType = if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
    otHourlyRate = otHourlyRate.coerceAtLeast(0.0),
    faceRegistered = faceRegistered,
    isActive = isActive,
    updatedAt = updatedAt,
    syncStatus = SyncStatus.SYNCED
)

private fun AttendanceEntity.toDto(): AttendanceDto = AttendanceDto(
    attendanceId = attendanceId,
    empId = empId,
    staffName = SecurityUtils.sanitizeSpreadsheetCell(staffName),
    date = date,
    checkInTime = checkInTime,
    checkOutTime = checkOutTime,
    checkInEpoch = checkInEpoch,
    checkOutEpoch = checkOutEpoch,
    status = status,
    isLate = isLate,
    lateMinutes = lateMinutes,
    isEarlyExit = isEarlyExit,
    earlyExitMinutes = earlyExitMinutes,
    workedMinutes = workedMinutes,
    overtimeMinutes = overtimeMinutes,
    shiftType = shiftType,
    gpsVerified = gpsVerified,
    checkInLat = checkInLat,
    checkInLng = checkInLng,
    checkInDistanceMeters = checkInDistanceMeters,
    checkOutLat = checkOutLat,
    checkOutLng = checkOutLng,
    checkOutDistanceMeters = checkOutDistanceMeters,
    faceVerified = faceVerified,
    notes = SecurityUtils.sanitizeSpreadsheetCell(notes),
    updatedAt = updatedAt
)

private fun AttendanceDto.toEntity(): AttendanceEntity = AttendanceEntity(
    attendanceId = SecurityUtils.sanitizeInput(attendanceId, 64),
    empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
    staffName = SecurityUtils.sanitizeInput(staffName, 80),
    date = SecurityUtils.sanitizeInput(date, 16),
    checkInTime = SecurityUtils.sanitizeInput(checkInTime, 16),
    checkOutTime = SecurityUtils.sanitizeInput(checkOutTime, 16),
    checkInEpoch = checkInEpoch,
    checkOutEpoch = checkOutEpoch,
    status = SecurityUtils.sanitizeInput(status, 24),
    isLate = isLate,
    lateMinutes = lateMinutes.coerceAtLeast(0),
    isEarlyExit = isEarlyExit,
    earlyExitMinutes = earlyExitMinutes.coerceAtLeast(0),
    workedMinutes = workedMinutes.coerceAtLeast(0),
    overtimeMinutes = overtimeMinutes.coerceIn(0, 720),
    shiftType = if (shiftType.equals("NIGHT", ignoreCase = true)) "NIGHT" else "DAY",
    gpsVerified = gpsVerified,
    checkInLat = checkInLat,
    checkInLng = checkInLng,
    checkInDistanceMeters = checkInDistanceMeters,
    checkOutLat = checkOutLat,
    checkOutLng = checkOutLng,
    checkOutDistanceMeters = checkOutDistanceMeters,
    faceVerified = faceVerified,
    notes = SecurityUtils.sanitizeInput(notes, 300),
    updatedAt = updatedAt,
    syncStatus = SyncStatus.SYNCED
)

private fun LeaveEntity.toDto(): LeaveDto = LeaveDto(
    leaveId = leaveId,
    empId = empId,
    staffName = SecurityUtils.sanitizeSpreadsheetCell(staffName),
    startDate = startDate,
    endDate = endDate,
    leaveType = leaveType,
    reason = SecurityUtils.sanitizeSpreadsheetCell(reason),
    status = status,
    approvedBy = SecurityUtils.sanitizeSpreadsheetCell(approvedBy),
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun LeaveDto.toEntity(): LeaveEntity = LeaveEntity(
    leaveId = SecurityUtils.sanitizeInput(leaveId, 64),
    empId = SecurityUtils.sanitizeInput(empId, 32).uppercase(),
    staffName = SecurityUtils.sanitizeInput(staffName, 80),
    startDate = SecurityUtils.sanitizeInput(startDate, 16),
    endDate = SecurityUtils.sanitizeInput(endDate, 16),
    leaveType = SecurityUtils.sanitizeInput(leaveType, 24),
    reason = SecurityUtils.sanitizeInput(reason, 300),
    status = SecurityUtils.sanitizeInput(status, 24),
    approvedBy = SecurityUtils.sanitizeInput(approvedBy, 80),
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = SyncStatus.SYNCED
)

private fun AuditLogEntity.toDto(): AuditDto = AuditDto(
    auditId = auditId,
    timestamp = timestamp,
    actorRole = actorRole,
    actorId = actorId,
    actorName = SecurityUtils.sanitizeSpreadsheetCell(actorName),
    action = action,
    targetId = targetId,
    details = SecurityUtils.sanitizeSpreadsheetCell(details)
)

private fun AuditDto.toEntity(): AuditLogEntity = AuditLogEntity(
    auditId = auditId,
    timestamp = timestamp,
    actorRole = actorRole,
    actorId = actorId,
    actorName = actorName,
    action = action,
    targetId = targetId,
    details = details,
    syncStatus = SyncStatus.SYNCED
)

private fun AppSettings.toDto(): SettingsDto = SettingsDto(
    workplaceName = SecurityUtils.sanitizeSpreadsheetCell(workplaceName),
    workplaceLat = workplaceLat,
    workplaceLng = workplaceLng,
    geofenceRadiusMeters = geofenceRadiusMeters,
    shiftStartTime = shiftStartTime,
    shiftEndTime = shiftEndTime,
    lateGraceMinutes = lateGraceMinutes,
    halfDayMinutes = halfDayMinutes,
    requireGpsVerification = requireGpsVerification,
    requireFaceVerification = requireFaceVerification,
    updatedAt = System.currentTimeMillis()
)
