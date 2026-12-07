package com.fb.adfree.ai

import java.text.Normalizer
import kotlin.math.min
import kotlin.math.sqrt

data class ExtractedFeatures(
    val vector: DoubleArray,
    val normalizedText: String,
    val normalizedAuthor: String,
    val obfuscationDetected: Boolean,
    val activeSignals: List<String>
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExtractedFeatures) return false
        return vector.contentEquals(other.vector) &&
            normalizedText == other.normalizedText &&
            normalizedAuthor == other.normalizedAuthor &&
            obfuscationDetected == other.obfuscationDetected &&
            activeSignals == other.activeSignals
    }

    override fun hashCode(): Int {
        var result = vector.contentHashCode()
        result = 31 * result + normalizedText.hashCode()
        result = 31 * result + normalizedAuthor.hashCode()
        result = 31 * result + obfuscationDetected.hashCode()
        result = 31 * result + activeSignals.hashCode()
        return result
    }
}

object AdFeatureExtractor {
    const val EXPLICIT_FEATURE_COUNT = 36
    const val HASH_FEATURE_COUNT = 64
    const val TOTAL_FEATURE_COUNT = EXPLICIT_FEATURE_COUNT + HASH_FEATURE_COUNT

    val FEATURE_NAMES: List<String> = listOf(
        "text:disclosure_phrase",            // 0
        "text:spaced_obfuscation",           // 1
        "text:commercial_cta",               // 2
        "cta:commercial_label",              // 3
        "cta:present",                       // 4
        "text:promo_urgency",                // 5
        "text:price_mention",                // 6
        "url:ad_tracking_token",             // 7
        "url:external_shop",                 // 8
        "url:present",                       // 9
        "author:brand_hint",                 // 10
        "organic:pass_secondhand",           // 11
        "organic:honest_review",             // 12
        "organic:question_advice",           // 13
        "organic:community_event",           // 14
        "meta:is_sponsored",                 // 15
        "meta:is_sponsored_story",           // 16
        "meta:has_sponsored_data",           // 17
        "meta:has_ad_id",                    // 18
        "meta:has_ad_group_id",              // 19
        "meta:has_campaign_id",              // 20
        "meta:has_ad_client_token",          // 21
        "meta:is_boosted_post",              // 22
        "meta:is_paid_partnership",          // 23
        "meta:has_commercial_unit_type",     // 24
        "meta:has_commercial_cta_type",      // 25
        "meta:tracking_nodes_normalized",    // 26
        "meta:has_external_domain",          // 27
        "ui:has_sponsored_badge",            // 28
        "ui:has_obfuscated_badge",           // 29
        "ui:has_paid_partnership_label",     // 30
        "ui:has_cta_footer_button",          // 31
        "ui:has_ad_choices_menu",            // 32
        "ui:has_external_shop_card",         // 33
        "ui:has_lead_gen_form_card",         // 34
        "ui:is_mid_card_ad_slot"             // 35
    )

    private val ZERO_WIDTH_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF\\u00AD\\u034F\\u180E]")
    private val PUNCT_SPACED_LETTERS_REGEX = Regex("(?<![\\p{L}\\p{N}])\\p{L}(?:[.\\u00B7\\u2022\\-_|/]\\p{L}){3,}(?![\\p{L}\\p{N}])")
    private val SPACE_SEPARATED_LETTERS_REGEX = Regex("(?<![\\p{L}\\p{N}])\\p{L}(?: \\p{L}){2,}(?![\\p{L}\\p{N}])")
    private val MULTI_WHITESPACE_REGEX = Regex("\\s+")
    private val TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}_]+")

    private val DISCLOSURE_REGEX = Regex(
        "(?:\\bsponsored\\b|\\bpaid partnership\\b|\\badvertisement\\b|\\bpromoted post\\b|" +
            "\\bđược tài trợ\\b|\\btài trợ bởi\\b|\\bđối tác trả phí\\b|\\btin tài trợ\\b|" +
            "\\bbài viết được tài trợ\\b|\\bquảng cáo\\b)"
    )
    private val COMPACT_DISCLOSURE_REGEX = Regex(
        "(?:sponsored|paidpartnership|đượctàitrợ|tàitrợbởi|tàitrợ|đốitáctrảphí|tintàitrợ|quảngcáo)"
    )

    private val COMMERCIAL_CTA_REGEX = Regex(
        "(?:\\bshop now\\b|\\blearn more\\b|\\binstall now\\b|\\bget offer\\b|\\bsign up\\b|" +
            "\\border now\\b|\\bbook now\\b|\\bdownload now\\b|\\bapply now\\b|\\bclaim offer\\b|" +
            "\\bbuy now\\b|\\bsubscribe now\\b|\\bmua ngay\\b|\\bđặt hàng\\b|\\bđặt ngay\\b|" +
            "\\binbox ngay\\b|\\bnhắn tin ngay\\b|\\bđăng ký ngay\\b|\\btải ngay\\b|" +
            "\\bnhận ưu đãi\\b|\\bchốt đơn ngay\\b|\\bliên hệ ngay\\b|\\bxem ưu đãi\\b)"
    )

    private val CTA_LABEL_COMMERCIAL_REGEX = Regex(
        "(?:shop now|buy now|install|learn more|get offer|sign up|order now|book now|" +
            "download|apply now|get quote|subscribe|mua ngay|đặt ngay|đặt hàng|đăng ký|" +
            "tải ngay|nhận ưu đãi|nhắn tin|gửi tin nhắn|xem cửa hàng)"
    )

    private val PROMO_URGENCY_REGEX = Regex(
        "(?:\\bgiảm\\s*\\d+\\s*%|\\bsale\\s*\\d+\\s*%|\\bflash\\s*sale\\b|\\bchốt\\s*đơn\\b|" +
            "\\bfreeship\\b|\\bmiễn\\s*phí\\s*vận\\s*chuyển\\b|" +
            "\\blink\\s*(?:ở\\s*)?(?:bio|dưới|comment|bình luận)\\b|" +
            "\\blimited\\s*time\\b|\\bpromo\\s*code\\b|\\buse\\s*code\\b|" +
            "\\bchỉ\\s*còn\\s*\\d+\\s*suất\\b|\\bưu\\s*đãi\\s*(?:độc\\s*quyền|hôm\\s*nay|có\\s*hạn)\\b|" +
            "\\bhotline\\s*[:\\-]?\\s*0\\d{8,}|\\bib\\s*(?:ngay|để\\s*được\\s*tư\\s*vấn)\\b)"
    )

    private val PRICE_REGEX = Regex("(?:\\b\\d+[.,]?\\d*\\s*(?:k|đ|vnđ|vnd|usd)\\b|\\$\\s*\\d+|\\b\\d+\\s*\\$)")

    private val AD_TRACKING_URL_REGEX = Regex(
        "(?:utm_source|utm_medium|utm_campaign|utm_content|fbclid=|ad_id=|campaign_id=|adgroup_id=|gclid=|aff_id=|ref=sponsored|pixel|ad_impression)"
    )

    private val EXTERNAL_SHOP_URL_REGEX = Regex(
        "(?:bit\\.ly|tinyurl\\.com|shopee\\.vn|s\\.shopee\\.vn|lazada\\.vn|tiki\\.vn|tiktok\\.com/shop|myshopify\\.com|shopify\\.com|gumroad\\.com|clickfunnels)"
    )

    private val AUTHOR_BRAND_REGEX = Regex(
        "(?:\\bofficial\\b|\\bstore\\b|\\bshop\\b|\\bmall\\b|\\bacademy\\b|\\bclinic\\b|\\bspa\\b|\\bstudio\\b|\\bdeals\\b|\\boutlet\\b|\\bbrand\\b|\\bboutique\\b|\\bcosmetics\\b)"
    )

    private val ORGANIC_PASS_REGEX = Regex(
        "(?:\\bmình cần pass\\b|\\bpass lại\\b|\\bthanh lý đồ\\b|\\bthanh lý lại\\b|\\bdư dùng\\b|" +
            "\\bmua nhầm size\\b|\\bkhông mặc vừa\\b|\\btìm chủ mới\\b|\\bneed to sell my\\b|" +
            "\\bselling my used\\b|\\bmoving out sale\\b|\\bsecond[\\s-]?hand\\b)"
    )

    private val ORGANIC_REVIEW_REGEX = Regex(
        "(?:\\breview thật\\b|\\btrải nghiệm cá nhân\\b|\\btự mua\\b|\\bkhông nhận pr\\b|" +
            "\\bkhông booking\\b|\\bđánh giá thật\\b|\\bsau \\d+ (?:tuần|tháng|năm) (?:dùng|sử dụng)\\b|" +
            "\\bhonest review\\b|\\bbought with my own money\\b|\\bnot sponsored\\b|\\bunpopular opinion\\b)"
    )

    private val ORGANIC_QUESTION_REGEX = Regex(
        "(?:\\bai biết\\b|\\bcho mình hỏi\\b|\\bmọi người cho hỏi\\b|\\bnhờ tư vấn\\b|\\bxin review\\b|" +
            "\\bcó ai từng\\b|\\bở đâu uy tín\\b|\\bnên chọn\\b|\\banyone know\\b|\\bany recommendations\\b|" +
            "\\bhas anyone tried\\b|\\blooking for advice\\b|\\bwhich one should i\\b)"
    )

    private val ORGANIC_COMMUNITY_REGEX = Regex(
        "(?:\\bchia sẻ kinh nghiệm\\b|\\btuyển thành viên\\b|\\boffline nhóm\\b|\\bhọp lớp\\b|" +
            "\\bchúc mừng sinh nhật\\b|\\bkỷ niệm\\b|\\btìm đồ thất lạc\\b|\\bnhặt được\\b|" +
            "\\bhiến máu\\b|\\btình nguyện\\b|\\bhappy birthday\\b|\\bcommunity meetup\\b|" +
            "\\bstudy group\\b|\\bfree workshop\\b|\\bopen source\\b)"
    )

    data class NormalizedTextResult(
        val normalized: String,
        val obfuscationDetected: Boolean
    )

    fun normalizeAndDeobfuscate(raw: String): NormalizedTextResult {
        if (raw.isEmpty()) return NormalizedTextResult("", false)
        val zeroWidthCount = ZERO_WIDTH_REGEX.findAll(raw).count()
        val stripped = ZERO_WIDTH_REGEX.replace(raw, "")
        val nfc = Normalizer.normalize(stripped, Normalizer.Form.NFC)

        var obfuscated = zeroWidthCount >= 2

        val punctCollapsed = PUNCT_SPACED_LETTERS_REGEX.replace(nfc) { match ->
            obfuscated = true
            match.value.replace(Regex("[.\\u00B7\\u2022\\-_|/]"), "")
        }

        val spaceCollapsed = SPACE_SEPARATED_LETTERS_REGEX.replace(punctCollapsed) { match ->
            obfuscated = true
            match.value.replace(" ", "")
        }

        val clean = MULTI_WHITESPACE_REGEX.replace(spaceCollapsed, " ").trim()
        return NormalizedTextResult(clean, obfuscated)
    }

    fun extract(input: AdDetectionInput): ExtractedFeatures {
        val textNorm = normalizeAndDeobfuscate(input.text)
        val authorNorm = normalizeAndDeobfuscate(input.authorName)
        val ctaNorm = normalizeAndDeobfuscate(input.ctaLabel.orEmpty())

        val textLower = textNorm.normalized.lowercase()
        val authorLower = authorNorm.normalized.lowercase()
        val ctaLower = ctaNorm.normalized.lowercase()
        val linkLower = Normalizer.normalize(
            ZERO_WIDTH_REGEX.replace(input.linkUrl.orEmpty(), ""),
            Normalizer.Form.NFC
        ).lowercase().trim()
        val combinedTextLower = "$textLower $ctaLower".trim()
        val obfuscationDetected = textNorm.obfuscationDetected || authorNorm.obfuscationDetected

        val vector = DoubleArray(TOTAL_FEATURE_COUNT)
        val signals = mutableListOf<String>()

        fun setExplicit(idx: Int, value: Double) {
            vector[idx] = value
            if (value > 0.0) {
                signals += FEATURE_NAMES[idx]
            }
        }

        val compactText = textLower.replace(" ", "")
        val hasDisclosure = DISCLOSURE_REGEX.containsMatchIn(textLower) ||
            (obfuscationDetected && COMPACT_DISCLOSURE_REGEX.containsMatchIn(compactText))
        setExplicit(0, if (hasDisclosure) 1.0 else 0.0)
        setExplicit(1, if (obfuscationDetected) 1.0 else 0.0)
        setExplicit(2, if (COMMERCIAL_CTA_REGEX.containsMatchIn(combinedTextLower)) 1.0 else 0.0)
        setExplicit(3, if (ctaLower.isNotEmpty() && CTA_LABEL_COMMERCIAL_REGEX.containsMatchIn(ctaLower)) 1.0 else 0.0)
        setExplicit(4, if (ctaLower.isNotEmpty()) 1.0 else 0.0)
        setExplicit(5, if (PROMO_URGENCY_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)
        setExplicit(6, if (PRICE_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)
        setExplicit(7, if (AD_TRACKING_URL_REGEX.containsMatchIn(linkLower) || AD_TRACKING_URL_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)
        setExplicit(8, if (EXTERNAL_SHOP_URL_REGEX.containsMatchIn(linkLower) || EXTERNAL_SHOP_URL_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)
        setExplicit(9, if (linkLower.isNotEmpty()) 1.0 else 0.0)
        setExplicit(10, if (AUTHOR_BRAND_REGEX.containsMatchIn(authorLower)) 1.0 else 0.0)

        setExplicit(11, if (ORGANIC_PASS_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)
        setExplicit(12, if (ORGANIC_REVIEW_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)
        setExplicit(13, if (ORGANIC_QUESTION_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)
        setExplicit(14, if (ORGANIC_COMMUNITY_REGEX.containsMatchIn(textLower)) 1.0 else 0.0)

        val meta = input.metadata
        setExplicit(15, if (meta.isSponsored) 1.0 else 0.0)
        setExplicit(16, if (meta.isSponsoredStory) 1.0 else 0.0)
        setExplicit(17, if (meta.hasSponsoredData) 1.0 else 0.0)
        setExplicit(18, if (!meta.adId.isNullOrBlank()) 1.0 else 0.0)
        setExplicit(19, if (!meta.adGroupId.isNullOrBlank()) 1.0 else 0.0)
        setExplicit(20, if (!meta.campaignId.isNullOrBlank()) 1.0 else 0.0)
        setExplicit(21, if (!meta.adClientToken.isNullOrBlank()) 1.0 else 0.0)
        setExplicit(22, if (meta.isBoostedPost) 1.0 else 0.0)
        setExplicit(23, if (meta.isPaidPartnership) 1.0 else 0.0)
        setExplicit(24, if (!meta.commercialUnitType.isNullOrBlank()) 1.0 else 0.0)
        setExplicit(25, if (!meta.ctaType.isNullOrBlank()) 1.0 else 0.0)
        val trackingNorm = min(meta.trackingNodesCount.coerceAtLeast(0), 10) / 10.0
        setExplicit(26, trackingNorm)
        setExplicit(27, if (!meta.externalDomain.isNullOrBlank()) 1.0 else 0.0)

        val ui = input.uiSignals
        setExplicit(28, if (ui.hasSponsoredBadge) 1.0 else 0.0)
        setExplicit(29, if (ui.hasObfuscatedBadge) 1.0 else 0.0)
        setExplicit(30, if (ui.hasPaidPartnershipLabel) 1.0 else 0.0)
        setExplicit(31, if (ui.hasCtaFooterButton) 1.0 else 0.0)
        setExplicit(32, if (ui.hasAdChoicesMenu) 1.0 else 0.0)
        setExplicit(33, if (ui.hasExternalShopCard) 1.0 else 0.0)
        setExplicit(34, if (ui.hasLeadGenFormCard) 1.0 else 0.0)
        setExplicit(35, if (ui.isMidCardAdSlot) 1.0 else 0.0)

        populateHashedNgrams(
            textLower = textLower,
            authorLower = authorLower,
            ctaLower = ctaLower,
            outVector = vector,
            offset = EXPLICIT_FEATURE_COUNT,
            dim = HASH_FEATURE_COUNT
        )

        return ExtractedFeatures(
            vector = vector,
            normalizedText = textNorm.normalized,
            normalizedAuthor = authorNorm.normalized,
            obfuscationDetected = obfuscationDetected,
            activeSignals = signals
        )
    }

    private fun populateHashedNgrams(
        textLower: String,
        authorLower: String,
        ctaLower: String,
        outVector: DoubleArray,
        offset: Int,
        dim: Int
    ) {
        val hashCounts = DoubleArray(dim)
        val tokens = TOKEN_SPLIT_REGEX.split(textLower).filter { it.isNotEmpty() }

        // Token unigrams & bigrams
        for (i in tokens.indices) {
            addHashedToken(hashCounts, "w:${tokens[i]}", 1.0)
            if (i + 1 < tokens.size) {
                addHashedToken(hashCounts, "b:${tokens[i]}_${tokens[i + 1]}", 1.2)
            }
        }

        // Character trigrams on compact normalized text (capped to keep bounded runtime)
        val bounded = if (textLower.length > 240) textLower.substring(0, 240) else textLower
        if (bounded.length >= 3) {
            for (i in 0..(bounded.length - 3)) {
                val tri = bounded.substring(i, i + 3)
                if (tri.isNotBlank()) {
                    addHashedToken(hashCounts, "c:$tri", 0.5)
                }
            }
        }

        if (ctaLower.isNotEmpty()) {
            addHashedToken(hashCounts, "cta:$ctaLower", 1.5)
        }
        if (authorLower.isNotEmpty()) {
            for (tok in TOKEN_SPLIT_REGEX.split(authorLower)) {
                if (tok.isNotEmpty()) {
                    addHashedToken(hashCounts, "au:$tok", 0.8)
                }
            }
        }

        // L2-normalize hashed projection block
        var normSq = 0.0
        for (v in hashCounts) {
            normSq += v * v
        }
        if (normSq > 0.0) {
            val invNorm = 1.0 / sqrt(normSq)
            for (i in 0 until dim) {
                outVector[offset + i] = hashCounts[i] * invNorm
            }
        }
    }

    private fun addHashedToken(buckets: DoubleArray, token: String, weight: Double) {
        val h = fnv1a32(token)
        val idx = (h and 0x7fffffff) % buckets.size
        val sign = if (((h ushr 31) and 1) == 0) 1.0 else -1.0
        buckets[idx] += sign * weight
    }

    internal fun fnv1a32(token: String): Int {
        var hash = 0x811c9dc5.toInt()
        val bytes = token.toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            hash = hash xor (b.toInt() and 0xff)
            hash *= 0x01000193
        }
        return hash
    }
}
