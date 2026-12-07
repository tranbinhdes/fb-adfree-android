package com.fb.adfree.data

import org.json.JSONObject
import java.io.File

data class UserUxPreferences(
    val stickyFacebookNavbar: Boolean = true,
    val hideSuggestedPosts: Boolean = true,
    val hidePeopleYouMayKnow: Boolean = false,
    val hideFeedReelsTray: Boolean = false,
    val amoledBlackMode: Boolean = false,
    val isDesktopMode: Boolean = false,
    val phoneNotificationsEnabled: Boolean = true,
    val stealthStoryMode: Boolean = false,
    val blockMessengerSeenTyping: Boolean = false,
    val confirmBeforeLikeOrAddFriend: Boolean = false,
    val disableFeedVideoAutoplay: Boolean = false,
    val hideStoriesTray: Boolean = false,
    val autoTranslateAllLanguages: Boolean = false,
    val aiVideoSubtitlesEnabled: Boolean = false,
    val themeMode: String = "auto", // "auto", "light", "dark"
    val appLanguage: String = "auto", // "auto", "vi", "en", "ja", "ko", "zh"
    val textZoomPercent: Int = 100,
    val menuVerticalOffsetPx: Float = 0f
)

/**
 * Persists user-customizable UX & feed-cleanliness preferences locally on device.
 */
class UiPreferencesStore(private val filesDir: File) {

    private val prefsFile: File
        get() = File(filesDir, FILE_NAME)

    fun load(): UserUxPreferences {
        val file = prefsFile
        if (!file.exists() || !file.isFile) return UserUxPreferences()
        return try {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            UserUxPreferences(
                stickyFacebookNavbar = json.optBoolean("stickyFacebookNavbar", true),
                hideSuggestedPosts = json.optBoolean("hideSuggestedPosts", true),
                hidePeopleYouMayKnow = json.optBoolean("hidePeopleYouMayKnow", false),
                hideFeedReelsTray = json.optBoolean("hideFeedReelsTray", false),
                amoledBlackMode = json.optBoolean("amoledBlackMode", false),
                isDesktopMode = json.optBoolean("isDesktopMode", false),
                phoneNotificationsEnabled = json.optBoolean("phoneNotificationsEnabled", true),
                stealthStoryMode = json.optBoolean("stealthStoryMode", false),
                blockMessengerSeenTyping = json.optBoolean("blockMessengerSeenTyping", false),
                confirmBeforeLikeOrAddFriend = json.optBoolean("confirmBeforeLikeOrAddFriend", false),
                disableFeedVideoAutoplay = json.optBoolean("disableFeedVideoAutoplay", false),
                hideStoriesTray = json.optBoolean("hideStoriesTray", false),
                autoTranslateAllLanguages = json.optBoolean("autoTranslateAllLanguages", false),
                aiVideoSubtitlesEnabled = json.optBoolean("aiVideoSubtitlesEnabled", false),
                themeMode = json.optString("themeMode", "auto").takeIf { it in setOf("auto", "light", "dark") } ?: "auto",
                appLanguage = json.optString("appLanguage", "auto").takeIf { it in setOf("auto", "vi", "en", "ja", "ko", "zh") } ?: "auto",
                textZoomPercent = json.optInt("textZoomPercent", 100).coerceIn(90, 120),
                menuVerticalOffsetPx = json.optDouble("menuVerticalOffsetPx", 0.0).toFloat()
            )
        } catch (_: Exception) {
            UserUxPreferences()
        }
    }

    fun save(prefs: UserUxPreferences) {
        try {
            if (!filesDir.exists()) filesDir.mkdirs()
            val json = JSONObject()
                .put("stickyFacebookNavbar", prefs.stickyFacebookNavbar)
                .put("hideSuggestedPosts", prefs.hideSuggestedPosts)
                .put("hidePeopleYouMayKnow", prefs.hidePeopleYouMayKnow)
                .put("hideFeedReelsTray", prefs.hideFeedReelsTray)
                .put("amoledBlackMode", prefs.amoledBlackMode)
                .put("isDesktopMode", prefs.isDesktopMode)
                .put("phoneNotificationsEnabled", prefs.phoneNotificationsEnabled)
                .put("stealthStoryMode", prefs.stealthStoryMode)
                .put("blockMessengerSeenTyping", prefs.blockMessengerSeenTyping)
                .put("confirmBeforeLikeOrAddFriend", prefs.confirmBeforeLikeOrAddFriend)
                .put("disableFeedVideoAutoplay", prefs.disableFeedVideoAutoplay)
                .put("hideStoriesTray", prefs.hideStoriesTray)
                .put("autoTranslateAllLanguages", prefs.autoTranslateAllLanguages)
                .put("aiVideoSubtitlesEnabled", prefs.aiVideoSubtitlesEnabled)
                .put("themeMode", prefs.themeMode)
                .put("appLanguage", prefs.appLanguage)
                .put("textZoomPercent", prefs.textZoomPercent.coerceIn(90, 120))
                .put("menuVerticalOffsetPx", prefs.menuVerticalOffsetPx.toDouble())
            prefsFile.writeText(json.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
            // Ignore IO failure
        }
    }

    companion object {
        const val FILE_NAME = "fb_ui_ux_prefs.json"
    }
}
