package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.local.AppSettings
import com.example.hardware.GpsReading
import com.example.i18n.AppStrings
import com.example.reports.ReportGenerator
import com.example.security.SecurityUtils
import com.example.ui.components.SkCard
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun OwnerSettingsScreen(
    settings: AppSettings,
    strings: AppStrings,
    syncInProgress: Boolean,
    userEmail: String = "",
    onSignOutGoogle: () -> Unit = {},
    onSaveSheets: (url: String, token: String, autoSync: Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onPullFromSheets: () -> Unit,
    onCaptureCurrentGps: suspend () -> GpsReading?,
    onSaveWorkplaceRules: (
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
    ) -> Unit,
    onChangeOwnerPin: (current: String, newPin: String, confirm: String) -> Unit,
    onExportBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var webAppUrl by remember(settings.sheetsWebAppUrl) { mutableStateOf(settings.sheetsWebAppUrl) }
    var apiToken by remember(settings.sheetsApiToken) { mutableStateOf(settings.sheetsApiToken) }
    var autoSync by remember(settings.autoSyncEnabled) { mutableStateOf(settings.autoSyncEnabled) }

    var workplaceName by remember(settings.workplaceName) { mutableStateOf(settings.workplaceName) }
    var latText by remember(settings.workplaceLat) { mutableStateOf(settings.workplaceLat.toString()) }
    var lngText by remember(settings.workplaceLng) { mutableStateOf(settings.workplaceLng.toString()) }
    var radiusSlider by remember(settings.geofenceRadiusMeters) {
        mutableFloatStateOf(settings.geofenceRadiusMeters.toFloat())
    }
    var shiftStart by remember(settings.shiftStartTime) { mutableStateOf(settings.shiftStartTime) }
    var shiftEnd by remember(settings.shiftEndTime) { mutableStateOf(settings.shiftEndTime) }
    var graceMins by remember(settings.lateGraceMinutes) { mutableStateOf(settings.lateGraceMinutes.toString()) }
    var halfDayMins by remember(settings.halfDayMinutes) { mutableStateOf(settings.halfDayMinutes.toString()) }
    var requireGps by remember(settings.requireGpsVerification) { mutableStateOf(settings.requireGpsVerification) }
    var requireFace by remember(settings.requireFaceVerification) { mutableStateOf(settings.requireFaceVerification) }

    var showAppsScriptDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var gpsStatusNote by remember { mutableStateOf("") }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            scope.launch {
                val gps = onCaptureCurrentGps()
                if (gps != null) {
                    latText = String.format(Locale.US, "%.6f", gps.latitude)
                    lngText = String.format(Locale.US, "%.6f", gps.longitude)
                    gpsStatusNote = "Captured (${gps.accuracyMeters.roundToInt()}m accuracy)"
                } else {
                    gpsStatusNote = strings.gpsUnavailable
                }
            }
        } else {
            gpsStatusNote = "Location permission denied"
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            scope.launch {
                val json = onExportBackupJson()
                context.contentResolver.openOutputStream(it)?.use { os ->
                    os.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            val json = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
            if (!json.isNullOrBlank()) {
                onRestoreBackupJson(json)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Firebase Cloud Account
        item {
            SkCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Firebase Cloud Sync",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (userEmail.isNotBlank()) {
                            "Signed in as $userEmail"
                        } else {
                            "Google Cloud Account Connected"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onSyncNow,
                            enabled = !syncInProgress,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.syncNow)
                        }
                        OutlinedButton(
                            onClick = onSignOutGoogle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("google_sign_out_button")
                        ) {
                            Text("Switch Google")
                        }
                    }
                }
            }
        }

        // 1. Google Sheets Backend Configuration
        item {
            SkCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.googleSheetsConfig,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val urlTrimmed = webAppUrl.trim()
                    val showUrlError = urlTrimmed.isNotBlank() && !SecurityUtils.isValidUrl(urlTrimmed)
                    OutlinedTextField(
                        value = webAppUrl,
                        onValueChange = { webAppUrl = it },
                        label = { Text(strings.webAppUrl) },
                        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                        isError = showUrlError,
                        supportingText = if (showUrlError) {
                            { Text("Enter a valid https:// Apps Script Web App URL") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheets_url_input")
                    )
                    OutlinedTextField(
                        value = apiToken,
                        onValueChange = { apiToken = it },
                        label = { Text(strings.apiToken) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheets_token_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.autoSync30s, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = autoSync, onCheckedChange = { autoSync = it })
                    }
                    Button(
                        onClick = { onSaveSheets(webAppUrl, apiToken, autoSync) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.save)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onSyncNow,
                            enabled = !syncInProgress,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.syncNow)
                        }
                        OutlinedButton(
                            onClick = onPullFromSheets,
                            enabled = !syncInProgress,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.pullFromSheets)
                        }
                    }
                    TextButton(
                        onClick = { showAppsScriptDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.viewAppsScriptCode)
                    }

                    val isLinked = SecurityUtils.isValidUrl(settings.sheetsWebAppUrl) &&
                        settings.sheetsApiToken.isNotBlank()
                    if (isLinked) {
                        var copiedSetupCode by remember { mutableStateOf(false) }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Link All Staff Phones (1-Time Setup)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Send this link/code to staff once. Every staff phone connects permanently without typing URL or token.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val deepLink = SecurityUtils.encodeCompanyDeepLink(
                                                settings.sheetsWebAppUrl,
                                                settings.sheetsApiToken
                                            )
                                            val code = SecurityUtils.encodeCompanyConnectCode(
                                                settings.sheetsWebAppUrl,
                                                settings.sheetsApiToken
                                            )
                                            val msg = buildString {
                                                append("SK Namkeen Attendance Setup\n")
                                                append("Tap link or paste code in Staff Login -> Connect Company Sheet:\n\n")
                                                append(deepLink)
                                                append("\n\nCode: ")
                                                append(code)
                                            }
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, msg)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, strings.shareStaffLink))
                                        },
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .testTag("share_staff_link_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.shareStaffLink, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val code = SecurityUtils.encodeCompanyConnectCode(
                                                settings.sheetsWebAppUrl,
                                                settings.sheetsApiToken
                                            )
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("SK Namkeen Setup Code", code))
                                            copiedSetupCode = true
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("copy_staff_link_code_button")
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (copiedSetupCode) "Copied ✓" else strings.copyLinkCode, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Workplace GPS Geofence & Shift Rules
        item {
            SkCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.workplaceLocation,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = workplaceName,
                        onValueChange = { workplaceName = it },
                        label = { Text("Unit / Factory Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = latText,
                            onValueChange = { latText = it },
                            label = { Text("Latitude") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lngText,
                            onValueChange = { lngText = it },
                            label = { Text("Longitude") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val hasFine = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            val hasCoarse = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasFine || hasCoarse) {
                                scope.launch {
                                    val gps = onCaptureCurrentGps()
                                    if (gps != null) {
                                        latText = String.format(Locale.US, "%.6f", gps.latitude)
                                        lngText = String.format(Locale.US, "%.6f", gps.longitude)
                                        gpsStatusNote = "Captured (${gps.accuracyMeters.roundToInt()}m accuracy)"
                                    } else {
                                        gpsStatusNote = strings.gpsUnavailable
                                    }
                                }
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.useCurrentGps)
                    }
                    if (gpsStatusNote.isNotBlank()) {
                        Text(
                            text = gpsStatusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "${strings.geofenceRadius}: ${radiusSlider.roundToInt()} m",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = radiusSlider,
                        onValueChange = { radiusSlider = it },
                        valueRange = 50f..1000f
                    )

                    Text(
                        text = strings.shiftSettings,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = graceMins,
                            onValueChange = { graceMins = it.filter { c -> c.isDigit() } },
                            label = { Text(strings.graceMinutes) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = halfDayMins,
                            onValueChange = { halfDayMins = it.filter { c -> c.isDigit() } },
                            label = { Text(strings.halfDayHours) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.requireGps, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = requireGps, onCheckedChange = { requireGps = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.requireFace, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = requireFace, onCheckedChange = { requireFace = it })
                    }

                    Button(
                        onClick = {
                            onSaveWorkplaceRules(
                                workplaceName,
                                latText.toDoubleOrNull() ?: 0.0,
                                lngText.toDoubleOrNull() ?: 0.0,
                                radiusSlider.roundToInt(),
                                shiftStart,
                                shiftEnd,
                                graceMins.toIntOrNull() ?: 15,
                                halfDayMins.toIntOrNull() ?: 270,
                                requireGps,
                                requireFace
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.save)
                    }
                }
            }
        }

        // 3. Security & Data Migration Backup
        item {
            SkCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Security & Data Migration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedButton(
                        onClick = { showChangePinDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.changeOwnerPin)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                backupExportLauncher.launch("SK_Namkeen_Backup_${ReportGenerator.todayString()}.json")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.exportBackupJson)
                        }
                        OutlinedButton(
                            onClick = {
                                backupRestoreLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.importBackupJson)
                        }
                    }
                }
            }
        }
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            strings = strings,
            onDismiss = { showChangePinDialog = false },
            onConfirm = { cur, next, conf ->
                onChangeOwnerPin(cur, next, conf)
                showChangePinDialog = false
            }
        )
    }

    if (showAppsScriptDialog) {
        AppsScriptViewerDialog(
            strings = strings,
            onDismiss = { showAppsScriptDialog = false },
            onCopy = { code ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("SK Namkeen Apps Script", code))
            }
        )
    }
}

@Composable
private fun ChangePinDialog(
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.changeOwnerPin, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) currentPin = it },
                    label = { Text("Current PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) newPin = it },
                    label = { Text("New PIN (4–6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) confirmPin = it },
                    label = { Text(strings.confirmPin) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(strings.cancel) }
                    Button(onClick = { onConfirm(currentPin, newPin, confirmPin) }) { Text(strings.save) }
                }
            }
        }
    }
}

@Composable
private fun AppsScriptViewerDialog(
    strings: AppStrings,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit
) {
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
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Google Apps Script (Code.gs)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Paste this into script.google.com, set API_TOKEN in Script Properties, and deploy as Web App.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                ) {
                    Text(
                        text = EMBEDDED_APPS_SCRIPT_CODE,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(strings.cancel) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        onCopy(EMBEDDED_APPS_SCRIPT_CODE)
                        onDismiss()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.copyCode)
                    }
                }
            }
        }
    }
}

private const val EMBEDDED_APPS_SCRIPT_CODE = """// SK Namkeen — Google Apps Script Backend (Code.gs)
function doPost(e) {
  var lock = LockService.getScriptLock();
  lock.waitLock(15000);
  try {
    var payload = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    var expected = PropertiesService.getScriptProperties().getProperty("API_TOKEN");
    if (!expected || payload.token !== expected) {
      return jsonOut({ ok: false, error: "Unauthorized token" });
    }
    var ss = SpreadsheetApp.getActiveSpreadsheet();
    ensureSheets(ss);

    if (payload.action === "push") {
      var staffIds = upsertRows(ss.getSheetByName("Staff"), payload.staff || [], "empId");
      var attIds = upsertRows(ss.getSheetByName("Attendance"), payload.attendance || [], "attendanceId");
      var leaveIds = upsertRows(ss.getSheetByName("Leaves"), payload.leaves || [], "leaveId");
      var auditIds = appendAudit(ss.getSheetByName("Audit"), payload.audit || []);
      if (payload.settings) {
        saveSettings(ss.getSheetByName("Settings"), payload.settings);
      }
      return jsonOut({
        ok: true,
        message: "Synced to Google Sheets",
        syncedStaffIds: staffIds,
        syncedAttendanceIds: attIds,
        syncedLeaveIds: leaveIds,
        syncedAuditIds: auditIds,
        serverTime: Date.now()
      });
    }

    if (payload.action === "pull") {
      return jsonOut({
        ok: true,
        staff: readSheet(ss.getSheetByName("Staff")),
        attendance: readSheet(ss.getSheetByName("Attendance")),
        leaves: readSheet(ss.getSheetByName("Leaves")),
        audit: readSheet(ss.getSheetByName("Audit")).slice(-100),
        settings: readSettings(ss.getSheetByName("Settings")),
        serverTime: Date.now()
      });
    }

    return jsonOut({ ok: false, error: "Unknown action" });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err) });
  } finally {
    lock.releaseLock();
  }
}

function ensureSheets(ss) {
  var schemas = {
    Staff: ["empId","name","phone","department","designation","dailyWage","monthlySalary","shiftStart","shiftEnd","shiftType","otHourlyRate","faceRegistered","isActive","updatedAt"],
    Attendance: ["attendanceId","empId","staffName","date","checkInTime","checkOutTime","checkInEpoch","checkOutEpoch","status","isLate","lateMinutes","isEarlyExit","earlyExitMinutes","workedMinutes","overtimeMinutes","shiftType","gpsVerified","checkInLat","checkInLng","checkInDistanceMeters","checkOutLat","checkOutLng","checkOutDistanceMeters","faceVerified","notes","updatedAt"],
    Leaves: ["leaveId","empId","staffName","startDate","endDate","leaveType","reason","status","approvedBy","createdAt","updatedAt"],
    Audit: ["auditId","timestamp","actorRole","actorId","actorName","action","targetId","details"],
    Settings: ["key","value"]
  };
  Object.keys(schemas).forEach(function(name) {
    var sheet = ss.getSheetByName(name);
    if (!sheet) {
      sheet = ss.insertSheet(name);
    }
    if (sheet.getLastRow() === 0) {
      sheet.appendRow(schemas[name]);
    }
  });
}

function upsertRows(sheet, rows, keyField) {
  if (!rows || !rows.length) return [];
  var headers = sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0];
  rows.forEach(function(r) {
    Object.keys(r).forEach(function(k) {
      if (headers.indexOf(k) === -1) {
        headers.push(k);
        sheet.getRange(1, headers.length).setValue(k);
      }
    });
  });
  var keyIdx = headers.indexOf(keyField);
  var lastRow = sheet.getLastRow();
  var rowMap = {};
  if (lastRow > 1) {
    var existingKeys = sheet.getRange(2, keyIdx + 1, lastRow - 1, 1).getValues();
    for (var i = 0; i < existingKeys.length; i++) {
      var k = String(existingKeys[i][0] || "");
      if (k) rowMap[k] = i + 2;
    }
  }
  var syncedIds = [];
  var toAppend = [];
  rows.forEach(function(item) {
    var id = String(item[keyField] || "");
    if (!id) return;
    var rowVals = headers.map(function(h) {
      var v = item[h];
      return v === undefined || v === null ? "" : v;
    });
    if (rowMap[id]) {
      sheet.getRange(rowMap[id], 1, 1, headers.length).setValues([rowVals]);
    } else {
      toAppend.push(rowVals);
    }
    syncedIds.push(id);
  });
  if (toAppend.length) {
    sheet.getRange(sheet.getLastRow() + 1, 1, toAppend.length, headers.length).setValues(toAppend);
  }
  return syncedIds;
}

function appendAudit(sheet, rows) {
  if (!rows || !rows.length) return [];
  var headers = sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0];
  var existingIds = {};
  var lastRow = sheet.getLastRow();
  if (lastRow > 1) {
    var vals = sheet.getRange(2, 1, lastRow - 1, 1).getValues();
    vals.forEach(function(v) { if (v[0]) existingIds[String(v[0])] = true; });
  }
  var ids = [];
  var toAppend = [];
  rows.forEach(function(item) {
    var id = String(item.auditId || "");
    if (!id) return;
    if (!existingIds[id]) {
      toAppend.push(headers.map(function(h) { return item[h] === undefined || item[h] === null ? "" : item[h]; }));
      existingIds[id] = true;
    }
    ids.push(id);
  });
  if (toAppend.length) {
    sheet.getRange(sheet.getLastRow() + 1, 1, toAppend.length, headers.length).setValues(toAppend);
  }
  return ids;
}

function saveSettings(sheet, settingsObj) {
  sheet.clearContents();
  var out = [["key", "value"]];
  Object.keys(settingsObj).forEach(function(k) {
    out.push([k, settingsObj[k]]);
  });
  sheet.getRange(1, 1, out.length, 2).setValues(out);
}

function readSettings(sheet) {
  if (!sheet || sheet.getLastRow() <= 1) return null;
  var rows = sheet.getDataRange().getValues();
  var obj = {};
  for (var i = 1; i < rows.length; i++) {
    var k = String(rows[i][0] || "");
    if (k) obj[k] = coerceValue(k, rows[i][1]);
  }
  return Object.keys(obj).length ? obj : null;
}

function readSheet(sheet) {
  if (!sheet || sheet.getLastRow() <= 1) return [];
  var data = sheet.getDataRange().getValues();
  var headers = data[0];
  var tz = Session.getScriptTimeZone() || "Asia/Kolkata";
  var out = [];
  for (var r = 1; r < data.length; r++) {
    var obj = {};
    var hasData = false;
    for (var c = 0; c < headers.length; c++) {
      var key = String(headers[c] || "");
      if (!key) continue;
      var val = data[r][c];
      if (val !== "" && val !== null) hasData = true;
      if (val instanceof Date) {
        val = (key.indexOf("Time") !== -1)
          ? Utilities.formatDate(val, tz, "HH:mm:ss")
          : Utilities.formatDate(val, tz, "yyyy-MM-dd");
      } else {
        val = coerceValue(key, val);
      }
      obj[key] = val;
    }
    if (hasData) out.push(obj);
  }
  return out;
}

function coerceValue(key, val) {
  if (val === "" || val === null || val === undefined) return "";
  var stringFields = ["empId","name","phone","department","designation","shiftStart","shiftEnd","shiftType","attendanceId","staffName","date","checkInTime","checkOutTime","status","notes","leaveId","startDate","endDate","leaveType","reason","approvedBy","auditId","actorRole","actorId","actorName","action","targetId","details","workplaceName","shiftStartTime","shiftEndTime"];
  if (stringFields.indexOf(key) !== -1) return String(val);
  if (val === true || val === "true") return true;
  if (val === false || val === "false") return false;
  return val;
}

function jsonOut(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}"""
