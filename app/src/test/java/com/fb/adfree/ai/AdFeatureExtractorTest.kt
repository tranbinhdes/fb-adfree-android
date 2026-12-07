package com.fb.adfree.ai

import com.fb.adfree.domain.PostMetadata
import com.fb.adfree.domain.PostUiSignals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class AdFeatureExtractorTest {

    @Test
    fun normalizesNfdToNfcStripsZeroWidthAndDeobfuscatesSpacedLetters() {
        val nfdVietnamese = Normalizer.normalize("Được tài trợ", Normalizer.Form.NFD)
        val obfuscated = "S\u200Bp\u200Bo\u200Bn\u200Bs\u200Bo\u200Br\u200Be\u200Bd · Đ ư ợ c  t à i  t r ợ · $nfdVietnamese"

        val result = AdFeatureExtractor.normalizeAndDeobfuscate(obfuscated)

        assertTrue("Spaced/zero-width obfuscation should be flagged", result.obfuscationDetected)
        assertTrue(result.normalized.lowercase().contains("sponsored"))
        assertTrue(result.normalized.lowercase().contains("được tài trợ"))
        assertFalse(result.normalized.contains("\u200B"))
    }

    @Test
    fun collapsesPunctuationObfuscatedWordsWithoutCorruptingNormalUrls() {
        val obf = AdFeatureExtractor.normalizeAndDeobfuscate("S.p.o.n.s.o.r.e.d · T·à·i t·r·ợ")
        assertTrue(obf.obfuscationDetected)
        assertTrue(obf.normalized.lowercase().contains("sponsored"))

        val normal = AdFeatureExtractor.normalizeAndDeobfuscate(
            "Mình cần pass lại chiếc áo Uniqlo size M giá 250k ở quận 1."
        )
        assertFalse("Normal Vietnamese post must not trigger obfuscation flag", normal.obfuscationDetected)
    }

    @Test
    fun extractsDeterministicFixedLengthFeaturesWithApkMetadataAndUiSignals() {
        val input = AdDetectionInput(
            id = "post_1",
            text = "S p o n s o r e d · Giảm 40% hôm nay, mua ngay link ở bio!",
            authorName = "GlowSkin Official",
            linkUrl = "https://glowskin.vn/promo?utm_source=fb&fbclid=abc123",
            ctaLabel = "Mua ngay",
            metadata = PostMetadata(
                isSponsored = true,
                isSponsoredStory = false,
                hasSponsoredData = true,
                adId = "ad_42",
                adGroupId = "ag_42",
                campaignId = "cmp_42",
                adClientToken = "tok_42",
                isBoostedPost = true,
                isPaidPartnership = false,
                commercialUnitType = "SPONSORED_FEED_UNIT",
                ctaType = "SHOP_NOW",
                trackingNodesCount = 5,
                externalDomain = "glowskin.vn"
            ),
            uiSignals = PostUiSignals(
                hasSponsoredBadge = true,
                hasObfuscatedBadge = true,
                hasPaidPartnershipLabel = false,
                hasCtaFooterButton = true,
                hasAdChoicesMenu = true,
                hasExternalShopCard = true,
                hasLeadGenFormCard = false,
                isMidCardAdSlot = false
            )
        )

        val first = AdFeatureExtractor.extract(input)
        val second = AdFeatureExtractor.extract(input)

        assertEquals(AdFeatureExtractor.TOTAL_FEATURE_COUNT, first.vector.size)
        assertArrayEquals(first.vector, second.vector, 1e-12)
        assertEquals(1.0, first.vector[0], 0.0) // disclosure_phrase
        assertEquals(1.0, first.vector[1], 0.0) // spaced_obfuscation
        assertEquals(1.0, first.vector[2], 0.0) // commercial_cta
        assertEquals(1.0, first.vector[7], 0.0) // ad_tracking_token
        assertEquals(1.0, first.vector[15], 0.0) // meta:is_sponsored
        assertEquals(0.5, first.vector[26], 1e-9) // tracking_nodes_normalized (5/10)
        assertEquals(1.0, first.vector[28], 0.0) // ui:has_sponsored_badge
        assertEquals(1.0, first.vector[33], 0.0) // ui:has_external_shop_card
    }

    @Test
    fun extractsOrganicHardNegativeSignalsCleanly() {
        val input = AdDetectionInput(
            id = "org_1",
            text = "Mình cần pass lại chiếc máy ảnh mua nhầm, không nhận PR hay booking gì đâu. Ai biết chỗ nào kiểm tra máy uy tín chỉ mình với.",
            authorName = "Nguyễn Tuấn"
        )

        val extracted = AdFeatureExtractor.extract(input)
        assertEquals(0.0, extracted.vector[0], 0.0)
        assertEquals(1.0, extracted.vector[11], 0.0) // organic:pass_secondhand
        assertEquals(1.0, extracted.vector[12], 0.0) // organic:honest_review
        assertEquals(1.0, extracted.vector[13], 0.0) // organic:question_advice
    }

    @Test
    fun stripsZeroWidthBetweenBaseLetterAndCombiningMarkBeforeNfcComposition() {
        val sneakyNfd = "Đươ\u200B\u0323c ta\u200B\u0300i trơ\u200B\u0323 · Mua ngay"
        val input = AdDetectionInput(
            id = "sneaky_nfd_zw",
            text = sneakyNfd,
            authorName = "Promo Shop"
        )

        val extracted = AdFeatureExtractor.extract(input)
        assertTrue(extracted.obfuscationDetected)
        assertTrue(extracted.normalizedText.lowercase().contains("được tài trợ"))
        assertEquals(1.0, extracted.vector[0], 0.0) // text:disclosure_phrase
        assertEquals(1.0, extracted.vector[1], 0.0) // text:spaced_obfuscation

        val prediction = OnDeviceAdClassifier.defaultEmbedded().predict(input)
        assertTrue(
            "Sneaky NFD + ZWSP between base vowel and combining mark must classify as ad",
            prediction.isAd
        )
    }
}
