@file:OptIn(ExperimentalMaterial3Api::class)

package com.fb.adfree.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fb.adfree.domain.CommentItem
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun CommentsBottomSheet(
    title: String,
    comments: List<CommentItem>,
    mediaImageLoader: MediaImageLoader?,
    allowRepliesAndLikes: Boolean,
    onAddComment: (text: String, parentCommentId: String?) -> Unit,
    onLikeComment: (String) -> Unit,
    onDeleteComment: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var commentDraft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<CommentItem?>(null) }

    val topLevelComments = remember(comments) {
        comments.filter { it.parentCommentId == null }
    }
    val repliesByParent = remember(comments) {
        comments.filter { it.parentCommentId != null }.groupBy { it.parentCommentId }
    }

    fun submitComment() {
        val trimmed = commentDraft.trim()
        if (trimmed.isNotEmpty()) {
            onAddComment(trimmed, replyTarget?.id)
            commentDraft = ""
            replyTarget = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FbColors.Surface,
        modifier = Modifier.testTag("comments_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 440.dp)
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
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = comments.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = FbColors.TextSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("comments_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close comments"
                    )
                }
            }
            HorizontalDivider(color = FbColors.Divider)

            if (comments.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(FbSpacing.Xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "No comments yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = FbColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(FbSpacing.Xxs))
                    Text(
                        text = "Be the first to share a thought",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = FbSpacing.Md)
                        .testTag("comments_list"),
                    verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
                ) {
                    item { Spacer(modifier = Modifier.height(FbSpacing.Xxs)) }
                    items(topLevelComments, key = { it.id }) { comment ->
                        CommentRowItem(
                            comment = comment,
                            isReply = false,
                            allowRepliesAndLikes = allowRepliesAndLikes,
                            mediaImageLoader = mediaImageLoader,
                            onAuthorClick = onAuthorClick,
                            onLike = { onLikeComment(comment.id) },
                            onReply = { replyTarget = comment },
                            onDelete = { onDeleteComment(comment.id) }
                        )
                        val childReplies = repliesByParent[comment.id].orEmpty()
                        childReplies.forEach { reply ->
                            Spacer(modifier = Modifier.height(FbSpacing.Xs))
                            CommentRowItem(
                                comment = reply,
                                isReply = true,
                                allowRepliesAndLikes = allowRepliesAndLikes,
                                mediaImageLoader = mediaImageLoader,
                                onAuthorClick = onAuthorClick,
                                onLike = { onLikeComment(reply.id) },
                                onReply = { replyTarget = comment },
                                onDelete = { onDeleteComment(reply.id) }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(FbSpacing.Xs)) }
                }
            }

            HorizontalDivider(color = FbColors.Divider)

            replyTarget?.let { target ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FbColors.InputFill)
                        .padding(horizontal = FbSpacing.Md, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Replying to ${target.authorName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextSecondary
                    )
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelMedium,
                        color = FbColors.Blue,
                        modifier = Modifier.clickable { replyTarget = null }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
            ) {
                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = { commentDraft = it },
                    placeholder = { Text("Write a comment") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitComment() }),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_input")
                )
                IconButton(
                    onClick = { submitComment() },
                    enabled = commentDraft.isNotBlank(),
                    modifier = Modifier.testTag("comment_send")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send comment",
                        tint = if (commentDraft.isNotBlank()) FbColors.Blue else FbColors.TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentRowItem(
    comment: CommentItem,
    isReply: Boolean,
    allowRepliesAndLikes: Boolean,
    mediaImageLoader: MediaImageLoader?,
    onAuthorClick: (String) -> Unit,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 36.dp else 0.dp)
            .testTag("comment_item_${comment.id}"),
        verticalAlignment = Alignment.Top
    ) {
        FbAvatar(
            initials = comment.authorInitials,
            colorHex = comment.authorAvatarColorHex,
            mediaImageLoader = mediaImageLoader,
            size = if (isReply) 28.dp else 34.dp,
            modifier = Modifier.clickable { onAuthorClick(comment.authorId) }
        )
        Spacer(modifier = Modifier.width(FbSpacing.Xs))
        Column(modifier = Modifier.weight(1f)) {
            Surface(
                color = FbColors.InputFill,
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Xs)) {
                    Text(
                        text = comment.authorName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onAuthorClick(comment.authorId) }
                    )
                    Text(
                        text = comment.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Row(
                modifier = Modifier.padding(start = FbSpacing.Xs, top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = comment.timestampLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = FbColors.TextSecondary,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                if (allowRepliesAndLikes) {
                    val likeLabel = if (comment.likeCount > 0) "Like (${comment.likeCount})" else "Like"
                    Text(
                        text = likeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (comment.isLikedByViewer) FbColors.Blue else FbColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onLike() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("comment_like_${comment.id}")
                    )
                    Text(
                        text = "Reply",
                        style = MaterialTheme.typography.labelMedium,
                        color = FbColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onReply() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("comment_reply_${comment.id}")
                    )
                    if (comment.isViewerAuthor) {
                        Text(
                            text = "Delete",
                            style = MaterialTheme.typography.labelMedium,
                            color = FbColors.ErrorRed,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onDelete() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("comment_delete_${comment.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ShareBottomSheet(
    post: FeedPost,
    onShareToFeed: () -> Unit,
    onCopyLink: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FbColors.Surface,
        modifier = Modifier.testTag("share_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Share post",
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("share_close")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close share")
                }
            }

            Surface(
                color = FbColors.InputFill,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, FbColors.Divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(FbSpacing.Sm)) {
                    Text(
                        text = post.authorName,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = post.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onShareToFeed,
                colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_to_feed_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(FbSpacing.Xs))
                Text("Share now to feed")
            }

            OutlinedButton(
                onClick = onCopyLink,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, FbColors.Divider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_copy_link_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = FbColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(FbSpacing.Xs))
                Text("Copy link", color = FbColors.TextPrimary)
            }
            Spacer(modifier = Modifier.height(FbSpacing.Sm))
        }
    }
}

@Composable
fun CreatePostSheet(
    viewer: UserProfile,
    targetGroup: GroupInfo?,
    mediaImageLoader: MediaImageLoader?,
    onPublish: (text: String, privacyLabel: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(if (targetGroup != null) "Public" else "Friends") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FbColors.Surface,
        modifier = Modifier.testTag("create_post_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
            verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("create_post_close")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close composer")
                }
                Text(
                    text = if (targetGroup != null) "Post in group" else "Create post",
                    style = MaterialTheme.typography.titleMedium
                )
                Button(
                    onClick = { onPublish(text, privacy) },
                    enabled = text.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("create_post_submit")
                ) {
                    Text("Post")
                }
            }
            HorizontalDivider(color = FbColors.Divider)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
            ) {
                FbAvatar(
                    initials = viewer.avatarInitials,
                    colorHex = viewer.avatarColorHex,
                    avatarUrl = viewer.avatarUrl,
                    mediaImageLoader = mediaImageLoader,
                    size = 40.dp
                )
                Column {
                    Text(
                        text = if (targetGroup != null) "${viewer.name} > ${targetGroup.name}" else viewer.name,
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (targetGroup == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)) {
                            listOf("Friends", "Public", "Only me").forEach { option ->
                                val selected = privacy == option
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) FbColors.Blue else FbColors.TextSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) FbColors.BlueTint else FbColors.InputFill)
                                        .clickable { privacy = option }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("What's on your mind?") },
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_post_input")
            )
            Spacer(modifier = Modifier.height(FbSpacing.Md))
        }
    }
}
