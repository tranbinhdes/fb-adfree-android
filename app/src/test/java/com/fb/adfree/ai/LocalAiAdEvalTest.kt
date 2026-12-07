package com.fb.adfree.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalAiAdEvalTest {

    @Test
    fun packagedModelMeetsPrecisionRecallAndFalsePositiveTargetsOnEvalDataset() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val classifier = OnDeviceAdClassifier.fromAsset(context)
        val embeddedClassifier = OnDeviceAdClassifier.defaultEmbedded()

        val datasetJson = context.assets.open("ai/ad_eval_dataset.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val root = JSONObject(datasetJson)
        val samples = root.getJSONArray("samples")

        val sampleCount = samples.length()
        assertTrue("Eval dataset must contain >= 60 samples, got $sampleCount", sampleCount >= 60)

        var tp = 0
        var fp = 0
        var tn = 0
        var fn = 0
        val mismatches = mutableListOf<String>()

        for (i in 0 until sampleCount) {
            val item = samples.getJSONObject(i)
            val id = item.getString("id")
            val label = item.getInt("label")
            val metaJson = item.optJSONObject("metadata") ?: JSONObject()
            val uiJson = item.optJSONObject("uiSignals") ?: JSONObject()

            val input = AdDetectionInput(
                id = id,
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
                uiSignals = PostUiSignals(
                    hasSponsoredBadge = uiJson.optBoolean("hasSponsoredBadge", false),
                    hasObfuscatedBadge = uiJson.optBoolean("hasObfuscatedBadge", false),
                    hasPaidPartnershipLabel = uiJson.optBoolean("hasPaidPartnershipLabel", false),
                    hasCtaFooterButton = uiJson.optBoolean("hasCtaFooterButton", false),
                    hasAdChoicesMenu = uiJson.optBoolean("hasAdChoicesMenu", false),
                    hasExternalShopCard = uiJson.optBoolean("hasExternalShopCard", false),
                    hasLeadGenFormCard = uiJson.optBoolean("hasLeadGenFormCard", false),
                    isMidCardAdSlot = uiJson.optBoolean("isMidCardAdSlot", false)
                )
            )

            val pred = classifier.predict(input)
            val embeddedPred = embeddedClassifier.predict(input)
            assertEquals(
                "Embedded model must match packaged asset prediction for $id",
                pred.isAd,
                embeddedPred.isAd
            )
            assertEquals(
                "Embedded probability must match packaged asset probability for $id",
                pred.probability,
                embeddedPred.probability,
                1e-6
            )

            assertTrue("Probability out of [0,1] for $id", pred.probability in 0.0..1.0)
            assertTrue("Confidence out of [0,1] for $id", pred.confidenceScore in 0.0..1.0)

            when {
                label == 1 && pred.isAd -> tp++
                label == 0 && pred.isAd -> {
                    fp++
                    mismatches += "FP:$id(p=${"%.3f".format(pred.probability)})"
                }
                label == 0 && !pred.isAd -> tn++
                else -> {
                    fn++
                    mismatches += "FN:$id(p=${"%.3f".format(pred.probability)})"
                }
            }
        }

        val precision = if (tp + fp > 0) tp.toDouble() / (tp + fp) else 0.0
        val recall = if (tp + fn > 0) tp.toDouble() / (tp + fn) else 0.0
        val falsePositiveRate = if (fp + tn > 0) fp.toDouble() / (fp + tn) else 0.0

        println(
            "LocalAiAdEvalTest: samples=$sampleCount TP=$tp FP=$fp TN=$tn FN=$fn " +
                "precision=${"%.4f".format(precision)} recall=${"%.4f".format(recall)} " +
                "fpr=${"%.4f".format(falsePositiveRate)} mismatches=$mismatches"
        )

        assertTrue("Expected precision >= 0.85, got $precision ($mismatches)", precision >= 0.85)
        assertTrue("Expected recall >= 0.85, got $recall ($mismatches)", recall >= 0.85)
        assertTrue("Expected FPR <= 0.05, got $falsePositiveRate ($mismatches)", falsePositiveRate <= 0.05)
    }

    @Test
    fun offlineInferenceProducesIdenticalResultsWithoutNetworkAccess() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val classifier = OnDeviceAdClassifier.fromAsset(context)

        val obfuscatedInput = AdDetectionInput(
            id = "offline_obf_1",
            text = "Đ ư ợ c  t à i  t r ợ · Khóa học lập trình Android giảm 40% hôm nay, đăng ký ngay!",
            authorName = "CodePro Academy",
            linkUrl = "https://codepro.vn?utm_source=fb",
            ctaLabel = "Đăng ký ngay"
        )
        val organicInput = AdDetectionInput(
            id = "offline_org_1",
            text = "Mình cần pass lại cuốn sách Clean Architecture còn mới nguyên 120k ở Hà Nội.",
            authorName = "Phạm Nam"
        )

        val firstAd = classifier.predict(obfuscatedInput)
        val secondAd = classifier.predict(obfuscatedInput)
        val firstOrg = classifier.predict(organicInput)

        assertTrue(firstAd.isAd)
        assertEquals(firstAd, secondAd)
        assertTrue(!firstOrg.isAd)
    }
}
