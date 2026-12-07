package com.fb.adfree.ai

import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals

data class AdDetectionInput(
    val id: String,
    val text: String,
    val authorName: String,
    val linkUrl: String? = null,
    val ctaLabel: String? = null,
    val metadata: PostMetadata = PostMetadata(),
    val uiSignals: PostUiSignals = PostUiSignals()
)

data class AdPrediction(
    val isAd: Boolean,
    val probability: Double,
    val confidenceScore: Double,
    val triggeredSignals: List<String>
)

data class AdShieldStats(
    val totalScanned: Int = 0,
    val blockedCount: Int = 0,
    val feedBlockedCount: Int = 0,
    val storiesBlockedCount: Int = 0,
    val reelsBlockedCount: Int = 0,
    val lastBlockedReasons: List<String> = emptyList(),
    val learnedSamplesCount: Int = 0
)

data class FilterBatchResult<T>(
    val cleanItems: List<T>,
    val blockedItems: List<Pair<T, AdPrediction>>,
    val stats: AdShieldStats
)
