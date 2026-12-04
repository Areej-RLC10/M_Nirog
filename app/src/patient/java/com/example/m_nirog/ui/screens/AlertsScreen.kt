package com.example.m_nirog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.R
import com.example.m_nirog.core.AlertGroup
import com.example.m_nirog.core.NepalTime
import com.example.m_nirog.models.NotificationItem
import com.example.m_nirog.ui.components.HimalayanRidgeBackdrop
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.ProfileViewModel

private data class AlertVisual(
    val icon: ImageVector,
    val bg: Color,
    val fg: Color,
)

private fun NotificationItem.visual(): AlertVisual = when {
    category == "URGENT_RESULT" -> AlertVisual(
        icon = NirogIcons.Warning,
        bg = NirogTokens.UrgentContainer,
        fg = NirogTokens.Urgent,
    )
    category == "RECOLLECTION" || category == "NO_SHOW" -> AlertVisual(
        icon = NirogIcons.Warning,
        bg = NirogTokens.WarningContainer,
        fg = NirogTokens.Warning,
    )
    category == "REPORT" -> AlertVisual(
        icon = NirogIcons.CheckCircle,
        bg = NirogTokens.SuccessContainer,
        fg = NirogTokens.Success,
    )
    title.contains("picker", ignoreCase = true) || title.contains("collector", ignoreCase = true) -> AlertVisual(
        icon = NirogIcons.Person,
        bg = NirogTokens.MintSurface,
        fg = NirogTokens.Primary,
    )
    else -> AlertVisual(
        icon = NirogIcons.MedicalBag,
        bg = NirogTokens.MintSurface,
        fg = NirogTokens.Primary,
    )
}

@Composable
fun AlertsScreen(
    vm: ProfileViewModel,
    onOpenNotification: (NotificationItem) -> Unit,
) {
    val s by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.loadNotifications() }

    val grouped = s.notifications.groupBy { NepalTime.classifyAlertGroup(it.createdAtMs) }

    NirogScaffold(
        title = stringResource(R.string.tab_alerts),
        isRefreshing = s.refreshing,
        onRefresh = vm::loadNotifications,
        actions = {
            if (s.unreadNotificationsCount > 0) {
                TextButton(onClick = vm::markAllNotificationsRead) {
                    Text(
                        "Mark all read",
                        color = NirogTokens.Primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        if (s.refreshing && s.notifications.isEmpty()) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        } else if (s.notifications.isEmpty()) {
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(NirogTokens.InputRadius))
                        .background(NirogTokens.HeroMint),
                ) {
                    HimalayanRidgeBackdrop(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .align(Alignment.BottomCenter),
                    )
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(NirogTokens.MintSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                NirogIcons.Bell,
                                contentDescription = null,
                                tint = NirogTokens.Primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            "You're all caught up",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Checkup updates, collector arrival notices, and report reminders will appear here.",
                            color = NirogTokens.SecondaryText,
                        )
                    }
                }
            }
        } else {
            AlertGroup.entries.forEach { group ->
                val items = grouped[group].orEmpty()
                if (items.isNotEmpty()) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = NirogTokens.SecondaryText,
                    )
                    items.forEach { item ->
                        AlertRowCard(
                            item = item,
                            onClick = {
                                if (!item.isRead) vm.markNotificationRead(item.id)
                                onOpenNotification(item)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertRowCard(
    item: NotificationItem,
    onClick: () -> Unit,
) {
    val visual = item.visual()
    val container = if (item.isRead) Color.White else NirogTokens.HeroMint
    InfoCard(
        containerColor = container,
        modifier = Modifier
            .clip(RoundedCornerShape(NirogTokens.CardRadius))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(visual.bg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = visual.fg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (item.isRead) FontWeight.SemiBold else FontWeight.Bold,
                        color = if (item.category == "URGENT_RESULT") NirogTokens.Urgent else NirogTokens.DeepText,
                        modifier = Modifier.weight(1f),
                    )
                    if (!item.isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (item.category == "URGENT_RESULT") NirogTokens.Urgent else NirogTokens.Primary,
                                ),
                        )
                    }
                }
                Text(
                    text = item.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NirogTokens.SecondaryText,
                )
                val timeLabel = NepalTime.formatTimeShort(item.createdAtMs)
                if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.SecondaryText,
                    )
                }
            }
        }
    }
}
