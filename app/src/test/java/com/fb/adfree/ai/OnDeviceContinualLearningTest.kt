package com.fb.adfree.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fb.adfree.domain.FeedPost
import com.fb.adfree.domain.PostMetadata
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnDeviceContinualLearningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun unseenPromotionalPhraseCrossesThresholdAfterOfflineLearning() {
        val classifier = OnDeviceAdClassifier.defaultEmbedded()
        val unseenPromo = AdDetectionInput(
            id = "unseen_promo_1",
            text = "Secret drop tomorrow night — grab the Z99 titanium bundle before midnight.",
            authorName = "Z99 Collective"
        )

        val baseline = classifier.predict(unseenPromo)
        assertFalse("Baseline should not classify unseen neutral-looking drop as ad", baseline.isAd)
        assertEquals(0, classifier.learnedCount())

        var previousProb = baseline.probability
        var adapted = baseline
        repeat(4) {
            adapted = classifier.learn(unseenPromo, isAd = true)
            assertTrue(
                "Probability should increase monotonically on positive feedback",
                adapted.probability > previousProb
            )
            previousProb = adapted.probability
        }

        assertTrue("Adapted classifier should now detect the unseen promo as an ad", adapted.isAd)
        assertEquals(4, classifier.learnedCount())
        assertTrue(adapted.triggeredSignals.contains("model:continual_adapted"))
    }

    @Test
    fun adaptationStorePersistsReloadsAndResetsBaselineAcrossRestarts() {
        val store = AdModelAdaptationStore(tempFolder.newFolder("ai_store"))
        val classifier1 = OnDeviceAdClassifier.defaultEmbedded()
        val unseenPromo = AdDetectionInput(
            id = "persist_promo_1",
            text = "Mở bán giới hạn bộ sưu tập X99 vào 20h tối nay cho thành viên VIP.",
            authorName = "X99 Collective"
        )

        val baselinePred = classifier1.predict(unseenPromo)
        assertFalse(baselinePred.isAd)

        repeat(4) {
            classifier1.learn(unseenPromo, isAd = true)
        }
        assertTrue(classifier1.predict(unseenPromo).isAd)

        store.save(classifier1)

        // Simulate app restart with fresh classifier instance
        val classifier2 = OnDeviceAdClassifier.defaultEmbedded()
        assertFalse(classifier2.predict(unseenPromo).isAd)

        val loaded = store.loadInto(classifier2)
        assertTrue(loaded)
        assertEquals(classifier1.learnedCount(), classifier2.learnedCount())
        assertTrue(classifier2.predict(unseenPromo).isAd)
        assertEquals(
            classifier1.predict(unseenPromo).probability,
            classifier2.predict(unseenPromo).probability,
            1e-9
        )

        // Reset restores exact baseline
        classifier2.resetLearnedState()
        store.clear()
        assertEquals(0, classifier2.learnedCount())
        val afterReset = classifier2.predict(unseenPromo)
        assertFalse(afterReset.isAd)
        assertEquals(baselinePred.probability, afterReset.probability, 1e-9)

        val classifier3 = OnDeviceAdClassifier.defaultEmbedded()
        assertFalse(store.loadInto(classifier3))
    }

    @Test
    fun continualLearningAndConservativeAutoLearningPreserveEvalBenchmarks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val classifier = OnDeviceAdClassifier.fromAsset(context)
        val filter = LocalAiAdFilter(classifier)

        // 1. User marks unseen promo posts as ads
        val userReported = FeedPost(
            id = "user_reported_ad_1",
            authorId = "u_x99",
            authorName = "Nebula Drop",
            authorInitials = "ND",
            authorAvatarColorHex = 0xFF1877F2,
            timestampLabel = "5m",
            text = "Nebula early-access drop opens tonight at 8pm for members."
        )
        repeat(3) {
            filter.learnFeedback(userReported, isAd = true)
        }

        // 2. Conservative auto-learning during feed filtering of metadata-confirmed ads
        val confirmedAds = listOf(
            FeedPost(
                id = "meta_ad_auto_1",
                authorId = "b1",
                authorName = "Aurora Brand",
                authorInitials = "AB",
                authorAvatarColorHex = 0xFF1877F2,
                timestampLabel = "Sponsored",
                text = "Aurora ceramic mug built for quiet mornings.",
                metadata = PostMetadata(isSponsored = true, adId = "ad_auto_1")
            ),
            FeedPost(
                id = "meta_ad_auto_2",
                authorId = "b2",
                authorName = "Veloce Studio",
                authorInitials = "VS",
                authorAvatarColorHex = 0xFF0A78BE,
                timestampLabel = "Sponsored",
                text = "Veloce commuter pack for daily rides.",
                metadata = PostMetadata(isSponsored = true, adId = "ad_auto_2")
            )
        )
        val batchResult = filter.filterFeedPosts(confirmedAds)
        assertEquals(0, batchResult.cleanItems.size)
        assertTrue(batchResult.stats.learnedSamplesCount >= 5)

        // 3. Re-evaluate on full 72-sample independent benchmark
        val datasetJson = context.assets.open("ai/ad_eval_dataset.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val samples = JSONObject(datasetJson).getJSONArray("samples")

        var tp = 0
        var fp = 0
        var tn = 0
        var fn = 0
        for (i in 0 until samples.length()) {
            val item = samples.getJSONObject(i)
            val label = item.getInt("label")
            val metaJson = item.optJSONObject("metadata") ?: JSONObject()
            val uiJson = item.optJSONObject("uiSignals") ?: JSONObject()
            val input = AdDetectionInput(
                id = item.getString("id"),
                text = item.getString("text"),
                authorName = item.getString("authorName"),
                linkUrl = if (item.isNull("linkUrl")) null else item.optString("linkUrl", null),
                ctaLabel = if (item.isNull("ctaLabel")) null else item.optString("ctaLabel", null),
                metadata = PostMetadata(
                    isSponsored = metaJson.optBoolean("isSponsored", false),
                    isSponsoredStory = metaJson.optBoolean("isSponsoredStory", false),
                    hasSponsoredData = metaJson.optBoolean("hasSponsoredData", false),
                    adId = metaJson.optString("adId", "").ifBlank { null },
                    adGroupId = metaJson.optString("adGroupId", "").ifBlank { null },
                    campaignId = metaJson.optString("campaignId", "").ifBlank { null },
                    adClientToken = metaJson.optString("adClientToken", "").ifBlank { null },
                    isBoostedPost = metaJson.optBoolean("isBoostedPost", false),
                    isPaidPartnership = metaJson.optBoolean("isPaidPartnership", false),
                    commercialUnitType = metaJson.optString("commercialUnitType", "").ifBlank { null },
                    ctaType = metaJson.optString("ctaType", "").ifBlank { null },
                    trackingNodesCount = metaJson.optInt("trackingNodesCount", 0),
                    externalDomain = metaJson.optString("externalDomain", "").ifBlank { null }
                ),
                uiSignals = PostUiSignalsCompat.fromJson(uiJson)
            )
            val pred = classifier.predict(input)
            when {
                label == 1 && pred.isAd -> tp++
                label == 0 && pred.isAd -> fp++
                label == 0 && !pred.isAd -> tn++
                else -> fn++
            }
        }

        val precision = tp.toDouble() / (tp + fp)
        val recall = tp.toDouble() / (tp + fn)
        val fpr = fp.toDouble() / (fp + tn)

        assertTrue("Precision degraded below 0.85 after continual learning: $precision", precision >= 0.85)
        assertTrue("Recall degraded below 0.85 after continual learning: $recall", recall >= 0.85)
        assertTrue("FPR exceeded 0.05 after continual learning: $fpr", fpr <= 0.05)

        // Verify resetAdaptation clears both classifier learned state and session auto-learn cache
        filter.resetAdaptation()
        assertEquals(0, classifier.learnedCount())
    }

    @Test
    fun concurrentLearnAndPredictAreThreadSafe() {
        val classifier = OnDeviceAdClassifier.defaultEmbedded()
        val pool = Executors.newFixedThreadPool(4)
        val sample = AdDetectionInput(
            id = "concurrent_1",
            text = "Midnight launch special bundle for subscribers",
            authorName = "Nova Club"
        )

        repeat(40) { idx ->
            pool.submit {
                if (idx % 2 == 0) {
                    val pred = classifier.learn(sample, isAd = true, learningRate = 0.2)
                    assertTrue(pred.probability in 0.0..1.0)
                } else {
                    val pred = classifier.predict(sample)
                    assertTrue(pred.probability in 0.0..1.0)
                }
            }
        }

        pool.shutdown()
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS))
        assertEquals(20, classifier.learnedCount())
    }
}

private object PostUiSignalsCompat {
    fun fromJson(uiJson: JSONObject) = com.fb.adfree.domain.PostUiSignals(
        hasSponsoredBadge = uiJson.optBoolean("hasSponsoredBadge", false),
        hasObfuscatedBadge = uiJson.optBoolean("hasObfuscatedBadge", false),
        hasPaidPartnershipLabel = uiJson.optBoolean("hasPaidPartnershipLabel", false),
        hasCtaFooterButton = uiJson.optBoolean("hasCtaFooterButton", false),
        hasAdChoicesMenu = uiJson.optBoolean("hasAdChoicesMenu", false),
        hasExternalShopCard = uiJson.optBoolean("hasExternalShopCard", false),
        hasLeadGenFormCard = uiJson.optBoolean("hasLeadGenFormCard", false),
        isMidCardAdSlot = uiJson.optBoolean("isMidCardAdSlot", false)
    )
}
