package com.example.explorer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun ExplorerToolsHubScreen(
    onBack: () -> Unit,
    onOpenRoute: (ExplorerSubRoute) -> Unit
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("tools_hub_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Tools",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ToolHubRow(
                    title = "Storage Analyzer",
                    subtitle = "Usage, duplicates, large & old files",
                    icon = Icons.Rounded.PieChart,
                    accent = MaterialTheme.colorScheme.primary,
                    tag = "hub_analyzer",
                    onClick = { onOpenRoute(ExplorerSubRoute.Analyzer) }
                )
            }
            item {
                ToolHubRow(
                    title = "Archives",
                    subtitle = "ZIP, 7Z, TAR, GZ, RAR4",
                    icon = Icons.Rounded.Archive,
                    accent = Color(0xFFC490FF),
                    tag = "hub_archives",
                    onClick = { onOpenRoute(ExplorerSubRoute.Archives()) }
                )
            }
            item {
                ToolHubRow(
                    title = "Transfer & Network",
                    subtitle = "Wi-Fi QR, FTP, SFTP, SMB",
                    icon = Icons.Rounded.Wifi,
                    accent = MaterialTheme.colorScheme.tertiary,
                    tag = "hub_transfer",
                    onClick = { onOpenRoute(ExplorerSubRoute.Transfer) }
                )
            }
            item {
                ToolHubRow(
                    title = "App Manager",
                    subtitle = "User & system apps, APK backup",
                    icon = Icons.Rounded.Apps,
                    accent = Color(0xFF7B9CFF),
                    tag = "hub_apps",
                    onClick = { onOpenRoute(ExplorerSubRoute.Apps) }
                )
            }
            item {
                ToolHubRow(
                    title = "Private Vault",
                    subtitle = "AES-256-GCM, PIN & biometric",
                    icon = Icons.Rounded.Lock,
                    accent = MaterialTheme.colorScheme.error,
                    tag = "hub_vault",
                    onClick = { onOpenRoute(ExplorerSubRoute.Vault) }
                )
            }
            item {
                ToolHubRow(
                    title = "Utilities",
                    subtitle = "Image, EXIF, PDF & FFmpeg media",
                    icon = Icons.Rounded.Build,
                    accent = MaterialTheme.colorScheme.primary,
                    tag = "hub_utilities",
                    onClick = { onOpenRoute(ExplorerSubRoute.Utilities) }
                )
            }
            item {
                ToolHubRow(
                    title = "Settings",
                    subtitle = "View, alerts, cache & backup",
                    icon = Icons.Rounded.Settings,
                    accent = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "hub_settings",
                    onClick = { onOpenRoute(ExplorerSubRoute.Settings) }
                )
            }
        }
    }
}

@Composable
private fun ToolHubRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
