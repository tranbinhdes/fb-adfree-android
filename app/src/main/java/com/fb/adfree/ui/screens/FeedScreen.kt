@file:OptIn(ExperimentalMaterial3Api::class)

package com.fb.adfree.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fb.adfree.ai.AdShieldStats
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.components.FbAvatar
import com.fb.adfree.ui.components.FeedPostCard
import com.fb.adfree.ui.components.StoriesTrayRow
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun FeedScreen(
    viewer: UserProfile,
    posts: List<FeedPost>,
    stories: List<StoryBucket>,
    seenStoryIds: Set<String>,
    adShieldStats: AdShieldStats,
    isOfflineBannerVisible: Boolean,
    isRefreshing: Boolean,
    mediaImageLoader: MediaImageLoader?,
    onRefresh: () -> Unit,
    onComposerClick: () -> Unit,
    onStoryClick: (StoryBucket) -> Unit,
    onAuthorClick: (String) -> Unit,
    onGroupClick: (String) -> Unit,
    onReact: (postId: String, reaction: ReactionType?) -> Unit,
    onCommentClick: (postId: String) -> Unit,
    onShareClick: (postId: String) -> Unit,
    onLinkClick: (String) -> Unit,
    onReportAsAd: (postId: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.Canvas)
            .testTag("feed_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("feed_list"),
            contentPadding = PaddingValues(bottom = FbSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
        ) {
            if (isOfflineBannerVisible) {
                item(key = "offline_banner") {
                    Surface(
                        color = FbColors.Surface,
                        border = BorderStroke(1.dp, FbColors.Divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = FbColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Offline mode · Showing cached feed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FbColors.TextSecondary
                                )
                            }
                            TextButton(onClick = onRefresh) {
                                Text("Retry", color = FbColors.Blue)
                            }
                        }
                    }
                }
            }

            // "What's on your mind?" composer bar
            item(key = "composer_bar") {
                Surface(
                    color = FbColors.Surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                    ) {
                        FbAvatar(
                            initials = viewer.avatarInitials,
                            colorHex = viewer.avatarColorHex,
                            avatarUrl = viewer.avatarUrl,
                            mediaImageLoader = mediaImageLoader,
                            size = 40.dp,
                            modifier = Modifier.clickable { onAuthorClick(viewer.id) }
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(FbColors.InputFill)
                                .clickable { onComposerClick() }
                                .padding(horizontal = FbSpacing.Md)
                                .testTag("feed_composer_bar"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "What's on your mind?",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FbColors.TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = "Create photo post",
                            tint = FbColors.OnlineGreen,
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onComposerClick() }
                        )
                    }
                }
            }

            // Quiet on-device AI Ad Shield status pill
            if (adShieldStats.blockedCount > 0) {
                item(key = "ad_shield_pill") {
                    Surface(
                        color = FbColors.Surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ad_shield_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = FbColors.OnlineGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Local Ad Shield · ${adShieldStats.blockedCount} sponsored items removed",
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Stories tray
            if (stories.isNotEmpty()) {
                item(key = "stories_tray") {
                    StoriesTrayRow(
                        stories = stories,
                        seenIds = seenStoryIds,
                        mediaImageLoader = mediaImageLoader,
                        onStoryClick = onStoryClick
                    )
                }
            }

            if (posts.isEmpty()) {
                item(key = "feed_empty") {
                    Surface(
                        color = FbColors.Surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(FbSpacing.Xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            Text(
                                text = "No posts to show right now",
                                style = MaterialTheme.typography.titleSmall
                            )
                            OutlinedButton(
                                onClick = onRefresh,
                                border = BorderStroke(1.dp, FbColors.Divider),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = FbColors.Blue),
                                modifier = Modifier.testTag("feed_refresh_btn")
                            ) {
                                Text("Refresh feed")
                            }
                        }
                    }
                }
            } else {
                items(posts, key = { it.id }) { post ->
                    FeedPostCard(
                        post = post,
                        mediaImageLoader = mediaImageLoader,
                        onAuthorClick = onAuthorClick,
                        onGroupClick = onGroupClick,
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
}
