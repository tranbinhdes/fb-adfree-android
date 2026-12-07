package com.fb.adfree.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fb.adfree.BuildConfig
import com.fb.adfree.ai.AdShieldStats
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.SavedAccount
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.ui.components.FbAvatar
import com.fb.adfree.ui.components.FeedPostCard
import com.fb.adfree.ui.components.MediaAsyncImage
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing
import com.fb.adfree.update.UpdateManifest
import com.fb.adfree.update.UpdateUiState

private enum class ProfileSubTab {
    POSTS, ABOUT, PHOTOS
}

@Composable
fun ProfileScreen(
    profile: UserProfile,
    isViewer: Boolean,
    allPosts: List<FeedPost>,
    adShieldStats: AdShieldStats,
    updateUiState: UpdateUiState,
    defaultManifestUrl: String,
    mediaImageLoader: MediaImageLoader?,
    onBack: (() -> Unit)?,
    onUpdateBio: (String) -> Unit,
    onComposeClick: () -> Unit,
    onAuthorClick: (String) -> Unit,
    onGroupClick: (String) -> Unit,
    onReact: (postId: String, reaction: ReactionType?) -> Unit,
    onCommentClick: (postId: String) -> Unit,
    onShareClick: (postId: String) -> Unit,
    onLinkClick: (String) -> Unit,
    onReportAsAd: (postId: String) -> Unit = {},
    onResetAiAdaptation: () -> Unit = {},
    onCheckForUpdates: (manifestUrl: String) -> Unit,
    onDownloadAndInstall: (UpdateManifest) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onRetryInstall: () -> Unit,
    savedAccounts: List<SavedAccount> = emptyList(),
    activeAccountKey: String? = null,
    onSwitchAccount: (String) -> Unit = {},
    onAddAccountClick: () -> Unit = {},
    onOpenAccountSwitcher: () -> Unit = {},
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable(profile.id) { mutableStateOf(ProfileSubTab.POSTS) }
    var showEditBioDialog by remember { mutableStateOf(false) }
    var bioDraft by remember(profile.bio) { mutableStateOf(profile.bio) }
    var manifestUrlInput by rememberSaveable { mutableStateOf(defaultManifestUrl) }

    val profilePosts = remember(allPosts, profile.id) {
        allPosts.filter { it.authorId == profile.id }
    }
    val photoPosts = remember(profilePosts) {
        profilePosts.filter { it.mediaImageUrl != null || it.mediaAccentColorHex != null }
    }

    if (showEditBioDialog) {
        Dialog(
            onDismissRequest = { showEditBioDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = FbColors.Surface,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .padding(horizontal = FbSpacing.Xl)
                    .widthIn(min = 280.dp, max = 380.dp)
                    .fillMaxWidth()
                    .testTag("edit_bio_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(FbSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
                ) {
                    Text(
                        text = "Edit bio",
                        style = MaterialTheme.typography.titleLarge
                    )
                    OutlinedTextField(
                        value = bioDraft,
                        onValueChange = { bioDraft = it },
                        label = { Text("Bio") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_bio_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showEditBioDialog = false }) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(FbSpacing.Xs))
                        Button(
                            onClick = {
                                onUpdateBio(bioDraft)
                                showEditBioDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                            modifier = Modifier.testTag("edit_bio_save")
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FbColors.Canvas)
            .testTag("profile_screen")
    ) {
        if (onBack != null) {
            Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FbSpacing.Xs, vertical = FbSpacing.Xxs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            HorizontalDivider(color = FbColors.Divider)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("profile_list"),
            verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
            contentPadding = PaddingValues(bottom = FbSpacing.Xl)
        ) {
            // Cover + Avatar + Name + Bio
            item(key = "profile_header") {
                Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .background(Color(profile.coverColorHex))
                        ) {
                            if (!profile.coverUrl.isNullOrBlank()) {
                                MediaAsyncImage(
                                    url = profile.coverUrl,
                                    aspectRatio = 2.0f,
                                    accentColorHex = profile.coverColorHex,
                                    caption = null,
                                    mediaImageLoader = mediaImageLoader,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FbSpacing.Md)
                        ) {
                            Box(
                                modifier = Modifier
                                    .offset(y = (-36).dp)
                                    .size(88.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .padding(4.dp)
                            ) {
                                FbAvatar(
                                    initials = profile.avatarInitials,
                                    colorHex = profile.avatarColorHex,
                                    avatarUrl = profile.avatarUrl,
                                    mediaImageLoader = mediaImageLoader,
                                    size = 80.dp
                                )
                            }

                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.headlineMedium,
                                modifier = Modifier
                                    .offset(y = (-24).dp)
                                    .testTag("profile_header_name")
                            )
                            Text(
                                text = "${profile.friendsCount} friends",
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.TextSecondary,
                                modifier = Modifier.offset(y = (-20).dp)
                            )

                            if (profile.bio.isNotBlank()) {
                                Text(
                                    text = profile.bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .offset(y = (-12).dp)
                                        .testTag("profile_bio_text")
                                )
                            }

                            if (isViewer) {
                                OutlinedButton(
                                    onClick = {
                                        bioDraft = profile.bio
                                        showEditBioDialog = true
                                    },
                                    border = BorderStroke(1.dp, FbColors.Divider),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = FbSpacing.Sm)
                                        .testTag("profile_edit_bio_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        tint = FbColors.TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Edit bio", color = FbColors.TextPrimary)
                                }
                            }
                        }

                        HorizontalDivider(color = FbColors.Divider)

                        // Sub-tabs: Posts / About / Photos
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            ProfileSubTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val label = when (tab) {
                                    ProfileSubTab.POSTS -> "Posts"
                                    ProfileSubTab.ABOUT -> "About"
                                    ProfileSubTab.PHOTOS -> "Photos"
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) FbColors.Blue else FbColors.TextSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (selected) FbColors.BlueTint else Color.Transparent)
                                        .clickable { activeTab = tab }
                                        .padding(horizontal = FbSpacing.Sm, vertical = 6.dp)
                                        .testTag("profile_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Tab content directly below Posts / About / Photos bar
            when (activeTab) {
                ProfileSubTab.POSTS -> {
                    if (isViewer) {
                        item(key = "profile_quick_compose") {
                            Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(FbSpacing.Sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                                ) {
                                    FbAvatar(
                                        initials = profile.avatarInitials,
                                        colorHex = profile.avatarColorHex,
                                        avatarUrl = profile.avatarUrl,
                                        mediaImageLoader = mediaImageLoader,
                                        size = 36.dp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(FbColors.InputFill)
                                            .clickable { onComposeClick() }
                                            .padding(horizontal = FbSpacing.Md),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = "What's on your mind?",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = FbColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (profilePosts.isEmpty()) {
                        item(key = "profile_posts_empty") {
                            Surface(color = FbColors.Surface, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "No posts yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = FbColors.TextSecondary,
                                    modifier = Modifier.padding(FbSpacing.Md)
                                )
                            }
                        }
                    } else {
                        items(profilePosts, key = { "prof_${it.id}" }) { post ->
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

                ProfileSubTab.ABOUT -> {
                    item(key = "profile_about_section") {
                        Surface(
                            color = FbColors.Surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_about_content")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(FbSpacing.Md),
                                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
                            ) {
                                Text(
                                    text = "Details",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (profile.workplace.isNotBlank()) {
                                    AboutInfoRow(
                                        icon = Icons.Outlined.WorkOutline,
                                        text = "Works at ${profile.workplace}"
                                    )
                                }
                                if (profile.city.isNotBlank()) {
                                    AboutInfoRow(
                                        icon = Icons.Outlined.LocationOn,
                                        text = "Lives in ${profile.city}"
                                    )
                                }
                                AboutInfoRow(
                                    icon = Icons.Outlined.People,
                                    text = if (!isViewer && profile.mutualFriendsCount > 0) {
                                        "${profile.friendsCount} friends (${profile.mutualFriendsCount} mutual)"
                                    } else {
                                        "${profile.friendsCount} friends"
                                    }
                                )
                            }
                        }
                    }
                }

                ProfileSubTab.PHOTOS -> {
                    item(key = "profile_photos_section") {
                        Surface(
                            color = FbColors.Surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_photos_content")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(FbSpacing.Md),
                                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
                            ) {
                                Text(
                                    text = "Photos",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (photoPosts.isEmpty()) {
                                    Text(
                                        text = "No photos shared yet",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = FbColors.TextSecondary
                                    )
                                } else {
                                    photoPosts.chunked(3).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xxs)
                                        ) {
                                            rowItems.forEach { photoPost ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .border(1.dp, FbColors.Divider, RoundedCornerShape(8.dp))
                                                        .clickable { onCommentClick(photoPost.id) }
                                                ) {
                                                    MediaAsyncImage(
                                                        url = photoPost.mediaImageUrl,
                                                        aspectRatio = 1f,
                                                        accentColorHex = photoPost.mediaAccentColorHex,
                                                        caption = photoPost.mediaCaption,
                                                        mediaImageLoader = mediaImageLoader,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isViewer) {
                // Local AI Ad Shield Summary Card
                item(key = "ad_shield_summary") {
                    Surface(
                        color = FbColors.Surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_ad_shield_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(FbSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = FbColors.OnlineGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "On-device AI Ad Shield",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = "${adShieldStats.blockedCount} sponsored items blocked out of ${adShieldStats.totalScanned} scanned",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FbColors.TextPrimary
                            )
                            Text(
                                text = "Feed: ${adShieldStats.feedBlockedCount} · Stories: ${adShieldStats.storiesBlockedCount} · Reels: ${adShieldStats.reelsBlockedCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.TextSecondary
                            )
                            Text(
                                text = "Learned on-device patterns: ${adShieldStats.learnedSamplesCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = FbColors.TextPrimary,
                                modifier = Modifier.testTag("ad_shield_learned_count")
                            )
                            adShieldStats.lastBlockedReasons.take(3).forEach { reason ->
                                Text(
                                    text = "• $reason",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FbColors.TextSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = onResetAiAdaptation,
                                border = BorderStroke(1.dp, FbColors.Divider),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ad_shield_reset_learning_btn")
                            ) {
                                Text("Reset AI learning", color = FbColors.TextPrimary)
                            }
                        }
                    }
                }

                // In-App Self-Update Card
                item(key = "self_update_card") {
                    SelfUpdateCard(
                        manifestUrlInput = manifestUrlInput,
                        onManifestUrlChange = { manifestUrlInput = it },
                        updateUiState = updateUiState,
                        onCheckForUpdates = { onCheckForUpdates(manifestUrlInput) },
                        onDownloadAndInstall = onDownloadAndInstall,
                        onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                        onRetryInstall = onRetryInstall
                    )
                }
            }

            if (isViewer) {
                item(key = "account_switcher_section") {
                    Surface(
                        color = FbColors.Surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_accounts_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(FbSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.People,
                                        contentDescription = null,
                                        tint = FbColors.Blue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Chuyển đổi tài khoản (${savedAccounts.size.coerceAtLeast(1)})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                TextButton(
                                    onClick = onOpenAccountSwitcher,
                                    modifier = Modifier.testTag("profile_open_switcher_btn")
                                ) {
                                    Text("Mở danh sách", color = FbColors.Blue)
                                }
                            }
                            savedAccounts.take(4).forEach { acc ->
                                val isCurrent = acc.accountKey == activeAccountKey
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isCurrent) FbColors.BlueTint else FbColors.Canvas)
                                        .clickable(enabled = !isCurrent) { onSwitchAccount(acc.accountKey) }
                                        .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Xs)
                                        .testTag("profile_switch_${acc.accountKey}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = acc.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = FbColors.TextPrimary
                                        )
                                        Text(
                                            text = "ID: ${acc.userId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FbColors.TextSecondary
                                        )
                                    }
                                    Text(
                                        text = if (isCurrent) "Đang dùng" else "Chuyển",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isCurrent) FbColors.OnlineGreen else FbColors.Blue
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                            ) {
                                Button(
                                    onClick = onAddAccountClick,
                                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_add_account_btn")
                                ) {
                                    Text("+ Thêm tài khoản")
                                }
                                OutlinedButton(
                                    onClick = onLogout,
                                    border = BorderStroke(1.dp, FbColors.Divider),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_logout_btn")
                                ) {
                                    Text(
                                        text = "Đăng xuất",
                                        color = FbColors.ErrorRed,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = FbColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun SelfUpdateCard(
    manifestUrlInput: String,
    onManifestUrlChange: (String) -> Unit,
    updateUiState: UpdateUiState,
    onCheckForUpdates: () -> Unit,
    onDownloadAndInstall: (UpdateManifest) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onRetryInstall: () -> Unit
) {
    Surface(
        color = FbColors.Surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_self_update_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(FbSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = FbColors.Blue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "App updates",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = "Current version ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelMedium,
                color = FbColors.TextSecondary
            )

            OutlinedTextField(
                value = manifestUrlInput,
                onValueChange = onManifestUrlChange,
                label = { Text("Update manifest URL") },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("update_manifest_url_input")
            )

            Button(
                onClick = onCheckForUpdates,
                enabled = updateUiState !is UpdateUiState.Checking && updateUiState !is UpdateUiState.Downloading,
                colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("update_check_btn")
            ) {
                Text("Check for updates")
            }

            when (updateUiState) {
                UpdateUiState.Idle -> {
                    Text(
                        text = "Ready to check for updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextSecondary
                    )
                }

                UpdateUiState.Checking -> {
                    LinearProgressIndicator(
                        color = FbColors.Blue,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Checking for updates...",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextSecondary
                    )
                }

                UpdateUiState.UpToDate -> {
                    Text(
                        text = "You are on the latest version",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.OnlineGreen,
                        modifier = Modifier.testTag("update_uptodate_text")
                    )
                }

                is UpdateUiState.Available -> {
                    val manifest = updateUiState.manifest
                    Surface(
                        color = FbColors.BlueTint,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(FbSpacing.Sm),
                            verticalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                        ) {
                            Text(
                                text = "Update available: ${manifest.versionName} (code ${manifest.versionCode})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (manifest.releaseNotes.isNotBlank()) {
                                Text(
                                    text = manifest.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FbColors.TextSecondary
                                )
                            }
                            Button(
                                onClick = { onDownloadAndInstall(manifest) },
                                colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_download_btn")
                            ) {
                                Text("Download & install")
                            }
                        }
                    }
                }

                is UpdateUiState.Downloading -> {
                    LinearProgressIndicator(
                        progress = { (updateUiState.progressPercent.coerceIn(0, 100)) / 100f },
                        color = FbColors.Blue,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Downloading update ${updateUiState.progressPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = FbColors.TextSecondary
                    )
                }

                is UpdateUiState.PermissionRequired -> {
                    Text(
                        text = "Allow app installs from this source to install ${updateUiState.manifest.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs)
                    ) {
                        OutlinedButton(
                            onClick = onOpenInstallPermissionSettings,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("update_grant_permission_btn")
                        ) {
                            Text("Grant install permission")
                        }
                        Button(
                            onClick = onRetryInstall,
                            colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("update_retry_install_btn")
                        ) {
                            Text("Retry install")
                        }
                    }
                }

                is UpdateUiState.InstallLaunched -> {
                    Text(
                        text = "Installer launched for ${updateUiState.apkFile.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.OnlineGreen,
                        modifier = Modifier.testTag("update_launched_text")
                    )
                }

                is UpdateUiState.Error -> {
                    Text(
                        text = updateUiState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = FbColors.ErrorRed,
                        modifier = Modifier.testTag("update_error_text")
                    )
                }
            }
        }
    }
}
