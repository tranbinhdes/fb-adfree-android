package com.fb.adfree.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.components.FbAvatar
import com.fb.adfree.ui.components.FeedPostCard
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun GroupsScreen(
    viewer: UserProfile,
    groups: List<GroupInfo>,
    feedPosts: List<FeedPost>,
    activeGroupId: String?,
    mediaImageLoader: MediaImageLoader?,
    onOpenGroup: (String) -> Unit,
    onCloseGroupDetail: () -> Unit,
    onToggleMembership: (String) -> Unit,
    onComposeInGroup: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    onReact: (postId: String, reaction: ReactionType?) -> Unit,
    onCommentClick: (postId: String) -> Unit,
    onShareClick: (postId: String) -> Unit,
    onLinkClick: (String) -> Unit,
    onReportAsAd: (postId: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeGroup = activeGroupId?.let { id -> groups.firstOrNull { it.id == id } }

    if (activeGroup != null) {
        GroupDetailView(
            viewer = viewer,
            group = activeGroup,
            posts = feedPosts.filter { it.groupId == activeGroup.id },
            mediaImageLoader = mediaImageLoader,
            onBack = onCloseGroupDetail,
            onToggleMembership = { onToggleMembership(activeGroup.id) },
            onCompose = { onComposeInGroup(activeGroup.id) },
            onAuthorClick = onAuthorClick,
            onReact = onReact,
            onCommentClick = onCommentClick,
            onShareClick = onShareClick,
            onLinkClick = onLinkClick,
            onReportAsAd = onReportAsAd,
            modifier = modifier
        )
        return
    }

    val yourGroups = groups.filter { it.isJoined }
    val discoverGroups = groups.filter { !it.isJoined }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.Canvas)
            .testTag("groups_screen"),
        contentPadding = PaddingValues(vertical = FbSpacing.Xs),
        verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
    ) {
        item(key = "your_groups_header") {
            Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Your groups",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Sm)
                )
            }
        }
        if (yourGroups.isEmpty()) {
            item(key = "your_groups_empty") {
                Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "You haven't joined any groups yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FbColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Sm)
                    )
                }
            }
        } else {
            items(yourGroups, key = { "joined_${it.id}" }) { group ->
                GroupCardItem(
                    group = group,
                    onOpen = { onOpenGroup(group.id) },
                    onToggleMembership = { onToggleMembership(group.id) }
                )
            }
        }

        item(key = "discover_header") {
            Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Discover",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Sm)
                )
            }
        }
        items(discoverGroups, key = { "discover_${it.id}" }) { group ->
            GroupCardItem(
                group = group,
                onOpen = { onOpenGroup(group.id) },
                onToggleMembership = { onToggleMembership(group.id) }
            )
        }
    }
}

@Composable
private fun GroupCardItem(
    group: GroupInfo,
    onOpen: () -> Unit,
    onToggleMembership: () -> Unit
) {
    Surface(
        color = FbColors.Surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .testTag("group_card_${group.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(FbSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(group.coverColorHex)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = group.name.take(2).uppercase(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.width(FbSpacing.Sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${group.category} · ${group.memberCountLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = FbColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = group.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = FbColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(FbSpacing.Xs))
            if (group.isJoined) {
                OutlinedButton(
                    onClick = onToggleMembership,
                    border = BorderStroke(1.dp, FbColors.Divider),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("group_join_btn_${group.id}")
                ) {
                    Text("Joined", color = FbColors.TextPrimary)
                }
            } else {
                Button(
                    onClick = onToggleMembership,
                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("group_join_btn_${group.id}")
                ) {
                    Text("Join")
                }
            }
        }
    }
}

@Composable
private fun GroupDetailView(
    viewer: UserProfile,
    group: GroupInfo,
    posts: List<FeedPost>,
    mediaImageLoader: MediaImageLoader?,
    onBack: () -> Unit,
    onToggleMembership: () -> Unit,
    onCompose: () -> Unit,
    onAuthorClick: (String) -> Unit,
    onReact: (postId: String, reaction: ReactionType?) -> Unit,
    onCommentClick: (postId: String) -> Unit,
    onShareClick: (postId: String) -> Unit,
    onLinkClick: (String) -> Unit,
    onReportAsAd: (postId: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.Canvas)
            .testTag("group_detail_${group.id}"),
        verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
        contentPadding = PaddingValues(bottom = FbSpacing.Md)
    ) {
        item(key = "group_detail_header") {
            Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                            .background(Color(group.coverColorHex))
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(FbSpacing.Xs)
                                .testTag("group_detail_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to groups",
                                tint = Color.White
                            )
                        }
                    }
                    Column(modifier = Modifier.padding(FbSpacing.Md)) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${group.category} · ${group.memberCountLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FbColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(FbSpacing.Xs))
                        Text(
                            text = group.description,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(FbSpacing.Sm))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (group.isJoined) {
                                OutlinedButton(
                                    onClick = onToggleMembership,
                                    border = BorderStroke(1.dp, FbColors.Divider),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("group_detail_join_btn")
                                ) {
                                    Text("Joined", color = FbColors.TextPrimary)
                                }
                            } else {
                                Button(
                                    onClick = onToggleMembership,
                                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("group_detail_join_btn")
                                ) {
                                    Text("Join group")
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = FbColors.Divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(FbSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                    ) {
                        FbAvatar(
                            initials = viewer.avatarInitials,
                            colorHex = viewer.avatarColorHex,
                            avatarUrl = viewer.avatarUrl,
                            mediaImageLoader = mediaImageLoader,
                            size = 36.dp
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(FbColors.InputFill)
                                .clickable { onCompose() }
                                .padding(horizontal = FbSpacing.Md)
                                .testTag("group_composer_bar"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Write something...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FbColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        if (posts.isEmpty()) {
            item(key = "group_posts_empty") {
                Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No posts in this group yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FbColors.TextSecondary,
                        modifier = Modifier.padding(FbSpacing.Md)
                    )
                }
            }
        } else {
            items(posts, key = { it.id }) { post ->
                FeedPostCard(
                    post = post,
                    mediaImageLoader = mediaImageLoader,
                    onAuthorClick = onAuthorClick,
                    onGroupClick = {},
                    onReact = { reaction -> onReact(post.id, reaction) },
                    onCommentClick = { onCommentClick(post.id) },
                    onShareClick = { onShareClick(post.id) },
                    onLinkClick = onLinkClick,
                    onReportAsAd = onReportAsAd
                )
            }
        }
    }
}
