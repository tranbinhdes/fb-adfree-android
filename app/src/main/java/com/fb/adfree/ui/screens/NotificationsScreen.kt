package com.fb.adfree.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.NotificationKind
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.components.FbAvatar
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun NotificationsScreen(
    notifications: List<NotificationItem>,
    mediaImageLoader: MediaImageLoader?,
    onNotificationClick: (NotificationItem) -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unread = notifications.filter { !it.isRead }
    val earlier = notifications.filter { it.isRead }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.Surface)
            .testTag("notifications_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Notifications",
                style = MaterialTheme.typography.titleLarge
            )
            TextButton(
                onClick = onMarkAllRead,
                enabled = unread.isNotEmpty(),
                modifier = Modifier.testTag("notifications_mark_all_read")
            ) {
                Text(
                    text = "Mark all read",
                    color = if (unread.isNotEmpty()) FbColors.Blue else FbColors.TextMuted
                )
            }
        }
        HorizontalDivider(color = FbColors.Divider)

        if (notifications.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No notifications yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FbColors.TextSecondary
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("notifications_list"),
            contentPadding = PaddingValues(bottom = FbSpacing.Md)
        ) {
            if (unread.isNotEmpty()) {
                item(key = "notif_new_header") {
                    Text(
                        text = "New",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs)
                    )
                }
                items(unread, key = { it.id }) { item ->
                    NotificationRow(
                        item = item,
                        mediaImageLoader = mediaImageLoader,
                        onClick = { onNotificationClick(item) }
                    )
                }
            }

            if (earlier.isNotEmpty()) {
                item(key = "notif_earlier_header") {
                    Text(
                        text = "Earlier",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs)
                    )
                }
                items(earlier, key = { it.id }) { item ->
                    NotificationRow(
                        item = item,
                        mediaImageLoader = mediaImageLoader,
                        onClick = { onNotificationClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    item: NotificationItem,
    mediaImageLoader: MediaImageLoader?,
    onClick: () -> Unit
) {
    val bgColor = if (item.isRead) FbColors.Surface else FbColors.BlueTint
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable { onClick() }
            .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Sm)
            .testTag("notification_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp)) {
            FbAvatar(
                initials = item.actorInitials,
                colorHex = item.actorAvatarColorHex,
                mediaImageLoader = mediaImageLoader,
                size = 44.dp
            )
            val badgeIcon = when (item.kind) {
                NotificationKind.REACTION -> Icons.Outlined.ThumbUp
                NotificationKind.COMMENT -> Icons.AutoMirrored.Outlined.Comment
                NotificationKind.GROUP_POST -> Icons.Outlined.Groups
                NotificationKind.FRIEND_REQUEST -> Icons.Outlined.PersonAdd
                NotificationKind.MENTION -> Icons.Outlined.AlternateEmail
                NotificationKind.SYSTEM -> Icons.Outlined.Shield
            }
            val badgeBg = when (item.kind) {
                NotificationKind.SYSTEM -> FbColors.OnlineGreen
                NotificationKind.REACTION -> FbColors.Blue
                else -> FbColors.BluePressed
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(FbSpacing.Sm))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.Medium
            )
            Text(
                text = item.timestampLabel,
                style = MaterialTheme.typography.bodySmall,
                color = if (item.isRead) FbColors.TextSecondary else FbColors.Blue
            )
        }

        if (!item.isRead) {
            Spacer(modifier = Modifier.width(FbSpacing.Xs))
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(FbColors.Blue)
                    .testTag("notification_unread_dot_${item.id}")
            )
        }
    }
}
