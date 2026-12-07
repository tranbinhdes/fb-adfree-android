package com.fb.adfree.ai

import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.ReelItem
import com.fb.adfree.domain.StoryBucket

class LocalAiAdFilter(private val classifier: OnDeviceAdClassifier) {

    private val autoLearnLock = Any()
    private val autoLearnedIds = LinkedHashSet<String>()

    fun filterFeedPosts(posts: List<FeedPost>): FilterBatchResult<FeedPost> {
        val clean = ArrayList<FeedPost>(posts.size)
        val blocked = ArrayList<Pair<FeedPost, AdPrediction>>()
        val reasons = ArrayList<String>()

        for (post in posts) {
            val input = toDetectionInput(post)
            val prediction = classifier.predict(input)
            if (prediction.isAd) {
                blocked += post to prediction
                reasons += formatReason(post.id, prediction)
                maybeConservativeAutoLearn(post, input)
            } else {
                clean += post
            }
        }

        return FilterBatchResult(
            cleanItems = clean,
            blockedItems = blocked,
            stats = AdShieldStats(
                totalScanned = posts.size,
                blockedCount = blocked.size,
                feedBlockedCount = blocked.size,
                storiesBlockedCount = 0,
                reelsBlockedCount = 0,
                lastBlockedReasons = reasons.takeLast(MAX_RECENT_REASONS),
                learnedSamplesCount = classifier.learnedCount()
            )
        )
    }

    fun filterStories(stories: List<StoryBucket>): FilterBatchResult<StoryBucket> {
        val clean = ArrayList<StoryBucket>(stories.size)
        val blocked = ArrayList<Pair<StoryBucket, AdPrediction>>()
        val reasons = ArrayList<String>()

        for (story in stories) {
            val combinedText = story.slides.joinToString(" ") { it.textOverlay }
            val input = AdDetectionInput(
                id = story.id,
                text = combinedText,
                authorName = story.authorName,
                linkUrl = null,
                ctaLabel = null,
                metadata = story.metadata,
                uiSignals = story.uiSignals
            )
            val prediction = classifier.predict(input)
            if (prediction.isAd) {
                blocked += story to prediction
                reasons += formatReason(story.id, prediction)
            } else {
                clean += story
            }
        }

        return FilterBatchResult(
            cleanItems = clean,
            blockedItems = blocked,
            stats = AdShieldStats(
                totalScanned = stories.size,
                blockedCount = blocked.size,
                feedBlockedCount = 0,
                storiesBlockedCount = blocked.size,
                reelsBlockedCount = 0,
                lastBlockedReasons = reasons.takeLast(MAX_RECENT_REASONS),
                learnedSamplesCount = classifier.learnedCount()
            )
        )
    }

    fun filterReels(reels: List<ReelItem>): FilterBatchResult<ReelItem> {
        val clean = ArrayList<ReelItem>(reels.size)
        val blocked = ArrayList<Pair<ReelItem, AdPrediction>>()
        val reasons = ArrayList<String>()

        for (reel in reels) {
            val input = AdDetectionInput(
                id = reel.id,
                text = "${reel.caption} ${reel.audioTitle}".trim(),
                authorName = reel.creatorName,
                linkUrl = null,
                ctaLabel = null,
                metadata = reel.metadata,
                uiSignals = reel.uiSignals
            )
            val prediction = classifier.predict(input)
            if (prediction.isAd) {
                blocked += reel to prediction
                reasons += formatReason(reel.id, prediction)
            } else {
                clean += reel
            }
        }

        return FilterBatchResult(
            cleanItems = clean,
            blockedItems = blocked,
            stats = AdShieldStats(
                totalScanned = reels.size,
                blockedCount = blocked.size,
                feedBlockedCount = 0,
                storiesBlockedCount = 0,
                reelsBlockedCount = blocked.size,
                lastBlockedReasons = reasons.takeLast(MAX_RECENT_REASONS),
                learnedSamplesCount = classifier.learnedCount()
            )
        )
    }

    fun learnFeedback(input: AdDetectionInput, isAd: Boolean): AdPrediction {
        return classifier.learn(input, isAd = isAd)
    }

    fun learnFeedback(post: FeedPost, isAd: Boolean): AdPrediction {
        return classifier.learn(toDetectionInput(post), isAd = isAd)
    }

    fun resetAdaptation() {
        classifier.resetLearnedState()
        synchronized(autoLearnLock) {
            autoLearnedIds.clear()
        }
    }

    private fun maybeConservativeAutoLearn(post: FeedPost, input: AdDetectionInput) {
        val metadataConfirmed = !post.metadata.adId.isNullOrBlank() || post.metadata.isSponsored
        if (!metadataConfirmed) return

        val shouldLearn = synchronized(autoLearnLock) {
            autoLearnedIds.size < MAX_AUTO_LEARN_PER_SESSION && autoLearnedIds.add(post.id)
        }
        if (shouldLearn) {
            classifier.learn(input, isAd = true, learningRate = AUTO_LEARN_RATE)
        }
    }

    private fun toDetectionInput(post: FeedPost): AdDetectionInput {
        return AdDetectionInput(
            id = post.id,
            text = post.text,
            authorName = post.authorName,
            linkUrl = post.linkUrl,
            ctaLabel = post.ctaLabel,
            metadata = post.metadata,
            uiSignals = post.uiSignals
        )
    }

    private fun formatReason(id: String, prediction: AdPrediction): String {
        val topSignals = prediction.triggeredSignals.take(3).joinToString(", ")
        return if (topSignals.isEmpty()) {
            "$id (p=${"%.2f".format(prediction.probability)})"
        } else {
            "$id [$topSignals] (p=${"%.2f".format(prediction.probability)})"
        }
    }

    companion object {
        private const val MAX_RECENT_REASONS = 10
        private const val MAX_AUTO_LEARN_PER_SESSION = 16
        private const val AUTO_LEARN_RATE = 0.08
    }
}
