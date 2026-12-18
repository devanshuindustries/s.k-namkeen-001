package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.local.AttendanceStatus
import com.example.data.local.LeaveStatus
import com.example.data.local.SyncStatus
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.security.SecurityUtils
import com.example.ui.theme.LocalSkStatusColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SkCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = MaterialTheme.shapes.medium,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkBrandTopBar(
    title: String,
    subtitle: String,
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    onLogout: (() -> Unit)? = null,
    strings: AppStrings
) {
    Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            ),
            navigationIcon = {
                Surface(
                    modifier = Modifier
                        .padding(start = 12.dp, end = 6.dp)
                        .size(38.dp),
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_sk_brand_logo),
                        contentDescription = "SK Namkeen Logo",
                        modifier = Modifier.padding(3.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            },
            title = {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            actions = {
                FilledTonalButton(
                    onClick = onToggleLanguage,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .padding(end = 4.dp)
                        .testTag("language_toggle_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = "Switch Language",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (language == AppLanguage.ENGLISH) "हिंदी" else "EN",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (onLogout != null) {
                    IconButton(
                        onClick = onLogout,
                        modifier = Modifier.testTag("logout_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = strings.logout,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun StatusBadge(
    status: String,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkStatusColors.current
    val (label, fg, bg) = when (status) {
        AttendanceStatus.PRESENT -> Triple(strings.present, palette.present, palette.presentContainer)
        AttendanceStatus.LATE -> Triple(strings.late, palette.late, palette.lateContainer)
        AttendanceStatus.ABSENT -> Triple(strings.absent, palette.absent, palette.absentContainer)
        AttendanceStatus.HALF_DAY -> Triple(strings.halfDay, palette.halfDay, palette.halfDayContainer)
        AttendanceStatus.ON_LEAVE -> Triple(strings.onLeave, palette.leave, palette.leaveContainer)
        LeaveStatus.APPROVED -> Triple(strings.approved, palette.present, palette.presentContainer)
        LeaveStatus.REJECTED -> Triple(strings.rejected, palette.absent, palette.absentContainer)
        LeaveStatus.PENDING -> Triple(strings.pending, palette.pending, palette.pendingContainer)
        else -> Triple(status, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SyncStatusBanner(
    settings: AppSettings,
    pendingCount: Int,
    syncInProgress: Boolean,
    strings: AppStrings,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkStatusColors.current
    val sheetsConfigured = SecurityUtils.isValidUrl(settings.sheetsWebAppUrl) && settings.sheetsApiToken.isNotBlank()

    val (icon, title, subtitle, tint) = when {
        syncInProgress -> Quadruple(
            Icons.Default.CloudSync,
            "Syncing...",
            if (sheetsConfigured) "Firebase Cloud + Sheets" else "Firebase Cloud Sync",
            palette.pending
        )
        settings.lastSyncEpoch > 0L && !settings.lastSyncSuccess -> Quadruple(
            Icons.Default.ErrorOutline,
            strings.syncFailed,
            settings.lastSyncError.ifBlank { "Check Internet connection" },
            palette.absent
        )
        pendingCount > 0 -> Quadruple(
            Icons.Default.CloudSync,
            "$pendingCount ${strings.syncPending}",
            if (sheetsConfigured) strings.autoSync30s else "Firebase Cloud Sync",
            palette.late
        )
        settings.lastSyncSuccess -> {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault())
                .format(Date(settings.lastSyncEpoch))
            Quadruple(
                Icons.Default.CloudDone,
                if (sheetsConfigured) strings.syncSuccess else "Firebase Cloud Synced",
                "${strings.lastSynced}: $timeStr",
                palette.present
            )
        }
        else -> Quadruple(
            Icons.Default.CloudDone,
            if (sheetsConfigured) strings.neverSynced else "Firebase Cloud Connected",
            if (sheetsConfigured) strings.autoSync30s else "Real-time cloud backup active",
            palette.present
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (syncInProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = tint
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onSyncNow,
                enabled = !syncInProgress,
                modifier = Modifier.testTag("banner_sync_now_button")
            ) {
                Text(
                    text = strings.syncNow,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun StaffAvatar(
    name: String,
    photoPath: String,
    faceRegistered: Boolean,
    size: Dp = 44.dp
) {
    val palette = LocalSkStatusColors.current
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "SK" }

    Box(modifier = Modifier.size(size)) {
        val file = if (photoPath.isNotBlank()) File(photoPath) else null
        if (file != null && file.exists()) {
            AsyncImage(
                model = file,
                contentDescription = "$name photo",
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (faceRegistered) {
            Surface(
                modifier = Modifier
                    .size(16.dp)
                    .align(Alignment.BottomEnd),
                shape = CircleShape,
                color = palette.present,
                border = BorderStroke(1.5.dp, Color.White)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Face Registered",
                    tint = Color.White,
                    modifier = Modifier.padding(1.dp)
                )
            }
        }
    }
}

@Composable
fun SyncDot(syncStatus: String) {
    val palette = LocalSkStatusColors.current
    val (color, label) = when (syncStatus) {
        SyncStatus.SYNCED -> palette.present to "Synced"
        SyncStatus.FAILED -> palette.absent to "Retry"
        else -> palette.pending to "Local"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val a: A,
    val b: B,
    val c: C,
    val d: D
)
