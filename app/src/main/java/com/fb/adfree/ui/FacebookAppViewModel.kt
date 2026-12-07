package com.fb.adfree.ui

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fb.adfree.ai.AdShieldStats
import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.ai.OnDeviceAdClassifier
import com.fb.adfree.data.DeviceIdentityStore
import com.fb.adfree.data.DiskCacheStore
import com.fb.adfree.data.FacebookRepository
import com.fb.adfree.data.FileSessionStore
import com.fb.adfree.data.UiPreferencesStore
import com.fb.adfree.data.UserUxPreferences
import com.fb.adfree.data.ViewedHistoryItem
import com.fb.adfree.data.ViewedHistoryStore
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.GroupInfo
import com.fb.adfree.domain.NotificationItem
import com.fb.adfree.domain.ReactionType
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.SavedAccount
import com.fb.adfree.domain.SearchFilter
import com.fb.adfree.domain.SearchResults
import com.fb.adfree.domain.StoryBucket
import com.fb.adfree.domain.UserProfile
import com.fb.adfree.engine.WebCookieVaultManager
import com.fb.adfree.network.LoginResult
import com.fb.adfree.network.MediaImageLoader
import com.fb.adfree.network.MetaLinkPolicy
import com.fb.adfree.network.NavigationDecision
import com.fb.adfree.network.RealFacebookGateway
import com.fb.adfree.update.SelfUpdateManager
import com.fb.adfree.update.UpdateManifest
import com.fb.adfree.update.UpdateUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab {
    HOME,
    GROUPS,
    REELS,
    NOTIFICATIONS,
    PROFILE
}

data class LoginUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val pendingTwoFactorFirstFactor: String? = null,
    val pendingTwoFactorEmail: String = "",
    val pendingTwoFactorPassword: String = "",
    val twoFactorPrompt: String? = null
)

class FacebookAppViewModel(
    val repository: FacebookRepository,
    val updateManager: SelfUpdateManager,
    val mediaImageLoader: MediaImageLoader = MediaImageLoader(),
    val useHybridWebEngine: Boolean = false,
    private val uiPreferencesStore: UiPreferencesStore? = null,
    private val viewedHistoryStore: ViewedHistoryStore? = null,
    private val isOnlineProvider: () -> Boolean = { true },
    private val externalUriHandler: (Uri) -> Unit = {},
    private val blockedNavigationHandler: (Uri) -> Unit = {}
) : ViewModel() {

    val sessionState: StateFlow<AuthSession> = repository.sessionState
    val savedAccounts: StateFlow<List<SavedAccount>> = repository.savedAccounts
    val isOfflineBannerVisible: StateFlow<Boolean> = repository.isOfflineBannerVisible
    val isCheckpointTripped: StateFlow<Boolean> = repository.isCheckpointTripped
    val checkpointMessage: StateFlow<String?> = repository.checkpointMessage
    val adShieldStats: StateFlow<AdShieldStats> = repository.adShieldStats
    val feedPosts: StateFlow<List<FeedPost>> = repository.feedPosts
    val stories: StateFlow<List<StoryBucket>> = repository.stories
    val reels: StateFlow<List<ReelItem>> = repository.reels
    val notifications: StateFlow<List<NotificationItem>> = repository.notifications
    val groups: StateFlow<List<GroupInfo>> = repository.groups
    val viewerProfile: StateFlow<UserProfile> = repository.viewerProfile
    val updateUiState: StateFlow<UpdateUiState> = updateManager.uiState

    private val _currentTab = MutableStateFlow(MainTab.HOME)
    val currentTab: StateFlow<MainTab> = _currentTab.asStateFlow()

    private val _loginState = MutableStateFlow(LoginUiState())
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val _selectedProfileId = MutableStateFlow<String?>(null)
    val selectedProfileId: StateFlow<String?> = _selectedProfileId.asStateFlow()

    private val _activeStoryBucketId = MutableStateFlow<String?>(null)
    val activeStoryBucketId: StateFlow<String?> = _activeStoryBucketId.asStateFlow()

    private val _seenStoryIds = MutableStateFlow<Set<String>>(emptySet())
    val seenStoryIds: StateFlow<Set<String>> = _seenStoryIds.asStateFlow()

    private val _activeGroupId = MutableStateFlow<String?>(null)
    val activeGroupId: StateFlow<String?> = _activeGroupId.asStateFlow()

    private val _isSearchOpen = MutableStateFlow(false)
    val isSearchOpen: StateFlow<Boolean> = _isSearchOpen.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilter.ALL)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    val searchResults: StateFlow<SearchResults> = combine(
        _searchQuery,
        _searchFilter,
        feedPosts,
        groups,
        viewerProfile
    ) { query, filter, _, _, _ ->
        repository.search(query, filter)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SearchResults("", emptyList(), emptyList(), emptyList())
    )

    private val _commentsTargetPostId = MutableStateFlow<String?>(null)
    val commentsTargetPostId: StateFlow<String?> = _commentsTargetPostId.asStateFlow()

    private val _commentsTargetReelId = MutableStateFlow<String?>(null)
    val commentsTargetReelId: StateFlow<String?> = _commentsTargetReelId.asStateFlow()

    private val _shareTargetPostId = MutableStateFlow<String?>(null)
    val shareTargetPostId: StateFlow<String?> = _shareTargetPostId.asStateFlow()

    private val _showCreatePostSheet = MutableStateFlow(false)
    val showCreatePostSheet: StateFlow<Boolean> = _showCreatePostSheet.asStateFlow()

    private val _showAccountSwitcher = MutableStateFlow(false)
    val showAccountSwitcher: StateFlow<Boolean> = _showAccountSwitcher.asStateFlow()

    private val _isAddingAccount = MutableStateFlow(false)
    val isAddingAccount: StateFlow<Boolean> = _isAddingAccount.asStateFlow()

    private val _isDirectWebLoginOpen = MutableStateFlow(false)
    val isDirectWebLoginOpen: StateFlow<Boolean> = _isDirectWebLoginOpen.asStateFlow()

    private val _uxPrefs = MutableStateFlow(uiPreferencesStore?.load() ?: UserUxPreferences())
    val uxPrefs: StateFlow<UserUxPreferences> = _uxPrefs.asStateFlow()

    private val _accountSwitchGeneration = MutableStateFlow(0)
    val accountSwitchGeneration: StateFlow<Int> = _accountSwitchGeneration.asStateFlow()

    private val _createPostTargetGroupId = MutableStateFlow<String?>(null)
    val createPostTargetGroupId: StateFlow<String?> = _createPostTargetGroupId.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isOnline = MutableStateFlow(safeIsOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _systemBarColorHex = MutableStateFlow("#FFFFFF")
    val systemBarColorHex: StateFlow<String> = _systemBarColorHex.asStateFlow()

    private val _viewedHistory = MutableStateFlow(viewedHistoryStore?.load().orEmpty())
    val viewedHistory: StateFlow<List<ViewedHistoryItem>> = _viewedHistory.asStateFlow()

    private val _pendingWebUrl = MutableStateFlow<String?>(null)
    val pendingWebUrl: StateFlow<String?> = _pendingWebUrl.asStateFlow()

    fun requestPendingWebUrl(url: String) {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            _pendingWebUrl.value = url
        }
    }

    fun consumePendingWebUrl() {
        _pendingWebUrl.value = null
    }

    fun refreshConnectivity(): Boolean {
        val online = safeIsOnline()
        _isOnline.value = online
        return online
    }

    fun loginWithCredentials(email: String, password: String) {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty() || password.isEmpty()) {
            _loginState.update {
                it.copy(isLoading = false, errorMessage = "Enter your email or phone number and password")
            }
            return
        }
        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = repository.loginWithCredentials(trimmedEmail, password)) {
                is LoginResult.Success -> {
                    _isAddingAccount.value = false
                    _isDirectWebLoginOpen.value = false
                    _accountSwitchGeneration.update { it + 1 }
                    _loginState.value = LoginUiState()
                    _currentTab.value = MainTab.HOME
                    refreshConnectivity()
                }
                is LoginResult.TwoFactorRequired -> {
                    _loginState.value = LoginUiState(
                        isLoading = false,
                        pendingTwoFactorFirstFactor = result.firstFactor,
                        pendingTwoFactorEmail = trimmedEmail,
                        pendingTwoFactorPassword = password,
                        twoFactorPrompt = result.message
                    )
                }
                is LoginResult.CheckpointRequired -> {
                    _loginState.update {
                        it.copy(isLoading = false, errorMessage = result.message)
                    }
                }
                is LoginResult.Error -> {
                    _loginState.update {
                        it.copy(isLoading = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun submitTwoFactorCode(code: String) {
        val state = _loginState.value
        val firstFactor = state.pendingTwoFactorFirstFactor ?: return
        val cleanCode = code.trim()
        if (cleanCode.isEmpty()) {
            _loginState.update { it.copy(errorMessage = "Enter the 6-digit authentication code") }
            return
        }
        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = repository.loginWithTwoFactor(
                email = state.pendingTwoFactorEmail,
                password = state.pendingTwoFactorPassword,
                code = cleanCode,
                firstFactor = firstFactor
            )
            when (result) {
                is LoginResult.Success -> {
                    _isAddingAccount.value = false
                    _isDirectWebLoginOpen.value = false
                    _accountSwitchGeneration.update { it + 1 }
                    _loginState.value = LoginUiState()
                    _currentTab.value = MainTab.HOME
                    refreshConnectivity()
                }
                is LoginResult.TwoFactorRequired -> {
                    _loginState.update {
                        it.copy(
                            isLoading = false,
                            pendingTwoFactorFirstFactor = result.firstFactor,
                            errorMessage = result.message
                        )
                    }
                }
                is LoginResult.CheckpointRequired -> {
                    _loginState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
                is LoginResult.Error -> {
                    _loginState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun cancelTwoFactor() {
        _loginState.value = LoginUiState()
    }

    fun loginWithSessionCookie(rawCookieOrToken: String) {
        val clean = rawCookieOrToken.trim()
        if (clean.isEmpty()) {
            _loginState.update { it.copy(errorMessage = "Paste a valid session cookie or access token") }
            return
        }
        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = repository.loginWithSessionCookie(clean)) {
                is LoginResult.Success -> {
                    _isAddingAccount.value = false
                    _isDirectWebLoginOpen.value = false
                    _accountSwitchGeneration.update { it + 1 }
                    _loginState.value = LoginUiState()
                    _currentTab.value = MainTab.HOME
                    refreshConnectivity()
                }
                is LoginResult.TwoFactorRequired -> {
                    _loginState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
                is LoginResult.CheckpointRequired -> {
                    _loginState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
                is LoginResult.Error -> {
                    _loginState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun loginWithCookieFields(
        cUser: String,
        xs: String,
        datr: String = "",
        fr: String = "",
        rawCookieOrToken: String = ""
    ) {
        val raw = rawCookieOrToken.trim()
        if (raw.isNotEmpty()) {
            loginWithSessionCookie(raw)
            return
        }
        // If user accidentally pasted full 'c_user=...; xs=...' into cUser or xs box, auto-route!
        if ((cUser.contains("c_user=", ignoreCase = true) && cUser.contains("xs=", ignoreCase = true)) ||
            cUser.contains(';')
        ) {
            loginWithSessionCookie(cUser.trim())
            return
        }
        if ((xs.contains("c_user=", ignoreCase = true) && xs.contains("xs=", ignoreCase = true)) ||
            xs.contains(';')
        ) {
            loginWithSessionCookie(xs.trim())
            return
        }
        val cleanCUser = cUser.trim().removePrefix("c_user=").trim()
        val cleanXs = xs.trim().removePrefix("xs=").trim()
        if (cleanCUser.isEmpty() || cleanXs.isEmpty()) {
            _loginState.update {
                it.copy(errorMessage = "Enter both c_user and xs cookies, or paste a raw cookie / OAuth token")
            }
            return
        }
        val parts = buildList {
            add("c_user=$cleanCUser")
            add("xs=$cleanXs")
            val cleanDatr = datr.trim().removePrefix("datr=").trim()
            if (cleanDatr.isNotEmpty()) add("datr=$cleanDatr")
            val cleanFr = fr.trim().removePrefix("fr=").trim()
            if (cleanFr.isNotEmpty()) add("fr=$cleanFr")
        }
        loginWithSessionCookie(parts.joinToString("; "))
    }

    fun resetCheckpointAndLogout() {
        viewModelScope.launch {
            _systemBarColorHex.value = "#FFFFFF"
            repository.resetCheckpointAndLogout()
            clearNavigationOverlays()
        }
    }

    fun reportPostAsAd(postId: String) {
        viewModelScope.launch {
            repository.reportPostAsAd(postId)
            _statusMessage.value = "Post hidden and learned locally as ad"
        }
    }

    fun resetAiAdaptation() {
        viewModelScope.launch {
            repository.resetAiAdaptation()
            _statusMessage.value = "On-device AI learning reset"
        }
    }

    fun openDirectFacebookWebLogin() {
        _systemBarColorHex.value = "#FFFFFF"
        _showAccountSwitcher.value = false
        _loginState.value = LoginUiState()
        _accountSwitchGeneration.update { it + 1 }
        _isDirectWebLoginOpen.value = true
    }

    fun closeDirectFacebookWebLogin() {
        _isDirectWebLoginOpen.value = false
    }

    fun setStickyFacebookNavbar(enabled: Boolean) {
        updateUxPrefs { it.copy(stickyFacebookNavbar = enabled) }
    }

    fun setHideSuggestedPosts(enabled: Boolean) {
        updateUxPrefs { it.copy(hideSuggestedPosts = enabled) }
    }

    fun setHidePeopleYouMayKnow(enabled: Boolean) {
        updateUxPrefs { it.copy(hidePeopleYouMayKnow = enabled) }
    }

    fun setHideFeedReelsTray(enabled: Boolean) {
        updateUxPrefs { it.copy(hideFeedReelsTray = enabled) }
    }

    fun setAmoledBlackMode(enabled: Boolean) {
        updateUxPrefs { it.copy(amoledBlackMode = enabled) }
    }

    fun setDesktopWebMode(enabled: Boolean) {
        updateUxPrefs { it.copy(isDesktopMode = enabled) }
    }

    fun setMenuVerticalOffsetPx(offsetPx: Float) {
        updateUxPrefs { it.copy(menuVerticalOffsetPx = offsetPx) }
    }

    private fun updateUxPrefs(transform: (UserUxPreferences) -> UserUxPreferences) {
        val next = transform(_uxPrefs.value)
        _uxPrefs.value = next
        uiPreferencesStore?.save(next)
    }

    fun onLiveWebAdStatsUpdated(stats: AdShieldStats) {
        repository.updateLiveWebAdShieldStats(stats)
    }

    fun onWebCookiesCaptured(cookies: Map<String, String>) {
        val allowSwitch = _isDirectWebLoginOpen.value || sessionState.value !is AuthSession.Authenticated
        val changed = repository.upsertWebSessionFromCookies(
            cookies = cookies,
            allowAccountSwitch = allowSwitch
        )
        if (changed && _isDirectWebLoginOpen.value) {
            _isDirectWebLoginOpen.value = false
            _isAddingAccount.value = false
            _loginState.value = LoginUiState()
        }
    }

    fun onWebViewerDetected(userId: String, displayName: String, avatarUrl: String?) {
        repository.syncWebViewerIdentity(userId, displayName, avatarUrl)
    }

    fun onWebThemeColorChanged(hex: String) {
        val trimmed = hex.trim()
        if (trimmed.startsWith("#") && (trimmed.length == 7 || trimmed.length == 9)) {
            _systemBarColorHex.value = trimmed
        }
    }

    fun recordViewedContent(
        id: String,
        type: String,
        author: String,
        title: String,
        url: String,
        thumbnailUrl: String = ""
    ) {
        val item = ViewedHistoryItem(
            id = id,
            type = if (type == "reel") "reel" else "post",
            author = author.ifBlank { if (type == "reel") "Facebook Reels" else "Bài viết Facebook" },
            title = title,
            url = url,
            thumbnailUrl = thumbnailUrl,
            viewedAtMs = System.currentTimeMillis()
        )
        val previous = _viewedHistory.value.firstOrNull { it.url.equals(url, ignoreCase = true) || it.id == id }
        val mergedItem = if (thumbnailUrl.isBlank() && previous != null && previous.thumbnailUrl.isNotBlank()) {
            item.copy(thumbnailUrl = previous.thumbnailUrl)
        } else {
            item
        }
        val current = _viewedHistory.value.filterNot { it.url.equals(url, ignoreCase = true) || it.id == id }
        _viewedHistory.value = (listOf(mergedItem) + current).take(120)
        val store = viewedHistoryStore
        if (store != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                store.record(mergedItem)
            }
        }
    }

    fun removeViewedHistoryItem(id: String) {
        _viewedHistory.value = _viewedHistory.value.filterNot { it.id == id }
        val store = viewedHistoryStore
        if (store != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                store.remove(id)
            }
        }
    }

    fun clearViewedHistory() {
        _viewedHistory.value = emptyList()
        val store = viewedHistoryStore
        if (store != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                store.clear()
            }
        }
    }

    private fun updateUxPrefAsync(transform: (UserUxPreferences) -> UserUxPreferences) {
        val updated = transform(_uxPrefs.value)
        _uxPrefs.value = updated
        val store = uiPreferencesStore
        if (store != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                store.save(updated)
            }
        }
    }

    fun setPhoneNotificationsEnabled(enabled: Boolean) =
        updateUxPrefAsync { it.copy(phoneNotificationsEnabled = enabled) }

    fun setStealthStoryMode(enabled: Boolean) =
        updateUxPrefAsync { it.copy(stealthStoryMode = enabled) }

    fun setBlockMessengerSeenTyping(enabled: Boolean) =
        updateUxPrefAsync { it.copy(blockMessengerSeenTyping = enabled) }

    fun setConfirmBeforeLikeOrAddFriend(enabled: Boolean) =
        updateUxPrefAsync { it.copy(confirmBeforeLikeOrAddFriend = enabled) }

    fun setDisableFeedVideoAutoplay(enabled: Boolean) =
        updateUxPrefAsync { it.copy(disableFeedVideoAutoplay = enabled) }

    fun setHideStoriesTray(enabled: Boolean) =
        updateUxPrefAsync { it.copy(hideStoriesTray = enabled) }

    fun setAutoTranslateAllLanguages(enabled: Boolean) =
        updateUxPrefAsync { it.copy(autoTranslateAllLanguages = enabled) }

    fun setAiVideoSubtitlesEnabled(enabled: Boolean) =
        updateUxPrefAsync { it.copy(aiVideoSubtitlesEnabled = enabled) }

    fun setThemeMode(mode: String) {
        val safe = if (mode in setOf("auto", "light", "dark")) mode else "auto"
        updateUxPrefAsync { it.copy(themeMode = safe) }
    }

    fun setAppLanguage(langCode: String) {
        val safe = if (langCode in setOf("auto", "vi", "en", "ja", "ko", "zh")) langCode else "auto"
        updateUxPrefAsync { it.copy(appLanguage = safe) }
    }

    fun setTextZoomPercent(percent: Int) =
        updateUxPrefAsync { it.copy(textZoomPercent = percent.coerceIn(90, 120)) }

    fun openAccountSwitcher() {
        _showAccountSwitcher.value = true
    }

    fun closeAccountSwitcher() {
        _showAccountSwitcher.value = false
    }

    fun startAddAccount() {
        _systemBarColorHex.value = "#FFFFFF"
        _showAccountSwitcher.value = false
        _isDirectWebLoginOpen.value = false
        _loginState.value = LoginUiState()
        _isAddingAccount.value = true
    }

    fun cancelAddAccount() {
        _loginState.value = LoginUiState()
        _isAddingAccount.value = false
    }

    fun switchToAccount(accountKey: String) {
        viewModelScope.launch {
            _showAccountSwitcher.value = false
            _isAddingAccount.value = false
            _isDirectWebLoginOpen.value = false
            _loginState.update { it.copy(isLoading = true, errorMessage = null) }
            val ok = repository.switchToAccount(accountKey, refreshViaGateway = false)
            _loginState.value = LoginUiState()
            if (ok) {
                _accountSwitchGeneration.update { it + 1 }
                clearNavigationOverlays()
                _statusMessage.value = "Switched to ${repository.viewerProfile.value.name}"
                refreshConnectivity()
            } else {
                _statusMessage.value = "Saved session unavailable — please sign in again"
            }
        }
    }

    fun removeSavedAccount(accountKey: String) {
        viewModelScope.launch {
            repository.removeSavedAccount(accountKey)
            _accountSwitchGeneration.update { it + 1 }
            _statusMessage.value = "Account removed from device"
        }
    }

    fun logout() {
        viewModelScope.launch {
            _systemBarColorHex.value = "#FFFFFF"
            _showAccountSwitcher.value = false
            _isAddingAccount.value = false
            _isDirectWebLoginOpen.value = false
            _accountSwitchGeneration.update { it + 1 }
            WebCookieVaultManager.clearWebViewCookies {}
            repository.logout()
            clearNavigationOverlays()
        }
    }

    private fun clearNavigationOverlays() {
        _selectedProfileId.value = null
        _activeStoryBucketId.value = null
        _activeGroupId.value = null
        _isSearchOpen.value = false
        _commentsTargetPostId.value = null
        _commentsTargetReelId.value = null
        _shareTargetPostId.value = null
        _showCreatePostSheet.value = false
        _createPostTargetGroupId.value = null
        _currentTab.value = MainTab.HOME
        _loginState.value = LoginUiState()
    }

    fun selectTab(tab: MainTab) {
        _selectedProfileId.value = null
        _isSearchOpen.value = false
        _currentTab.value = tab
        if (tab != MainTab.GROUPS) {
            _activeGroupId.value = null
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isRefreshing.value = true
            refreshConnectivity()
            repository.refreshAll()
            _isRefreshing.value = false
        }
    }

    fun reactToPost(postId: String, reaction: ReactionType?) {
        viewModelScope.launch {
            repository.reactToPost(postId, reaction)
        }
    }

    fun openCommentsForPost(postId: String) {
        _commentsTargetReelId.value = null
        _commentsTargetPostId.value = postId
    }

    fun openCommentsForReel(reelId: String) {
        _commentsTargetPostId.value = null
        _commentsTargetReelId.value = reelId
    }

    fun closeComments() {
        _commentsTargetPostId.value = null
        _commentsTargetReelId.value = null
    }

    fun addComment(text: String, parentCommentId: String? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val postId = _commentsTargetPostId.value
        val reelId = _commentsTargetReelId.value
        viewModelScope.launch {
            if (postId != null) {
                repository.addComment(postId, clean, parentCommentId)
            } else if (reelId != null) {
                repository.addReelComment(reelId, clean)
            }
        }
    }

    fun deletePostComment(postId: String, commentId: String) {
        viewModelScope.launch {
            repository.deleteComment(postId, commentId)
        }
    }

    fun likePostComment(postId: String, commentId: String) {
        viewModelScope.launch {
            repository.likeComment(postId, commentId)
        }
    }

    fun openShareSheet(postId: String) {
        _shareTargetPostId.value = postId
    }

    fun closeShareSheet() {
        _shareTargetPostId.value = null
    }

    fun sharePostToFeed(postId: String) {
        viewModelScope.launch {
            repository.sharePost(postId)
            _shareTargetPostId.value = null
            _statusMessage.value = "Shared to your feed"
        }
    }

    fun notifyLinkCopied() {
        _shareTargetPostId.value = null
        _statusMessage.value = "Post link copied"
    }

    fun openCreatePost(groupId: String? = null) {
        _createPostTargetGroupId.value = groupId
        _showCreatePostSheet.value = true
    }

    fun closeCreatePost() {
        _showCreatePostSheet.value = false
        _createPostTargetGroupId.value = null
    }

    fun createPost(text: String, groupId: String? = _createPostTargetGroupId.value, privacyLabel: String = "Friends") {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.createPost(text = clean, groupId = groupId, privacyLabel = privacyLabel)
            _showCreatePostSheet.value = false
            _createPostTargetGroupId.value = null
            _statusMessage.value = "Post published"
        }
    }

    fun openStory(bucketId: String) {
        _activeStoryBucketId.value = bucketId
        _seenStoryIds.update { it + bucketId }
    }

    fun markStorySeen(bucketId: String) {
        _seenStoryIds.update { it + bucketId }
    }

    fun closeStory() {
        _activeStoryBucketId.value = null
    }

    fun toggleReelLike(reelId: String) {
        viewModelScope.launch {
            repository.toggleReelLike(reelId)
        }
    }

    fun openProfile(profileId: String?) {
        val resolvedId = profileId?.takeIf { it.isNotBlank() } ?: viewerProfile.value.id
        _isSearchOpen.value = false
        _activeStoryBucketId.value = null
        _selectedProfileId.value = resolvedId
    }

    fun closeProfileOverlay() {
        _selectedProfileId.value = null
    }

    fun getProfileById(profileId: String?): UserProfile = repository.getProfileById(profileId)

    fun updateBio(newBio: String) {
        viewModelScope.launch {
            repository.updateBio(newBio)
            _statusMessage.value = "Bio updated"
        }
    }

    fun openSearch() {
        _isSearchOpen.value = true
    }

    fun closeSearch() {
        _isSearchOpen.value = false
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun submitSearch(query: String) {
        val clean = query.trim()
        _searchQuery.value = query
        if (clean.isNotEmpty()) {
            _recentSearches.update { current ->
                (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(8)
            }
        }
    }

    fun setSearchFilter(filter: SearchFilter) {
        _searchFilter.value = filter
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
    }

    fun onNotificationClicked(notification: NotificationItem) {
        viewModelScope.launch {
            repository.markNotificationRead(notification.id)
        }
        when {
            notification.targetGroupId != null -> {
                _selectedProfileId.value = null
                _activeGroupId.value = notification.targetGroupId
                _currentTab.value = MainTab.GROUPS
            }
            notification.targetPostId != null -> {
                _selectedProfileId.value = null
                _currentTab.value = MainTab.HOME
                _commentsTargetPostId.value = notification.targetPostId
            }
            notification.targetUserId != null -> {
                openProfile(notification.targetUserId)
            }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
        }
    }

    fun openGroup(groupId: String) {
        _isSearchOpen.value = false
        _selectedProfileId.value = null
        _currentTab.value = MainTab.GROUPS
        _activeGroupId.value = groupId
    }

    fun closeGroupDetail() {
        _activeGroupId.value = null
    }

    fun toggleGroupMembership(groupId: String) {
        viewModelScope.launch {
            repository.toggleGroupMembership(groupId)
        }
    }

    fun openPostFromSearch(postId: String) {
        _isSearchOpen.value = false
        _currentTab.value = MainTab.HOME
        _commentsTargetPostId.value = postId
    }

    fun handleExternalLink(rawUrl: String) {
        if (rawUrl.isBlank()) return
        val uri = try {
            Uri.parse(rawUrl.trim())
        } catch (_: Exception) {
            _statusMessage.value = "Blocked malformed link"
            return
        }
        when (val decision = MetaLinkPolicy.classifyNavigation(uri)) {
            is NavigationDecision.OpenExternal -> {
                externalUriHandler(decision.uri)
            }
            is NavigationDecision.LoadInApp -> {
                val path = decision.uri.path?.lowercase().orEmpty()
                when {
                    path.contains("/groups") -> {
                        _currentTab.value = MainTab.GROUPS
                    }
                    path.contains("/watch") || path.contains("/reel") -> {
                        _currentTab.value = MainTab.REELS
                    }
                    else -> {
                        _statusMessage.value = "Meta link kept inside native app"
                    }
                }
            }
            NavigationDecision.BlockHijack -> {
                blockedNavigationHandler(uri)
                _statusMessage.value = "Blocked unsafe link redirect"
            }
        }
    }

    fun checkForUpdates(manifestUrl: String = updateManager.config.manifestUrl) {
        viewModelScope.launch {
            updateManager.checkForUpdate(manifestUrl = manifestUrl.trim())
        }
    }

    fun downloadAndInstallUpdate(manifest: UpdateManifest) {
        viewModelScope.launch {
            updateManager.downloadAndInstall(manifest)
        }
    }

    fun openInstallPermissionSettings() {
        updateManager.openInstallPermissionSettings()
    }

    fun retryInstallAfterPermission() {
        updateManager.retryInstallAfterPermission()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    private fun safeIsOnline(): Boolean {
        return try {
            isOnlineProvider()
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val classifier = runCatching {
                        OnDeviceAdClassifier.fromAsset(appContext)
                    }.getOrElse {
                        OnDeviceAdClassifier.defaultEmbedded()
                    }
                    val deviceIdentityStore = DeviceIdentityStore(appContext.filesDir).apply {
                        getIdentity()
                    }
                    val repository = FacebookRepository(
                        gateway = RealFacebookGateway(deviceIdentityStore = deviceIdentityStore),
                        sessionStore = FileSessionStore(appContext.filesDir),
                        diskCacheStore = DiskCacheStore(appContext.filesDir),
                        aiAdFilter = LocalAiAdFilter(classifier)
                    )
                    val updateManager = SelfUpdateManager(appContext)
                    return FacebookAppViewModel(
                        repository = repository,
                        updateManager = updateManager,
                        mediaImageLoader = MediaImageLoader(),
                        useHybridWebEngine = true,
                        uiPreferencesStore = UiPreferencesStore(appContext.filesDir),
                        viewedHistoryStore = ViewedHistoryStore(appContext.filesDir),
                        isOnlineProvider = { checkNetworkOnline(appContext) },
                        externalUriHandler = { uri ->
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                appContext.startActivity(intent)
                            } catch (_: Exception) {
                                // Ignore when no browser/handler is available
                            }
                        }
                    ) as T
                }
            }
        }

        fun checkNetworkOnline(context: Context): Boolean {
            return try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return false
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } catch (_: Throwable) {
                false
            }
        }
    }
}
