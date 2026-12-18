package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import com.example.security.SecurityUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.local.StaffEntity
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.ui.components.SkCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    settings: AppSettings,
    strings: AppStrings,
    activeStaff: List<StaffEntity>,
    loginError: String,
    lockRemainingSeconds: Long,
    syncInProgress: Boolean = false,
    googleEmail: String = "",
    onSignOutGoogle: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onSetupOwnerPin: (String, String) -> Unit,
    onLoginOwner: (String) -> Unit,
    onLoginStaff: (String, String) -> Unit,
    onConnectCompanySheet: (String) -> Unit = {},
    onRefreshStaffList: () -> Unit = {},
    onClearError: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Owner, 1 = Staff
    var ownerPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }

    var staffIdInput by remember { mutableStateOf("") }
    var staffPasswordInput by remember { mutableStateOf("") }
    var showStaffPassword by remember { mutableStateOf(false) }
    var showConnectSheetDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (googleEmail.isNotBlank()) {
                    FilledTonalButton(
                        onClick = onSignOutGoogle,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("login_google_account_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = googleEmail.substringBefore("@"),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                FilledTonalButton(
                    onClick = onToggleLanguage,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("login_language_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (settings.language == AppLanguage.ENGLISH) "हिंदी" else "English",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Clean iOS-style centered brand mark
            Surface(
                modifier = Modifier.size(82.dp),
                shape = CircleShape,
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_sk_brand_logo),
                    contentDescription = "SK Namkeen Official Logo",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    contentScale = ContentScale.Fit
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = strings.appSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(18.dp))

            SkCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                onClearError()
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                activeContentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("tab_owner_login")
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.ownerLogin)
                        }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                onClearError()
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                activeContentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("tab_staff_login")
                        ) {
                            Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.staffLogin)
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    if (selectedTab == 0) {
                        if (!settings.isOwnerPinConfigured) {
                            Text(
                                text = strings.setupPinTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = strings.setupPinSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                        }

                        OutlinedTextField(
                            value = ownerPin,
                            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) ownerPin = it },
                            label = { Text(strings.enterPin) },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPin = !showPin }) {
                                    Icon(
                                        imageVector = if (showPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle PIN visibility"
                                    )
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_pin_input")
                        )

                        if (!settings.isOwnerPinConfigured) {
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = confirmPin,
                                onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) confirmPin = it },
                                label = { Text(strings.confirmPin) },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                shape = MaterialTheme.shapes.medium,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("owner_confirm_pin_input")
                            )
                        }

                        if (lockRemainingSeconds > 0) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${strings.lockedMessagePrefix} ${lockRemainingSeconds}s",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(10.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else if (loginError.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = loginError,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = {
                                if (!settings.isOwnerPinConfigured) {
                                    onSetupOwnerPin(ownerPin, confirmPin)
                                } else {
                                    onLoginOwner(ownerPin)
                                }
                            },
                            enabled = lockRemainingSeconds <= 0,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("owner_login_button")
                        ) {
                            Text(
                                text = if (!settings.isOwnerPinConfigured) strings.save else strings.loginButton,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    } else {
                        val isSheetLinked = SecurityUtils.isValidUrl(settings.sheetsWebAppUrl) &&
                            settings.sheetsApiToken.isNotBlank()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.selectOrEnterStaff,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSheetLinked) {
                                TextButton(
                                    onClick = onRefreshStaffList,
                                    enabled = !syncInProgress,
                                    modifier = Modifier.testTag("refresh_staff_list_button")
                                ) {
                                    if (syncInProgress) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.refreshStaffList, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        if (isSheetLinked) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.companyLinkedBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        } else {
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { showConnectSheetDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("connect_company_sheet_button")
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.connectCompanySheet)
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        if (activeStaff.isEmpty()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.noStaffAddedHint,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        } else {
                            Text(
                                text = strings.tapYourIdHint,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                activeStaff.take(10).forEach { staff ->
                                    AssistChip(
                                        onClick = {
                                            staffIdInput = staff.empId
                                            onClearError()
                                        },
                                        label = {
                                            Text(
                                                text = "${staff.empId} • ${staff.name}",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        modifier = Modifier.testTag("quick_staff_chip_${staff.empId}")
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        val normalizedInput = staffIdInput.trim().uppercase().replace("-", "").replace(" ", "")
                        val matchedQuickStaff = remember(activeStaff, normalizedInput) {
                            if (normalizedInput.isBlank()) null
                            else activeStaff.firstOrNull {
                                it.empId.uppercase().replace("-", "") == normalizedInput ||
                                    (normalizedInput.length >= 10 && it.phone.filter { c -> c.isDigit() }.takeLast(10) == normalizedInput.filter { c -> c.isDigit() }.takeLast(10))
                            }
                        }

                        OutlinedTextField(
                            value = staffIdInput,
                            onValueChange = {
                                staffIdInput = it.uppercase()
                                onClearError()
                            },
                            label = { Text(strings.staffIdOrPhone) },
                            placeholder = { Text("SK101 / 98XXXXXXXX") },
                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                            shape = MaterialTheme.shapes.medium,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("staff_id_input")
                        )
                        Spacer(Modifier.height(10.dp))

                        if (matchedQuickStaff != null && matchedQuickStaff.passwordHash.isBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.firstTimePasswordHint,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        OutlinedTextField(
                            value = staffPasswordInput,
                            onValueChange = {
                                if (it.length <= 32) {
                                    staffPasswordInput = it
                                    onClearError()
                                }
                            },
                            label = { Text(strings.staffPassword) },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showStaffPassword = !showStaffPassword }) {
                                    Icon(
                                        imageVector = if (showStaffPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle password visibility"
                                    )
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            visualTransformation = if (showStaffPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("staff_password_input")
                        )

                        if (lockRemainingSeconds > 0) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${strings.lockedMessagePrefix} ${lockRemainingSeconds}s",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(10.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else if (loginError.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = loginError,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { onLoginStaff(staffIdInput, staffPasswordInput) },
                            enabled = lockRemainingSeconds <= 0 && staffIdInput.isNotBlank() && staffPasswordInput.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("staff_login_button")
                        ) {
                            Text(strings.loginButton, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showConnectSheetDialog) {
        var rawSetupInput by remember { mutableStateOf("") }
        var setupError by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showConnectSheetDialog = false }) {
            SkCard(shape = MaterialTheme.shapes.large) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.connectCompanySheet,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.connectSheetHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rawSetupInput,
                        onValueChange = {
                            rawSetupInput = it
                            setupError = ""
                        },
                        label = { Text("SKLINK:... or WhatsApp message") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connect_company_code_input")
                    )
                    if (setupError.isNotBlank()) {
                        Text(
                            text = setupError,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showConnectSheetDialog = false }) {
                            Text(strings.cancel)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (SecurityUtils.parseCompanyConnectInput(rawSetupInput) == null) {
                                    setupError = "Invalid link/code. Paste message from Owner."
                                } else {
                                    onConnectCompanySheet(rawSetupInput)
                                    showConnectSheetDialog = false
                                }
                            },
                            modifier = Modifier.testTag("confirm_connect_sheet_button")
                        ) {
                            Text("Connect")
                        }
                    }
                }
            }
        }
    }
}
