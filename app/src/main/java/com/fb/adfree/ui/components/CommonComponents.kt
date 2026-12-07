@file:OptIn(ExperimentalFoundationApi::class)

package com.fb.adfree.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SentimentDissatisfied
import androidx.compose.material.icons.filled.SentimentVerySatisfied
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun FbAvatar(
    initials: String,
    colorHex: Long,
    avatarUrl: String? = null,
    mediaImageLoader: MediaImageLoader? = null,
    size: Dp = 40.dp,
    showOnlineDot: Boolean = false,
    hasStoryRing: Boolean = false,
    isStorySeen: Boolean = false,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(avatarUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(avatarUrl, mediaImageLoader) {
        bitmap = if (!avatarUrl.isNullOrBlank() && mediaImageLoader != null) {
            mediaImageLoader.loadBitmap(avatarUrl, maxWidthPx = 240)
        } else {
            null
        }
    }

    val ringColor = when {
        !hasStoryRing -> Color.Transparent
        isStorySeen -> FbColors.SeenRing
        else -> FbColors.UnseenRing
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (hasStoryRing) {
                        Modifier
                            .border(width = 2.dp, color = ringColor, shape = CircleShape)
                            .padding(3.dp)
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape)
                .background(Color(colorHex)),
            contentAlignment = Alignment.Center
        ) {
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials.take(2).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.36f).sp
                )
            }
        }

        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(FbColors.OnlineGreen)
            )
        }
    }
}

@Composable
fun MediaAsyncImage(
    url: String?,
    aspectRatio: Float,
    accentColorHex: Long?,
    caption: String?,
    mediaImageLoader: MediaImageLoader?,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url, mediaImageLoader) {
        bitmap = if (!url.isNullOrBlank() && mediaImageLoader != null) {
            mediaImageLoader.loadBitmap(url, maxWidthPx = 1080)
        } else {
            null
        }
    }

    val safeAspect = aspectRatio.coerceIn(0.75f, 2.0f)
    val loaded = bitmap

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(safeAspect)
            .background(Color(accentColorHex ?: 0xFFE4E6EB)),
        contentAlignment = Alignment.Center
    ) {
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
                modifier = Modifier.padding(FbSpacing.Md)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Photo,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(32.dp)
                )
                if (!caption.isNullOrBlank()) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun StoriesTrayRow(
    stories: List<StoryBucket>,
    seenIds: Set<String>,
    mediaImageLoader: MediaImageLoader?,
    onStoryClick: (StoryBucket) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = FbColors.Surface,
        modifier = modifier.fillMaxWidth()
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stories_tray"),
            contentPadding = PaddingValues(horizontal = FbSpacing.Sm, vertical = FbSpacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
        ) {
            items(stories, key = { it.id }) { bucket ->
                val isSeen = bucket.isSeen || bucket.id in seenIds
                val firstSlide = bucket.slides.firstOrNull()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, FbColors.Divider),
                    color = Color(firstSlide?.backgroundColorHex ?: 0xFF1C2B33),
                    modifier = Modifier
                        .width(104.dp)
                        .height(176.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onStoryClick(bucket) }
                        .testTag("story_bucket_${bucket.id}")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (firstSlide != null) {
                            Text(
                                text = firstSlide.textOverlay,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = FbSpacing.Xs)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(FbSpacing.Xs)
                        ) {
                            FbAvatar(
                                initials = bucket.authorInitials,
                                colorHex = bucket.authorAvatarColorHex,
                                mediaImageLoader = mediaImageLoader,
                                size = 36.dp,
                                hasStoryRing = !bucket.isViewerStory,
                                isStorySeen = isSeen
                            )
                            if (bucket.isViewerStory) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(x = 3.dp, y = 3.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(FbColors.Blue)
                                        .border(1.5.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.42f))
                                .padding(horizontal = FbSpacing.Xs, vertical = 6.dp)
                        ) {
                            Text(
                                text = bucket.authorName,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FeedPostCard(
    post: FeedPost,
    mediaImageLoader: MediaImageLoader?,
    onAuthorClick: (String) -> Unit,
    onGroupClick: (String) -> Unit,
    onReact: (ReactionType?) -> Unit,
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
    onLinkClick: (String) -> Unit,
    onReportAsAd: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showReactionPicker by remember(post.id) { mutableStateOf(false) }
    var showOverflowMenu by remember(post.id) { mutableStateOf(false) }

    Surface(
        color = FbColors.Surface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("post_card_${post.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Post header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FbAvatar(
                    initials = post.authorInitials,
                    colorHex = post.authorAvatarColorHex,
                    avatarUrl = post.authorAvatarUrl,
                    mediaImageLoader = mediaImageLoader,
                    size = 40.dp,
                    modifier = Modifier
                        .clickable { onAuthorClick(post.authorId) }
                        .testTag("post_avatar_${post.id}")
                )
                Spacer(modifier = Modifier.width(FbSpacing.Xs))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clickable { onAuthorClick(post.authorId) }
                                .testTag("post_author_${post.id}")
                        )
                        if (post.isVerifiedAuthor) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Verified",
                                tint = FbColors.Blue,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (!post.groupName.isNullOrBlank() && !post.groupId.isNullOrBlank()) {
                            Text(
                                text = " > ",
                                style = MaterialTheme.typography.bodySmall,
                                color = FbColors.TextSecondary
                            )
                            Text(
                                text = post.groupName,
                                style = MaterialTheme.typography.titleSmall,
                                color = FbColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clickable { onGroupClick(post.groupId) }
                                    .testTag("post_group_${post.id}")
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = post.timestampLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = FbColors.TextSecondary
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.bodySmall,
                            color = FbColors.TextSecondary
                        )
                        Icon(
                            imageVector = if (post.privacyLabel.equals("Public", ignoreCase = true)) {
                                Icons.Filled.Public
                            } else {
                                Icons.Outlined.Group
                            },
                            contentDescription = post.privacyLabel,
                            tint = FbColors.TextSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("post_more_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Post options",
                            tint = FbColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Hide / Report as Ad") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.VisibilityOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onReportAsAd(post.id)
                            },
                            modifier = Modifier.testTag("post_report_ad_${post.id}")
                        )
                    }
                }
            }

            // Post text
            if (post.text.isNotBlank()) {
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(
                        start = FbSpacing.Sm,
                        end = FbSpacing.Sm,
                        bottom = FbSpacing.Sm
                    )
                )
            }

            // Media block
            if (post.mediaImageUrl != null || post.mediaAccentColorHex != null || post.mediaCaption != null) {
                MediaAsyncImage(
                    url = post.mediaImageUrl,
                    aspectRatio = post.mediaAspectRatio,
                    accentColorHex = post.mediaAccentColorHex,
                    caption = post.mediaCaption,
                    mediaImageLoader = mediaImageLoader,
                    modifier = Modifier.heightIn(max = 240.dp)
                )
            }

            // External link preview card
            if (!post.linkUrl.isNullOrBlank() || !post.linkTitle.isNullOrBlank()) {
                val targetUrl = post.linkUrl.orEmpty()
                val domainLabel = extractReadableDomain(targetUrl)
                Surface(
                    color = FbColors.InputFill,
                    border = BorderStroke(1.dp, FbColors.Divider),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Xs)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = targetUrl.isNotBlank()) { onLinkClick(targetUrl) }
                        .testTag("post_link_${post.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(FbSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = FbColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            if (domainLabel.isNotBlank()) {
                                Text(
                                    text = domainLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FbColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = post.linkTitle ?: targetUrl,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Reaction & comment/share counts
            val totalReactions = post.reactionCounts.values.sum()
            val commentCount = post.comments.size
            if (totalReactions > 0 || commentCount > 0 || post.shareCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (totalReactions > 0) {
                        val topTypes = post.reactionCounts.entries
                            .filter { it.value > 0 }
                            .sortedByDescending { it.value }
                            .take(3)
                            .map { it.key }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            topTypes.forEach { reactionType ->
                                ReactionBadgeIcon(reaction = reactionType, size = 18.dp)
                            }
                            Text(
                                text = formatCompactCount(totalReactions),
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.TextSecondary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(FbSpacing.Sm)) {
                        if (commentCount > 0) {
                            Text(
                                text = "$commentCount ${if (commentCount == 1) "comment" else "comments"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.TextSecondary,
                                modifier = Modifier.clickable { onCommentClick() }
                            )
                        }
                        if (post.shareCount > 0) {
                            Text(
                                text = "${post.shareCount} ${if (post.shareCount == 1) "share" else "shares"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.TextSecondary
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = FbColors.Divider,
                modifier = Modifier.padding(horizontal = FbSpacing.Sm)
            )

            // Action row: Like (with long-press / picker trigger) · Comment · Share
            Box(modifier = Modifier.fillMaxWidth()) {
                if (showReactionPicker) {
                    ReactionPickerPopup(
                        onSelectReaction = { selected ->
                            showReactionPicker = false
                            onReact(selected)
                        },
                        onDismiss = { showReactionPicker = false }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FbSpacing.Xxs, vertical = FbSpacing.Xxs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeReaction = post.viewerReaction
                    val likeColor = activeReaction?.let { reactionColor(it) } ?: FbColors.TextSecondary
                    val likeLabel = activeReaction?.label ?: "Like"

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(
                                onClick = {
                                    onReact(if (activeReaction != null) null else ReactionType.LIKE)
                                },
                                onLongClick = { showReactionPicker = true }
                            )
                            .padding(vertical = FbSpacing.Xs)
                            .testTag("post_like_${post.id}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeReaction != null) {
                            ReactionBadgeIcon(reaction = activeReaction, size = 18.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.ThumbUp,
                                contentDescription = null,
                                tint = likeColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = likeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = likeColor
                        )
                    }

                    // Dedicated quiet picker trigger for accessible tap selection
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showReactionPicker = !showReactionPicker }
                            .padding(horizontal = 6.dp, vertical = FbSpacing.Xs)
                            .testTag("post_reaction_picker_trigger_${post.id}")
                            .semantics { contentDescription = "More reactions" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mood,
                            contentDescription = "Choose reaction",
                            tint = FbColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onCommentClick() }
                            .padding(vertical = FbSpacing.Xs)
                            .testTag("post_comment_${post.id}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Comment,
                            contentDescription = null,
                            tint = FbColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Comment",
                            style = MaterialTheme.typography.labelLarge,
                            color = FbColors.TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onShareClick() }
                            .padding(vertical = FbSpacing.Xs)
                            .testTag("post_share_${post.id}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            tint = FbColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Share",
                            style = MaterialTheme.typography.labelLarge,
                            color = FbColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReactionPickerPopup(
    onSelectReaction: (ReactionType) -> Unit,
    onDismiss: () -> Unit
) {
    Popup(
        alignment = Alignment.TopStart,
        onDismissRequest = onDismiss
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = FbColors.Surface,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, FbColors.Divider),
            modifier = Modifier
                .padding(start = FbSpacing.Sm)
                .testTag("reaction_picker_popup")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = FbSpacing.Xs, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReactionType.entries.forEach { reaction ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectReaction(reaction) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("reaction_option_${reaction.name.lowercase()}")
                            .semantics { contentDescription = reaction.label }
                    ) {
                        ReactionBadgeIcon(reaction = reaction, size = 28.dp)
                        Text(
                            text = reaction.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = FbColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReactionBadgeIcon(
    reaction: ReactionType,
    size: Dp = 18.dp
) {
    val bgColor = reactionColor(reaction)
    val icon: ImageVector = when (reaction) {
        ReactionType.LIKE -> Icons.Filled.ThumbUp
        ReactionType.LOVE -> Icons.Filled.Favorite
        ReactionType.CARE -> Icons.Filled.Favorite
        ReactionType.HAHA -> Icons.Filled.SentimentVerySatisfied
        ReactionType.WOW -> Icons.Filled.Mood
        ReactionType.SAD -> Icons.Filled.SentimentDissatisfied
        ReactionType.ANGRY -> Icons.Filled.Whatshot
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = reaction.label,
            tint = Color.White,
            modifier = Modifier.size(size * 0.62f)
        )
    }
}

fun reactionColor(reaction: ReactionType): Color = when (reaction) {
    ReactionType.LIKE -> FbColors.ReactionLike
    ReactionType.LOVE -> FbColors.ReactionLove
    ReactionType.CARE -> FbColors.ReactionWarm
    ReactionType.HAHA -> FbColors.ReactionWarm
    ReactionType.WOW -> FbColors.ReactionWarm
    ReactionType.SAD -> FbColors.ReactionWarm
    ReactionType.ANGRY -> FbColors.ReactionAngry
}

fun formatCompactCount(count: Int): String {
    return when {
        count >= 1_000_000 -> "${"%.1f".format(count / 1_000_000.0)}M"
        count >= 1_000 -> "${"%.1f".format(count / 1_000.0)}K"
        else -> count.toString()
    }
}

private fun extractReadableDomain(url: String): String {
    if (url.isBlank()) return ""
    return try {
        val parsed = Uri.parse(url)
        val host = parsed.host?.lowercase().orEmpty()
        if ((host == "l.facebook.com" || host == "lm.facebook.com") && !parsed.getQueryParameter("u").isNullOrBlank()) {
            Uri.parse(parsed.getQueryParameter("u")).host.orEmpty().removePrefix("www.")
        } else {
            host.removePrefix("www.")
        }
    } catch (_: Exception) {
        ""
    }
}
