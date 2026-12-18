package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StaffDao {
    @Query("SELECT * FROM staff ORDER BY isActive DESC, name ASC")
    fun observeAllStaff(): Flow<List<StaffEntity>>

    @Query("SELECT * FROM staff WHERE isActive = 1 ORDER BY name ASC")
    fun observeActiveStaff(): Flow<List<StaffEntity>>

    @Query("SELECT * FROM staff WHERE empId = :empId LIMIT 1")
    suspend fun getById(empId: String): StaffEntity?

    @Query("SELECT * FROM staff")
    suspend fun getAllOnce(): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE syncStatus != 'SYNCED'")
    suspend fun getUnsynced(): List<StaffEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(staff: StaffEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<StaffEntity>)

    @Query("UPDATE staff SET syncStatus = :status, syncError = :error WHERE empId IN (:ids)")
    suspend fun updateSyncStatus(ids: List<String>, status: String, error: String)
}

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance ORDER BY date DESC, checkInEpoch DESC")
    fun observeAllAttendance(): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE date = :date ORDER BY checkInEpoch DESC")
    fun observeAttendanceByDate(date: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE empId = :empId ORDER BY date DESC")
    fun observeAttendanceForStaff(empId: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE attendanceId = :id LIMIT 1")
    suspend fun getById(id: String): AttendanceEntity?

    @Query("SELECT * FROM attendance")
    suspend fun getAllOnce(): List<AttendanceEntity>

    @Query("SELECT * FROM attendance WHERE syncStatus != 'SYNCED'")
    suspend fun getUnsynced(): List<AttendanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: AttendanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<AttendanceEntity>)

    @Query("UPDATE attendance SET syncStatus = :status, syncError = :error WHERE attendanceId IN (:ids)")
    suspend fun updateSyncStatus(ids: List<String>, status: String, error: String)
}

@Dao
interface LeaveDao {
    @Query("SELECT * FROM leaves ORDER BY createdAt DESC")
    fun observeAllLeaves(): Flow<List<LeaveEntity>>

    @Query("SELECT * FROM leaves WHERE empId = :empId ORDER BY createdAt DESC")
    fun observeLeavesForStaff(empId: String): Flow<List<LeaveEntity>>

    @Query("SELECT * FROM leaves WHERE leaveId = :leaveId LIMIT 1")
    suspend fun getById(leaveId: String): LeaveEntity?

    @Query("SELECT * FROM leaves")
    suspend fun getAllOnce(): List<LeaveEntity>

    @Query("SELECT * FROM leaves WHERE syncStatus != 'SYNCED'")
    suspend fun getUnsynced(): List<LeaveEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(leave: LeaveEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(leaves: List<LeaveEntity>)

    @Query("UPDATE leaves SET syncStatus = :status, syncError = :error WHERE leaveId IN (:ids)")
    suspend fun updateSyncStatus(ids: List<String>, status: String, error: String)
}

@Dao
interface AuditDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 250")
    fun observeRecentLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs WHERE syncStatus != 'SYNCED'")
    suspend fun getUnsynced(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<AuditLogEntity>)

    @Query("UPDATE audit_logs SET syncStatus = :status, syncError = :error WHERE auditId IN (:ids)")
    suspend fun updateSyncStatus(ids: List<String>, status: String, error: String)
}
