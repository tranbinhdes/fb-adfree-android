package com.fb.adfree.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.components.FbAvatar
import com.fb.adfree.ui.components.MediaAsyncImage
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun StoryViewerScreen(
    stories: List<StoryBucket>,
    initialBucketId: String,
    mediaImageLoader: MediaImageLoader?,
    onBucketViewed: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    onSendReply: (bucket: StoryBucket, replyText: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val startIndex = remember(stories, initialBucketId) {
        stories.indexOfFirst { it.id == initialBucketId }.coerceAtLeast(0)
    }
    var bucketIndex by remember(initialBucketId) { mutableIntStateOf(startIndex) }
    var slideIndex by remember(initialBucketId) { mutableIntStateOf(0) }
    var replyDraft by remember { mutableStateOf("") }

    val activeBucket = stories.getOrNull(bucketIndex)
    if (activeBucket == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val slides = activeBucket.slides
    val activeSlide = slides.getOrNull(slideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0)))

    LaunchedEffect(activeBucket.id) {
        onBucketViewed(activeBucket.id)
    }

    fun goNext() {
        if (slideIndex + 1 < slides.size) {
            slideIndex += 1
        } else if (bucketIndex + 1 < stories.size) {
            bucketIndex += 1
            slideIndex = 0
        } else {
            onClose()
        }
    }

    fun goPrev() {
        if (slideIndex > 0) {
            slideIndex -= 1
        } else if (bucketIndex > 0) {
            bucketIndex -= 1
            val prevSlides = stories[bucketIndex].slides
            slideIndex = (prevSlides.size - 1).coerceAtLeast(0)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.DarkCanvas)
            .testTag("story_viewer_screen")
    ) {
        // Slide canvas
        if (activeSlide != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(activeSlide.backgroundColorHex)),
                contentAlignment = Alignment.Center
            ) {
                if (!activeSlide.imageUrl.isNullOrBlank()) {
                    MediaAsyncImage(
                        url = activeSlide.imageUrl,
                        aspectRatio = 0.75f,
                        accentColorHex = activeSlide.backgroundColorHex,
                        caption = null,
                        mediaImageLoader = mediaImageLoader,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text(
                    text = activeSlide.textOverlay,
                    color = Color.White,
                    fontSize = 22.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = FbSpacing.Xl)
                        .testTag("story_slide_text")
                )
            }
        }

        // Left / right tap zones (placed behind top header and bottom reply input)
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { goPrev() }
                    .testTag("story_tap_prev")
            )
            Box(
                modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { goNext() }
                    .testTag("story_tap_next")
            )
        }

        // Segmented progress + author header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                slides.forEachIndexed { idx, _ ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (idx <= slideIndex) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                    )
                }
            }
            Spacer(modifier = Modifier.height(FbSpacing.Sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        onClose()
                        onAuthorClick(activeBucket.authorId)
                    }
                ) {
                    FbAvatar(
                        initials = activeBucket.authorInitials,
                        colorHex = activeBucket.authorAvatarColorHex,
                        mediaImageLoader = mediaImageLoader,
                        size = 36.dp
                    )
                    Spacer(modifier = Modifier.width(FbSpacing.Xs))
                    Column {
                        Text(
                            text = activeBucket.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        if (activeSlide != null) {
                            Text(
                                text = activeSlide.timestampLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("story_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close story",
                        tint = Color.White
                    )
                }
            }
        }

        // Bottom reply bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
        ) {
            OutlinedTextField(
                value = replyDraft,
                onValueChange = { replyDraft = it },
                placeholder = { Text("Send message", color = Color.White.copy(alpha = 0.7f)) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.6f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("story_reply_input")
            )
            IconButton(
                onClick = {
                    val trimmed = replyDraft.trim()
                    if (trimmed.isNotEmpty()) {
                        onSendReply(activeBucket, trimmed)
                        replyDraft = ""
                    }
                },
                enabled = replyDraft.isNotBlank(),
                modifier = Modifier.testTag("story_reply_send")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send reply",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
