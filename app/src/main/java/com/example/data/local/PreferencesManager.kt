package com.example.data.local

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.i18n.AppLanguage
import com.example.security.SecurityUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore by preferencesDataStore(
    name = "sk_namkeen_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val isOwnerPinConfigured: Boolean = false,
    val ownerPinHash: String = "",
    val ownerPinSalt: String = "",
    val failedPinAttempts: Int = 0,
    val pinLockUntilEpoch: Long = 0L,
    val staffFailedAttempts: Int = 0,
    val staffLockUntilEpoch: Long = 0L,
    val sessionRole: String = "NONE", // NONE, OWNER, STAFF
    val sessionEmpId: String = "",
    val sessionEmpName: String = "",
    val sheetsWebAppUrl: String = "",
    val sheetsApiToken: String = "",
    val autoSyncEnabled: Boolean = true,
    val workplaceName: String = "SK Namkeen Unit",
    val workplaceLat: Double = 0.0,
    val workplaceLng: Double = 0.0,
    val geofenceRadiusMeters: Int = 150,
    val shiftStartTime: String = "09:00",
    val shiftEndTime: String = "18:00",
    val lateGraceMinutes: Int = 15,
    val halfDayMinutes: Int = 270,
    val requireGpsVerification: Boolean = true,
    val requireFaceVerification: Boolean = true,
    val lastSyncEpoch: Long = 0L,
    val lastSyncSuccess: Boolean = false,
    val lastSyncError: String = ""
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val OWNER_PIN_CONFIGURED = booleanPreferencesKey("owner_pin_configured")
        val OWNER_PIN_HASH = stringPreferencesKey("owner_pin_hash")
        val OWNER_PIN_SALT = stringPreferencesKey("owner_pin_salt")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val PIN_LOCK_UNTIL = longPreferencesKey("pin_lock_until")
        val STAFF_FAILED_ATTEMPTS = intPreferencesKey("staff_failed_attempts")
        val STAFF_LOCK_UNTIL = longPreferencesKey("staff_lock_until")
        val SESSION_ROLE = stringPreferencesKey("session_role")
        val SESSION_EMP_ID = stringPreferencesKey("session_emp_id")
        val SESSION_EMP_NAME = stringPreferencesKey("session_emp_name")
        val SHEETS_WEB_APP_URL = stringPreferencesKey("sheets_web_app_url")
        val SHEETS_API_TOKEN = stringPreferencesKey("sheets_api_token")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val WORKPLACE_NAME = stringPreferencesKey("workplace_name")
        val WORKPLACE_LAT = doublePreferencesKey("workplace_lat")
        val WORKPLACE_LNG = doublePreferencesKey("workplace_lng")
        val GEOFENCE_RADIUS = intPreferencesKey("geofence_radius")
        val SHIFT_START = stringPreferencesKey("shift_start")
        val SHIFT_END = stringPreferencesKey("shift_end")
        val LATE_GRACE = intPreferencesKey("late_grace")
        val HALF_DAY_MINS = intPreferencesKey("half_day_mins")
        val REQUIRE_GPS = booleanPreferencesKey("require_gps")
        val REQUIRE_FACE = booleanPreferencesKey("require_face")
        val LAST_SYNC_EPOCH = longPreferencesKey("last_sync_epoch")
        val LAST_SYNC_SUCCESS = booleanPreferencesKey("last_sync_success")
        val LAST_SYNC_ERROR = stringPreferencesKey("last_sync_error")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else emit(emptyPreferences())
        }
        .map { prefs -> mapSettings(prefs) }

    suspend fun getSnapshot(): AppSettings = settingsFlow.first()

    private fun mapSettings(prefs: Preferences): AppSettings {
        val langCode = prefs[Keys.LANGUAGE] ?: AppLanguage.ENGLISH.code
        val lang = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.ENGLISH
        return AppSettings(
            language = lang,
            isOwnerPinConfigured = prefs[Keys.OWNER_PIN_CONFIGURED] ?: false,
            ownerPinHash = prefs[Keys.OWNER_PIN_HASH] ?: "",
            ownerPinSalt = prefs[Keys.OWNER_PIN_SALT] ?: "",
            failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
            pinLockUntilEpoch = prefs[Keys.PIN_LOCK_UNTIL] ?: 0L,
            staffFailedAttempts = prefs[Keys.STAFF_FAILED_ATTEMPTS] ?: 0,
            staffLockUntilEpoch = prefs[Keys.STAFF_LOCK_UNTIL] ?: 0L,
            sessionRole = prefs[Keys.SESSION_ROLE] ?: "NONE",
            sessionEmpId = prefs[Keys.SESSION_EMP_ID] ?: "",
            sessionEmpName = prefs[Keys.SESSION_EMP_NAME] ?: "",
            sheetsWebAppUrl = (prefs[Keys.SHEETS_WEB_APP_URL] ?: "").ifBlank {
                BuildConfig.SK_SHEETS_WEB_APP_URL.trim()
                    .takeIf { !it.equals("UNSET", ignoreCase = true) && SecurityUtils.isValidUrl(it) }
                    ?: ""
            },
            sheetsApiToken = (prefs[Keys.SHEETS_API_TOKEN] ?: "").ifBlank {
                BuildConfig.SK_SHEETS_API_TOKEN.trim()
                    .takeIf { !it.equals("UNSET", ignoreCase = true) }
                    ?: ""
            },
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            workplaceName = prefs[Keys.WORKPLACE_NAME] ?: "SK Namkeen Unit",
            workplaceLat = prefs[Keys.WORKPLACE_LAT] ?: 0.0,
            workplaceLng = prefs[Keys.WORKPLACE_LNG] ?: 0.0,
            geofenceRadiusMeters = prefs[Keys.GEOFENCE_RADIUS] ?: 150,
            shiftStartTime = prefs[Keys.SHIFT_START] ?: "09:00",
            shiftEndTime = prefs[Keys.SHIFT_END] ?: "18:00",
            lateGraceMinutes = prefs[Keys.LATE_GRACE] ?: 15,
            halfDayMinutes = prefs[Keys.HALF_DAY_MINS] ?: 270,
            requireGpsVerification = prefs[Keys.REQUIRE_GPS] ?: true,
            requireFaceVerification = prefs[Keys.REQUIRE_FACE] ?: true,
            lastSyncEpoch = prefs[Keys.LAST_SYNC_EPOCH] ?: 0L,
            lastSyncSuccess = prefs[Keys.LAST_SYNC_SUCCESS] ?: false,
            lastSyncError = prefs[Keys.LAST_SYNC_ERROR] ?: ""
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun saveOwnerPin(hash: String, salt: String) {
        context.dataStore.edit {
            it[Keys.OWNER_PIN_HASH] = hash
            it[Keys.OWNER_PIN_SALT] = salt
            it[Keys.OWNER_PIN_CONFIGURED] = true
            it[Keys.FAILED_PIN_ATTEMPTS] = 0
            it[Keys.PIN_LOCK_UNTIL] = 0L
        }
    }

    suspend fun recordPinFailure(attempts: Int, lockUntilEpoch: Long) {
        context.dataStore.edit {
            it[Keys.FAILED_PIN_ATTEMPTS] = attempts
            it[Keys.PIN_LOCK_UNTIL] = lockUntilEpoch
        }
    }

    suspend fun clearPinFailures() {
        context.dataStore.edit {
            it[Keys.FAILED_PIN_ATTEMPTS] = 0
            it[Keys.PIN_LOCK_UNTIL] = 0L
        }
    }

    suspend fun recordStaffLoginFailure(attempts: Int, lockUntilEpoch: Long) {
        context.dataStore.edit {
            it[Keys.STAFF_FAILED_ATTEMPTS] = attempts
            it[Keys.STAFF_LOCK_UNTIL] = lockUntilEpoch
        }
    }

    suspend fun clearStaffLoginFailures() {
        context.dataStore.edit {
            it[Keys.STAFF_FAILED_ATTEMPTS] = 0
            it[Keys.STAFF_LOCK_UNTIL] = 0L
        }
    }

    suspend fun setSession(role: String, empId: String = "", empName: String = "") {
        context.dataStore.edit {
            it[Keys.SESSION_ROLE] = role
            it[Keys.SESSION_EMP_ID] = empId
            it[Keys.SESSION_EMP_NAME] = empName
        }
    }

    suspend fun updateSheetsConfig(url: String, token: String, autoSync: Boolean) {
        context.dataStore.edit {
            it[Keys.SHEETS_WEB_APP_URL] = url.trim()
            it[Keys.SHEETS_API_TOKEN] = token.trim()
            it[Keys.AUTO_SYNC_ENABLED] = autoSync
        }
    }

    suspend fun updateWorkplaceAndRules(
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
        context.dataStore.edit {
            it[Keys.WORKPLACE_NAME] = workplaceName
            it[Keys.WORKPLACE_LAT] = lat
            it[Keys.WORKPLACE_LNG] = lng
            it[Keys.GEOFENCE_RADIUS] = radiusMeters.coerceIn(25, 5000)
            it[Keys.SHIFT_START] = shiftStart
            it[Keys.SHIFT_END] = shiftEnd
            it[Keys.LATE_GRACE] = graceMinutes.coerceIn(0, 180)
            it[Keys.HALF_DAY_MINS] = halfDayMinutes.coerceIn(60, 480)
            it[Keys.REQUIRE_GPS] = requireGps
            it[Keys.REQUIRE_FACE] = requireFace
        }
    }

    suspend fun updateSyncResult(epoch: Long, success: Boolean, error: String) {
        context.dataStore.edit {
            it[Keys.LAST_SYNC_EPOCH] = epoch
            it[Keys.LAST_SYNC_SUCCESS] = success
            it[Keys.LAST_SYNC_ERROR] = error
        }
    }
}
