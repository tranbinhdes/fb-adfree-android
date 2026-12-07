package com.fb.adfree.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.SavedAccount
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.engine.FacebookHybridWebScreen
import com.fb.adfree.ui.components.CommentsBottomSheet
import com.fb.adfree.ui.components.CreatePostSheet
import com.fb.adfree.ui.components.ShareBottomSheet
import com.fb.adfree.ui.screens.FeedScreen
import com.fb.adfree.ui.screens.GroupsScreen
import com.fb.adfree.ui.screens.LoginScreen
import com.fb.adfree.ui.screens.NotificationsScreen
import com.fb.adfree.ui.screens.ProfileScreen
import com.fb.adfree.ui.screens.ReelsScreen
import com.fb.adfree.ui.screens.SearchScreen
import com.fb.adfree.ui.screens.StoryViewerScreen
import com.fb.adfree.ui.theme.FbAdFreeTheme
import com.fb.adfree.ui.theme.FbColors
import com.fb.adfree.ui.theme.FbSpacing

@Composable
fun FacebookAppRoot(
    viewModel: FacebookAppViewModel,
    modifier: Modifier = Modifier
) {
    FbAdFreeTheme {
        val session by viewModel.sessionState.collectAsState()
        val savedAccounts by viewModel.savedAccounts.collectAsState()
        val isAddingAccount by viewModel.isAddingAccount.collectAsState()
        val isDirectWebLoginOpen by viewModel.isDirectWebLoginOpen.collectAsState()
        val loginState by viewModel.loginState.collectAsState()
        val isCheckpointTripped by viewModel.isCheckpointTripped.collectAsState()
        val checkpointMessage by viewModel.checkpointMessage.collectAsState()

        when {
            isDirectWebLoginOpen -> {
                FacebookHybridWebScreen(
                    viewModel = viewModel,
                    authenticatedSession = null,
                    isDirectLoginMode = true,
                    modifier = modifier
                )
            }

            session is AuthSession.LoggedOut || isAddingAccount -> {
                BackHandler(enabled = isAddingAccount && session !is AuthSession.LoggedOut) {
                    viewModel.cancelAddAccount()
                }
                LoginScreen(
                    loginState = loginState,
                    isCheckpointTripped = isCheckpointTripped,
                    checkpointMessage = checkpointMessage,
                    savedAccounts = savedAccounts,
                    isAddingAccount = isAddingAccount && session !is AuthSession.LoggedOut,
                    onSwitchToSavedAccount = viewModel::switchToAccount,
                    onRemoveSavedAccount = viewModel::removeSavedAccount,
                    onCancelAddAccount = viewModel::cancelAddAccount,
                    onLoginClick = viewModel::loginWithCredentials,
                    onSubmitTwoFactor = viewModel::submitTwoFactorCode,
                    onCancelTwoFactor = viewModel::cancelTwoFactor,
                    onLoginWithCookieFields = viewModel::loginWithCookieFields,
                    onResetCheckpointAndLogout = viewModel::resetCheckpointAndLogout,
                    onDirectWebLoginClick = viewModel::openDirectFacebookWebLogin,
                    modifier = modifier
                )
            }

            session is AuthSession.Authenticated && viewModel.useHybridWebEngine -> {
                FacebookHybridWebScreen(
                    viewModel = viewModel,
                    authenticatedSession = session as AuthSession.Authenticated,
                    isDirectLoginMode = false,
                    modifier = modifier
                )
            }

            else -> {
                MainShell(
                    viewModel = viewModel,
                    modifier = modifier
                )
            }
        }
    }
}

@Composable
private fun MainShell(
    viewModel: FacebookAppViewModel,
    modifier: Modifier = Modifier
) {
    val session by viewModel.sessionState.collectAsState()
    val savedAccounts by viewModel.savedAccounts.collectAsState()
    val showAccountSwitcher by viewModel.showAccountSwitcher.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val activeAccountKey = SavedAccount.keyForSession(session)
    val viewer by viewModel.viewerProfile.collectAsState()
    val feedPosts by viewModel.feedPosts.collectAsState()
    val stories by viewModel.stories.collectAsState()
    val seenStoryIds by viewModel.seenStoryIds.collectAsState()
    val reels by viewModel.reels.collectAsState()
    val notifications by viewModel.notifications.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val adShieldStats by viewModel.adShieldStats.collectAsState()
    val isOfflineBannerVisible by viewModel.isOfflineBannerVisible.collectAsState()
    val isCheckpointTripped by viewModel.isCheckpointTripped.collectAsState()
    val checkpointMessage by viewModel.checkpointMessage.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val updateUiState by viewModel.updateUiState.collectAsState()

    val selectedProfileId by viewModel.selectedProfileId.collectAsState()
    val activeStoryBucketId by viewModel.activeStoryBucketId.collectAsState()
    val activeGroupId by viewModel.activeGroupId.collectAsState()
    val isSearchOpen by viewModel.isSearchOpen.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchFilter by viewModel.searchFilter.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()

    val commentsTargetPostId by viewModel.commentsTargetPostId.collectAsState()
    val commentsTargetReelId by viewModel.commentsTargetReelId.collectAsState()
    val shareTargetPostId by viewModel.shareTargetPostId.collectAsState()
    val showCreatePostSheet by viewModel.showCreatePostSheet.collectAsState()
    val createPostTargetGroupId by viewModel.createPostTargetGroupId.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    // Handle hardware back cleanly for overlays & sheets
    BackHandler(
        enabled = activeStoryBucketId != null ||
            isSearchOpen ||
            selectedProfileId != null ||
            (currentTab == MainTab.GROUPS && activeGroupId != null)
    ) {
        when {
            activeStoryBucketId != null -> viewModel.closeStory()
            isSearchOpen -> viewModel.closeSearch()
            selectedProfileId != null -> viewModel.closeProfileOverlay()
            currentTab == MainTab.GROUPS && activeGroupId != null -> viewModel.closeGroupDetail()
        }
    }

    val unreadNotificationCount = remember(notifications) {
        notifications.count { !it.isRead }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = FbColors.Canvas,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (currentTab != MainTab.REELS) {
                        FacebookTopAppBar(
                            viewer = viewer,
                            onCreateClick = { viewModel.openCreatePost(null) },
                            onSearchClick = viewModel::openSearch,
                            onRefreshClick = viewModel::refreshAll,
                            onAccountSwitcherClick = viewModel::openAccountSwitcher
                        )
                    }
                    if (isCheckpointTripped) {
                        Surface(
                            color = FbColors.ErrorRed.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, FbColors.ErrorRed.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkpoint_breaker_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = checkpointMessage
                                        ?: "Checkpoint protection active: background requests paused.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FbColors.ErrorRed,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(FbSpacing.Xs))
                                OutlinedButton(
                                    onClick = viewModel::resetCheckpointAndLogout,
                                    border = BorderStroke(1.dp, FbColors.ErrorRed),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("checkpoint_reset_btn")
                                ) {
                                    Text("Reset & Log out", color = FbColors.ErrorRed)
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                FacebookBottomNavBar(
                    currentTab = currentTab,
                    unreadNotificationCount = unreadNotificationCount,
                    onSelectTab = viewModel::selectTab
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    MainTab.HOME -> {
                        FeedScreen(
                            viewer = viewer,
                            posts = feedPosts,
                            stories = stories,
                            seenStoryIds = seenStoryIds,
                            adShieldStats = adShieldStats,
                            isOfflineBannerVisible = isOfflineBannerVisible,
                            isRefreshing = isRefreshing,
                            mediaImageLoader = viewModel.mediaImageLoader,
                            onRefresh = viewModel::refreshAll,
                            onComposerClick = { viewModel.openCreatePost(null) },
                            onStoryClick = { bucket -> viewModel.openStory(bucket.id) },
                            onAuthorClick = viewModel::openProfile,
                            onGroupClick = viewModel::openGroup,
                            onReact = viewModel::reactToPost,
                            onCommentClick = viewModel::openCommentsForPost,
                            onShareClick = viewModel::openShareSheet,
                            onLinkClick = viewModel::handleExternalLink,
                            onReportAsAd = viewModel::reportPostAsAd
                        )
                    }

                    MainTab.GROUPS -> {
                        GroupsScreen(
                            viewer = viewer,
                            groups = groups,
                            feedPosts = feedPosts,
                            activeGroupId = activeGroupId,
                            mediaImageLoader = viewModel.mediaImageLoader,
                            onOpenGroup = viewModel::openGroup,
                            onCloseGroupDetail = viewModel::closeGroupDetail,
                            onToggleMembership = viewModel::toggleGroupMembership,
                            onComposeInGroup = { gid -> viewModel.openCreatePost(gid) },
                            onAuthorClick = viewModel::openProfile,
                            onReact = viewModel::reactToPost,
                            onCommentClick = viewModel::openCommentsForPost,
                            onShareClick = viewModel::openShareSheet,
                            onLinkClick = viewModel::handleExternalLink,
                            onReportAsAd = viewModel::reportPostAsAd
                        )
                    }

                    MainTab.REELS -> {
                        ReelsScreen(
                            reels = reels,
                            isOnline = isOnline,
                            mediaImageLoader = viewModel.mediaImageLoader,
                            onToggleLike = viewModel::toggleReelLike,
                            onCommentClick = viewModel::openCommentsForReel,
                            onShareClick = { reel ->
                                clipboardManager.setText(AnnotatedString("https://m.facebook.com/reel/${reel.id}"))
                                viewModel.showMessage("Reel link copied")
                            },
                            onCreatorClick = viewModel::openProfile
                        )
                    }

                    MainTab.NOTIFICATIONS -> {
                        NotificationsScreen(
                            notifications = notifications,
                            mediaImageLoader = viewModel.mediaImageLoader,
                            onNotificationClick = viewModel::onNotificationClicked,
                            onMarkAllRead = viewModel::markAllNotificationsRead
                        )
                    }

                    MainTab.PROFILE -> {
                        ProfileScreen(
                            profile = viewer,
                            isViewer = true,
                            allPosts = feedPosts,
                            adShieldStats = adShieldStats,
                            updateUiState = updateUiState,
                            defaultManifestUrl = viewModel.updateManager.config.manifestUrl,
                            mediaImageLoader = viewModel.mediaImageLoader,
                            onBack = null,
                            onUpdateBio = viewModel::updateBio,
                            onComposeClick = { viewModel.openCreatePost(null) },
                            onAuthorClick = viewModel::openProfile,
                            onGroupClick = viewModel::openGroup,
                            onReact = viewModel::reactToPost,
                            onCommentClick = viewModel::openCommentsForPost,
                            onShareClick = viewModel::openShareSheet,
                            onLinkClick = viewModel::handleExternalLink,
                            onReportAsAd = viewModel::reportPostAsAd,
                            onResetAiAdaptation = viewModel::resetAiAdaptation,
                            onCheckForUpdates = viewModel::checkForUpdates,
                            onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
                            onOpenInstallPermissionSettings = viewModel::openInstallPermissionSettings,
                            onRetryInstall = viewModel::retryInstallAfterPermission,
                            savedAccounts = savedAccounts,
                            activeAccountKey = activeAccountKey,
                            onSwitchAccount = viewModel::switchToAccount,
                            onAddAccountClick = viewModel::startAddAccount,
                            onOpenAccountSwitcher = viewModel::openAccountSwitcher,
                            onLogout = viewModel::logout
                        )
                    }
                }
            }
        }

        // Overlay: Selected user profile (from Feed, Search, Stories, Reels, Comments)
        val profileOverlayId = selectedProfileId
        if (profileOverlayId != null) {
            val targetProfile = viewModel.getProfileById(profileOverlayId)
            val isViewerProfile = targetProfile.id == viewer.id
            ProfileScreen(
                profile = targetProfile,
                isViewer = isViewerProfile,
                allPosts = feedPosts,
                adShieldStats = adShieldStats,
                updateUiState = updateUiState,
                defaultManifestUrl = viewModel.updateManager.config.manifestUrl,
                mediaImageLoader = viewModel.mediaImageLoader,
                onBack = viewModel::closeProfileOverlay,
                onUpdateBio = viewModel::updateBio,
                onComposeClick = { viewModel.openCreatePost(null) },
                onAuthorClick = viewModel::openProfile,
                onGroupClick = { gid ->
                    viewModel.closeProfileOverlay()
                    viewModel.openGroup(gid)
                },
                onReact = viewModel::reactToPost,
                onCommentClick = viewModel::openCommentsForPost,
                onShareClick = viewModel::openShareSheet,
                onLinkClick = viewModel::handleExternalLink,
                onReportAsAd = viewModel::reportPostAsAd,
                onResetAiAdaptation = viewModel::resetAiAdaptation,
                onCheckForUpdates = viewModel::checkForUpdates,
                onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
                onOpenInstallPermissionSettings = viewModel::openInstallPermissionSettings,
                onRetryInstall = viewModel::retryInstallAfterPermission,
                onLogout = viewModel::logout
            )
        }

        // Overlay: Search screen
        if (isSearchOpen) {
            SearchScreen(
                query = searchQuery,
                activeFilter = searchFilter,
                recentSearches = recentSearches,
                results = searchResults,
                mediaImageLoader = viewModel.mediaImageLoader,
                onQueryChange = viewModel::updateSearchQuery,
                onSubmitQuery = viewModel::submitSearch,
                onFilterChange = viewModel::setSearchFilter,
                onClearRecent = viewModel::clearRecentSearches,
                onPersonClick = viewModel::openProfile,
                onGroupClick = viewModel::openGroup,
                onPostClick = viewModel::openPostFromSearch,
                onBack = viewModel::closeSearch
            )
        }

        // Overlay: Full-screen Story Viewer
        val activeBucketId = activeStoryBucketId
        if (activeBucketId != null && stories.isNotEmpty()) {
            StoryViewerScreen(
                stories = stories,
                initialBucketId = activeBucketId,
                mediaImageLoader = viewModel.mediaImageLoader,
                onBucketViewed = viewModel::markStorySeen,
                onAuthorClick = viewModel::openProfile,
                onSendReply = { bucket, _ ->
                    viewModel.showMessage("Reply sent to ${bucket.authorName}")
                },
                onClose = viewModel::closeStory
            )
        }

        // Modal Bottom Sheet: Post Comments or Reel Comments
        val targetPost = commentsTargetPostId?.let { pid -> feedPosts.firstOrNull { it.id == pid } }
        val targetReel = commentsTargetReelId?.let { rid -> reels.firstOrNull { it.id == rid } }
        if (targetPost != null) {
            CommentsBottomSheet(
                title = "Comments",
                comments = targetPost.comments,
                mediaImageLoader = viewModel.mediaImageLoader,
                allowRepliesAndLikes = true,
                onAddComment = { text, parentId -> viewModel.addComment(text, parentId) },
                onLikeComment = { cid -> viewModel.likePostComment(targetPost.id, cid) },
                onDeleteComment = { cid -> viewModel.deletePostComment(targetPost.id, cid) },
                onAuthorClick = { uid ->
                    viewModel.closeComments()
                    viewModel.openProfile(uid)
                },
                onDismiss = viewModel::closeComments
            )
        } else if (targetReel != null) {
            CommentsBottomSheet(
                title = "Reel comments",
                comments = targetReel.comments,
                mediaImageLoader = viewModel.mediaImageLoader,
                allowRepliesAndLikes = false,
                onAddComment = { text, _ -> viewModel.addComment(text, null) },
                onLikeComment = {},
                onDeleteComment = {},
                onAuthorClick = { uid ->
                    viewModel.closeComments()
                    viewModel.openProfile(uid)
                },
                onDismiss = viewModel::closeComments
            )
        }

        // Modal Bottom Sheet: Share Post
        val sharePost = shareTargetPostId?.let { pid -> feedPosts.firstOrNull { it.id == pid } }
        if (sharePost != null) {
            ShareBottomSheet(
                post = sharePost,
                onShareToFeed = { viewModel.sharePostToFeed(sharePost.id) },
                onCopyLink = {
                    val link = sharePost.linkUrl ?: "https://m.facebook.com/story.php?id=${sharePost.id}"
                    clipboardManager.setText(AnnotatedString(link))
                    viewModel.notifyLinkCopied()
                },
                onDismiss = viewModel::closeShareSheet
            )
        }

        // Modal Bottom Sheet: Create Post
        if (showCreatePostSheet) {
            val targetGroup = createPostTargetGroupId?.let { gid -> groups.firstOrNull { it.id == gid } }
            CreatePostSheet(
                viewer = viewer,
                targetGroup = targetGroup,
                mediaImageLoader = viewModel.mediaImageLoader,
                onPublish = { text, privacy ->
                    viewModel.createPost(text = text, groupId = createPostTargetGroupId, privacyLabel = privacy)
                },
                onDismiss = viewModel::closeCreatePost
            )
        }

        if (showAccountSwitcher) {
            AccountSwitcherDialog(
                savedAccounts = savedAccounts,
                activeAccountKey = activeAccountKey,
                onSelectAccount = viewModel::switchToAccount,
                onRemoveAccount = viewModel::removeSavedAccount,
                onAddAccount = {
                    viewModel.closeAccountSwitcher()
                    viewModel.openDirectFacebookWebLogin()
                },
                onAddAccountByCookie = viewModel::startAddAccount,
                onLogoutCurrent = viewModel::logout,
                onDismiss = viewModel::closeAccountSwitcher
            )
        }
    }
}

@Composable
internal fun AccountSwitcherDialog(
    savedAccounts: List<SavedAccount>,
    activeAccountKey: String?,
    onSelectAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onAddAccountByCookie: (() -> Unit)? = null,
    onLogoutCurrent: () -> Unit,
    onDismiss: () -> Unit,
    isDark: Boolean = false,
    amoled: Boolean = false
) {
    val surfaceColor = if (isDark) (if (amoled) Color(0xFF121212) else Color(0xFF242526)) else FbColors.Surface
    val canvasColor = if (isDark) (if (amoled) Color(0xFF1C1D1E) else Color(0xFF3A3B3C)) else FbColors.Canvas
    val textPrimary = if (isDark) Color(0xFFE4E6EB) else FbColors.TextPrimary
    val textSecondary = if (isDark) Color(0xFFB0B3B8) else FbColors.TextSecondary
    val dividerColor = if (isDark) Color(0xFF3E4042) else FbColors.Divider
    val accentColor = if (isDark) Color(0xFF4599FF) else FbColors.Blue
    val activeBg = if (isDark) accentColor.copy(alpha = 0.18f) else FbColors.BlueTint

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = surfaceColor,
            contentColor = textPrimary,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("account_switcher_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(FbSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(FbSpacing.Sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Chuyển đổi tài khoản",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = textSecondary
                        )
                    }
                }

                savedAccounts.forEach { acc ->
                    val isCurrent = acc.accountKey == activeAccountKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCurrent) activeBg else canvasColor)
                            .clickable(enabled = !isCurrent) { onSelectAccount(acc.accountKey) }
                            .padding(horizontal = FbSpacing.Sm, vertical = FbSpacing.Xs)
                            .testTag("switcher_item_${acc.accountKey}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FbSpacing.Sm),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = Color(acc.avatarColorHex),
                                shape = CircleShape,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = acc.avatarInitials,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = acc.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textPrimary
                                )
                                Text(
                                    text = if (isCurrent) "Đang hoạt động · ID ${acc.userId}" else "ID: ${acc.userId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrent) FbColors.OnlineGreen else textSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = { onRemoveAccount(acc.accountKey) },
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("switcher_remove_${acc.accountKey}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Xóa tài khoản",
                                tint = textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = onAddAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = FbColors.Blue, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("switcher_add_account_btn")
                ) {
                    Text("+ Đăng nhập tài khoản Facebook mới", fontWeight = FontWeight.SemiBold)
                }

                if (onAddAccountByCookie != null) {
                    OutlinedButton(
                        onClick = onAddAccountByCookie,
                        border = BorderStroke(1.dp, accentColor),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("switcher_add_cookie_btn")
                    ) {
                        Text("Thêm tài khoản bằng Cookie (c_user / xs)", color = accentColor)
                    }
                }

                OutlinedButton(
                    onClick = onLogoutCurrent,
                    border = BorderStroke(1.dp, dividerColor),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("switcher_logout_btn")
                ) {
                    Text("Đăng xuất phiên hiện tại", color = FbColors.ErrorRed)
                }
            }
        }
    }
}

@Composable
private fun FacebookTopAppBar(
    viewer: UserProfile,
    onCreateClick: () -> Unit,
    onSearchClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onAccountSwitcherClick: () -> Unit
) {
    Surface(
        color = FbColors.Surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("facebook_top_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FbSpacing.Md, vertical = FbSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "facebook",
                    color = FbColors.Blue,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    modifier = Modifier.testTag("topbar_wordmark")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(FbSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopBarCircleAction(
                        icon = Icons.Filled.Add,
                        contentDescription = "Create post",
                        testTag = "topbar_create",
                        onClick = onCreateClick
                    )
                    TopBarCircleAction(
                        icon = Icons.Filled.Search,
                        contentDescription = "Search",
                        testTag = "topbar_search",
                        onClick = onSearchClick
                    )
                    TopBarCircleAction(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Refresh",
                        testTag = "topbar_refresh",
                        onClick = onRefreshClick
                    )
                    Surface(
                        color = Color(viewer.avatarColorHex),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, FbColors.Blue),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAccountSwitcherClick)
                            .testTag("topbar_account_switcher")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = viewer.avatarInitials,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = FbColors.Divider)
        }
    }
}

@Composable
private fun TopBarCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(FbColors.InputFill)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = FbColors.TextPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun FacebookBottomNavBar(
    currentTab: MainTab,
    unreadNotificationCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = FbColors.Divider)
        NavigationBar(
            containerColor = FbColors.Surface,
            tonalElevation = 0.dp,
            modifier = Modifier.testTag("facebook_bottom_nav")
        ) {
            val navColors = NavigationBarItemDefaults.colors(
                selectedIconColor = FbColors.Blue,
                selectedTextColor = FbColors.Blue,
                indicatorColor = FbColors.BlueTint,
                unselectedIconColor = FbColors.TextSecondary,
                unselectedTextColor = FbColors.TextSecondary
            )

            NavigationBarItem(
                selected = currentTab == MainTab.HOME,
                onClick = { onSelectTab(MainTab.HOME) },
                icon = {
                    Icon(
                        imageVector = if (currentTab == MainTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                        contentDescription = "Home"
                    )
                },
                label = { Text("Home", maxLines = 1) },
                colors = navColors,
                modifier = Modifier.testTag("nav_home")
            )

            NavigationBarItem(
                selected = currentTab == MainTab.GROUPS,
                onClick = { onSelectTab(MainTab.GROUPS) },
                icon = {
                    Icon(
                        imageVector = if (currentTab == MainTab.GROUPS) Icons.Filled.Groups else Icons.Outlined.Groups,
                        contentDescription = "Groups"
                    )
                },
                label = { Text("Groups", maxLines = 1) },
                colors = navColors,
                modifier = Modifier.testTag("nav_groups")
            )

            NavigationBarItem(
                selected = currentTab == MainTab.REELS,
                onClick = { onSelectTab(MainTab.REELS) },
                icon = {
                    Icon(
                        imageVector = if (currentTab == MainTab.REELS) Icons.Filled.PlayCircle else Icons.Outlined.PlayCircle,
                        contentDescription = "Reels"
                    )
                },
                label = { Text("Reels", maxLines = 1) },
                colors = navColors,
                modifier = Modifier.testTag("nav_reels")
            )

            NavigationBarItem(
                selected = currentTab == MainTab.NOTIFICATIONS,
                onClick = { onSelectTab(MainTab.NOTIFICATIONS) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationCount > 0) {
                                Badge(
                                    containerColor = FbColors.ErrorRed,
                                    contentColor = Color.White,
                                    modifier = Modifier.testTag("nav_notifications_badge")
                                ) {
                                    Text(
                                        text = unreadNotificationCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (currentTab == MainTab.NOTIFICATIONS) {
                                Icons.Filled.Notifications
                            } else {
                                Icons.Outlined.Notifications
                            },
                            contentDescription = "Notifications"
                        )
                    }
                },
                label = { Text("Alerts", maxLines = 1) },
                colors = navColors,
                modifier = Modifier.testTag("nav_notifications")
            )

            NavigationBarItem(
                selected = currentTab == MainTab.PROFILE,
                onClick = { onSelectTab(MainTab.PROFILE) },
                icon = {
                    Icon(
                        imageVector = if (currentTab == MainTab.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
                        contentDescription = "Profile"
                    )
                },
                label = { Text("Profile", maxLines = 1) },
                colors = navColors,
                modifier = Modifier.testTag("nav_profile")
            )
        }
    }
}
