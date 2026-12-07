package com.fb.adfree.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FacebookModelsTest {

    @Test
    fun reactionTypesExposeExactApiKeysAndLabels() {
        assertEquals(7, ReactionType.entries.size)
        assertEquals("LIKE", ReactionType.LIKE.apiKey)
        assertEquals("LOVE", ReactionType.LOVE.apiKey)
        assertEquals("SUPPORT", ReactionType.CARE.apiKey)
        assertEquals("HAHA", ReactionType.HAHA.apiKey)
        assertEquals("WOW", ReactionType.WOW.apiKey)
        assertEquals("SORRY", ReactionType.SAD.apiKey)
        assertEquals("ANGER", ReactionType.ANGRY.apiKey)
    }

    @Test
    fun feedPostStoryAndReelDefaultsMatchSpecContract() {
        val comment = CommentItem(
            id = "c1",
            authorId = "u_viewer",
            authorName = "Minh",
            authorInitials = "M",
            authorAvatarColorHex = 0xFF1877F2,
            text = "Looks great!",
            timestampLabel = "2m",
            isViewerAuthor = true
        )
        assertTrue(comment.isViewerAuthor)
        assertFalse(comment.isLikedByViewer)
        assertNull(comment.parentCommentId)

        val post = FeedPost(
            id = "p1",
            authorId = "u1",
            authorName = "Lan",
            authorInitials = "L",
            authorAvatarColorHex = 0xFF31A24C,
            timestampLabel = "5m",
            text = "Hello world",
            comments = listOf(comment)
        )
        assertEquals("Public", post.privacyLabel)
        assertEquals(1.33f, post.mediaAspectRatio, 0.001f)
        assertFalse(post.metadata.isSponsored)
        assertFalse(post.uiSignals.hasSponsoredBadge)

        val reel = ReelItem(
            id = "r1",
            creatorId = "u2",
            creatorName = "Nam",
            creatorInitials = "N",
            creatorAvatarColorHex = 0xFF1877F2,
            caption = "Morning coffee",
            audioTitle = "Lo-Fi",
            previewColorHex = 0xFF1C2B33,
            durationSeconds = 18,
            likeCount = 120,
            commentCount = 1,
            shareCount = 4,
            comments = listOf(comment)
        )
        assertEquals(1, reel.comments.size)
        assertFalse(reel.isLikedByViewer)
    }

    @Test
    fun authSessionSealedVariantsHoldExpectedPayloads() {
        val viewer = UserProfile(
            id = "me",
            name = "Viewer",
            avatarColorHex = 0xFF1877F2,
            avatarInitials = "V"
        )
        val loggedOut: AuthSession = AuthSession.LoggedOut
        val authed: AuthSession = AuthSession.Authenticated(
            userId = "me",
            accessToken = "tok",
            cookies = mapOf("c_user" to "123"),
            viewer = viewer
        )

        assertTrue(loggedOut is AuthSession.LoggedOut)
        assertEquals(null, SavedAccount.keyForSession(loggedOut))
        assertEquals("auth_me", SavedAccount.keyForSession(authed))
        assertEquals("123", (authed as AuthSession.Authenticated).cookies["c_user"])
    }
}
