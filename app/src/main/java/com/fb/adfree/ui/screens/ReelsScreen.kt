package com.fb.adfree.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.components.FbAvatar
import com.fb.adfree.ui.components.formatCompactCount
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun ReelsScreen(
    reels: List<ReelItem>,
    isOnline: Boolean,
    mediaImageLoader: MediaImageLoader?,
    onToggleLike: (reelId: String) -> Unit,
    onCommentClick: (reelId: String) -> Unit,
    onShareClick: (ReelItem) -> Unit,
    onCreatorClick: (creatorId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.DarkCanvas)
            .testTag("reels_screen")
    ) {
        if (reels.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(FbSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
            ) {
                Text(
                    text = "No reels available",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = "Sponsored reels are filtered locally",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            return
        }

        val pagerState = rememberPagerState(pageCount = { reels.size })
        VerticalPager(
            state = pagerState,
            key = { index -> reels[index].id },
            modifier = Modifier
                .fillMaxSize()
                .testTag("reels_pager")
        ) { page ->
            val reel = reels[page]
            ReelPageCard(
                reel = reel,
                isOnline = isOnline,
                mediaImageLoader = mediaImageLoader,
                onToggleLike = { onToggleLike(reel.id) },
                onCommentClick = { onCommentClick(reel.id) },
                onShareClick = { onShareClick(reel) },
                onCreatorClick = { onCreatorClick(reel.creatorId) }
            )
        }
    }
}

@Composable
private fun ReelPageCard(
    reel: ReelItem,
    isOnline: Boolean,
    mediaImageLoader: MediaImageLoader?,
    onToggleLike: () -> Unit,
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
    onCreatorClick: () -> Unit
) {
    var isPlaying by remember(reel.id) { mutableStateOf(true) }
    var isMuted by remember(reel.id) { mutableStateOf(false) }
    var scrubPosition by remember(reel.id) { mutableFloatStateOf(0.25f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(reel.previewColorHex))
            .testTag("reel_card_${reel.id}")
    ) {
        if (reel.videoUrl != null && isOnline) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setOnErrorListener { _, _, _ -> true }
                        setVideoURI(Uri.parse(reel.videoUrl))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                            if (isPlaying) start()
                        }
                    }
                },
                update = { view ->
                    if (isPlaying && !view.isPlaying) {
                        view.start()
                    } else if (!isPlaying && view.isPlaying) {
                        view.pause()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Crisp native Compose video preview card when offline or when videoUrl is null
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(FbSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable { isPlaying = !isPlaying }
                        .testTag("reel_play_toggle_${reel.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause reel" else "Play reel",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = if (isPlaying) "Playing preview" else "Paused",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        // Top controls (Play/Pause + Mute)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(FbSpacing.Md),
            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
        ) {
            IconButton(
                onClick = { isPlaying = !isPlaying },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("reel_header_play_${reel.id}")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = { isMuted = !isMuted },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("reel_mute_toggle_${reel.id}")
            ) {
                Icon(
                    imageVector = if (isMuted) {
                        Icons.AutoMirrored.Outlined.VolumeOff
                    } else {
                        Icons.AutoMirrored.Outlined.VolumeUp
                    },
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Right vertical action rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = FbSpacing.Sm, bottom = 84.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FbSpacing.Md)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleLike() }
                    .padding(FbSpacing.Xxs)
                    .testTag("reel_like_${reel.id}")
            ) {
                Icon(
                    imageVector = if (reel.isLikedByViewer) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Like reel",
                    tint = if (reel.isLikedByViewer) FbColors.ReactionLove else Color.White,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = formatCompactCount(reel.likeCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onCommentClick() }
                    .padding(FbSpacing.Xxs)
                    .testTag("reel_comment_${reel.id}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Comment,
                    contentDescription = "Comment on reel",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = formatCompactCount(reel.commentCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onShareClick() }
                    .padding(FbSpacing.Xxs)
                    .testTag("reel_share_${reel.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = "Share reel",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = formatCompactCount(reel.shareCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }

        // Bottom creator info + scrubber
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.4f))
                .padding(start = FbSpacing.Md, end = 76.dp, top = FbSpacing.Sm, bottom = FbSpacing.Xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable { onCreatorClick() }
                    .testTag("reel_creator_${reel.id}")
            ) {
                FbAvatar(
                    initials = reel.creatorInitials,
                    colorHex = reel.creatorAvatarColorHex,
                    mediaImageLoader = mediaImageLoader,
                    size = 36.dp
                )
                Spacer(modifier = Modifier.width(FbSpacing.Xs))
                Text(
                    text = reel.creatorName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.height(FbSpacing.Xxs))
            Text(
                text = reel.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(FbSpacing.Xxs))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = reel.audioTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = FbSpacing.Xxs)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp)
                        .pointerInput(reel.id) {
                            detectTapGestures { offset ->
                                if (size.width > 0) {
                                    scrubPosition = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                }
                            }
                        }
                        .testTag("reel_scrubber_${reel.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    LinearProgressIndicator(
                        progress = { scrubPosition },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.28f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
                Spacer(modifier = Modifier.width(FbSpacing.Xs))
                val currentSec = (scrubPosition * reel.durationSeconds).toInt()
                Text(
                    text = "${formatSeconds(currentSec)} / ${formatSeconds(reel.durationSeconds)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}

private fun formatSeconds(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    val mins = s / 60
    val rem = s % 60
    return "$mins:${rem.toString().padStart(2, '0')}"
}
