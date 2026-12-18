package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: error("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)

    fun observeStaff(userId: String): Flow<List<FirestoreStaffRecord>> =
        userDoc(userId).collection("staff")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FirestoreStaffRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    fun observeAttendance(userId: String): Flow<List<FirestoreAttendanceRecord>> =
        userDoc(userId).collection("attendance")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FirestoreAttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    fun observeLeaves(userId: String): Flow<List<FirestoreLeaveRecord>> =
        userDoc(userId).collection("leaves")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FirestoreLeaveRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    fun observeAuditLogs(userId: String): Flow<List<FirestoreAuditRecord>> =
        userDoc(userId).collection("auditLogs")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    FirestoreAuditRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    fun observeWorkplaceSettings(userId: String): Flow<FirestoreWorkplaceSettings?> =
        userDoc(userId).collection("settings").document("workplace")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(
                        FirestoreWorkplaceSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else {
                    null
                }
            }

    suspend fun upsertUserProfile(
        userId: String,
        email: String,
        displayName: String
    ): Result<Unit> = runFirestoreWrite(OperationType.WRITE, "users/$userId") {
        val uid = requireUserId(userId)
        val docRef = userDoc(uid)
        val profile = FirestoreUserProfile(uid = uid, email = email, displayName = displayName)
        val snap = docRef.get().await()
        if (snap.exists()) {
            docRef.update(profile.toUpdateMap()).await()
        } else {
            docRef.set(profile.toCreateMap()).await()
        }
    }

    suspend fun syncStaff(userId: String, record: FirestoreStaffRecord): Result<Unit> {
        val docId = record.empId.take(32)
        val path = "users/$userId/staff/$docId"
        return runFirestoreWrite(OperationType.WRITE, path) {
            val uid = requireUserId(userId)
            require(docId.isNotBlank()) { "empId must not be blank" }
            val docRef = userDoc(uid).collection("staff").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(record.toUpdateMap()).await()
            } else {
                docRef.set(record.toCreateMap()).await()
            }
        }
    }

    suspend fun syncAttendance(userId: String, record: FirestoreAttendanceRecord): Result<Unit> {
        val docId = record.attendanceId.take(64)
        val path = "users/$userId/attendance/$docId"
        return runFirestoreWrite(OperationType.WRITE, path) {
            val uid = requireUserId(userId)
            require(docId.isNotBlank() && record.empId.isNotBlank()) {
                "attendanceId and empId must not be blank"
            }
            val docRef = userDoc(uid).collection("attendance").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(record.toUpdateMap()).await()
            } else {
                docRef.set(record.toCreateMap()).await()
            }
        }
    }

    suspend fun syncLeave(userId: String, record: FirestoreLeaveRecord): Result<Unit> {
        val docId = record.leaveId.take(64)
        val path = "users/$userId/leaves/$docId"
        return runFirestoreWrite(OperationType.WRITE, path) {
            val uid = requireUserId(userId)
            require(docId.isNotBlank() && record.empId.isNotBlank()) {
                "leaveId and empId must not be blank"
            }
            val docRef = userDoc(uid).collection("leaves").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(record.toUpdateMap()).await()
            } else {
                docRef.set(record.toCreateMap()).await()
            }
        }
    }

    suspend fun appendAudit(userId: String, record: FirestoreAuditRecord): Result<Unit> {
        val docId = record.auditId.take(80)
        val path = "users/$userId/auditLogs/$docId"
        return runFirestoreWrite(OperationType.CREATE, path) {
            val uid = requireUserId(userId)
            require(docId.isNotBlank()) { "auditId must not be blank" }
            val docRef = userDoc(uid).collection("auditLogs").document(docId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(record.toCreateMap()).await()
            }
        }
    }

    suspend fun syncWorkplaceSettings(
        userId: String,
        settings: FirestoreWorkplaceSettings
    ): Result<Unit> {
        val path = "users/$userId/settings/workplace"
        return runFirestoreWrite(OperationType.WRITE, path) {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("settings").document("workplace")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(settings.toUpdateMap()).await()
            } else {
                docRef.set(settings.toCreateMap()).await()
            }
        }
    }

    private suspend inline fun runFirestoreWrite(
        operationType: OperationType,
        path: String,
        crossinline block: suspend () -> Unit
    ): Result<Unit> {
        return try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operationType, path)
            Result.failure(e)
        }
    }
}
