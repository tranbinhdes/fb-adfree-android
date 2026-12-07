package com.fb.adfree.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.exp

class OnDeviceAdClassifier private constructor(
    val modelVersion: String,
    val threshold: Double,
    private val baseBias: Double,
    private val baseWeights: DoubleArray,
    private val featureNames: List<String>
) {
    private val lock = Any()
    private var deltaBias: Double = 0.0
    private val deltaWeights: DoubleArray = DoubleArray(baseWeights.size)
    private var learnedSamplesCount: Int = 0

    init {
        require(baseWeights.size == AdFeatureExtractor.TOTAL_FEATURE_COUNT) {
            "Expected ${AdFeatureExtractor.TOTAL_FEATURE_COUNT} weights, got ${baseWeights.size}"
        }
        require(threshold in 0.0..1.0) {
            "Threshold must be in [0.0, 1.0], got $threshold"
        }
    }

    fun predict(input: AdDetectionInput): AdPrediction {
        val extracted = AdFeatureExtractor.extract(input)
        synchronized(lock) {
            return predictExtractedLocked(extracted)
        }
    }

    fun learn(
        input: AdDetectionInput,
        isAd: Boolean,
        learningRate: Double = DEFAULT_LEARNING_RATE
    ): AdPrediction {
        require(learningRate > 0.0 && learningRate.isFinite()) {
            "learningRate must be positive and finite, got $learningRate"
        }
        val extracted = AdFeatureExtractor.extract(input)
        val x = extracted.vector
        val target = if (isAd) 1.0 else 0.0

        synchronized(lock) {
            val currentProb = computeProbabilityLocked(x)
            val err = target - currentProb
            val effectiveGain = (learningRate * ONLINE_STEP_GAIN).coerceAtMost(MAX_EFFECTIVE_GAIN)

            // Update bias conservatively and clamp so global threshold cannot drift into false positives
            val biasStep = (learningRate * BIAS_STEP_FRACTION * err) - (L2_DECAY * deltaBias)
            deltaBias = (deltaBias + biasStep).coerceIn(-MAX_DELTA_BIAS, MAX_DELTA_BIAS)

            // Update feature weights with L2 decay and magnitude bounds
            for (i in deltaWeights.indices) {
                val gradStep = effectiveGain * err * x[i]
                val decayed = deltaWeights[i] * (1.0 - L2_DECAY)
                deltaWeights[i] = (decayed + gradStep).coerceIn(-MAX_DELTA_WEIGHT, MAX_DELTA_WEIGHT)
            }

            learnedSamplesCount += 1
            return predictExtractedLocked(extracted)
        }
    }

    fun exportLearnedStateJson(): String {
        synchronized(lock) {
            val root = JSONObject().apply {
                put("version", ADAPTATION_FORMAT_VERSION)
                put("baseModelVersion", modelVersion)
                put("featureDim", baseWeights.size)
                put("learnedSamplesCount", learnedSamplesCount)
                put("deltaBias", deltaBias)
                put("deltaWeights", JSONArray().apply {
                    for (w in deltaWeights) {
                        put(w)
                    }
                })
            }
            return root.toString()
        }
    }

    fun importLearnedStateJson(json: String) {
        val root = JSONObject(json)
        val featureDim = root.getInt("featureDim")
        require(featureDim == baseWeights.size) {
            "Feature dimension mismatch: expected ${baseWeights.size}, got $featureDim"
        }
        val importedBias = root.getDouble("deltaBias").coerceIn(-MAX_DELTA_BIAS, MAX_DELTA_BIAS)
        val importedCount = root.optInt("learnedSamplesCount", 0).coerceAtLeast(0)
        val weightsArray = root.getJSONArray("deltaWeights")
        require(weightsArray.length() == baseWeights.size) {
            "deltaWeights length mismatch: expected ${baseWeights.size}, got ${weightsArray.length()}"
        }
        val importedWeights = DoubleArray(baseWeights.size) { idx ->
            weightsArray.getDouble(idx).coerceIn(-MAX_DELTA_WEIGHT, MAX_DELTA_WEIGHT)
        }

        synchronized(lock) {
            deltaBias = importedBias
            importedWeights.copyInto(deltaWeights)
            learnedSamplesCount = importedCount
        }
    }

    fun resetLearnedState() {
        synchronized(lock) {
            deltaBias = 0.0
            deltaWeights.fill(0.0)
            learnedSamplesCount = 0
        }
    }

    fun learnedCount(): Int {
        synchronized(lock) {
            return learnedSamplesCount
        }
    }

    private fun computeProbabilityLocked(x: DoubleArray): Double {
        var logit = baseBias + deltaBias
        for (i in baseWeights.indices) {
            logit += (baseWeights[i] + deltaWeights[i]) * x[i]
        }
        return sigmoid(logit)
    }

    private fun predictExtractedLocked(extracted: ExtractedFeatures): AdPrediction {
        val x = extracted.vector
        val probability = computeProbabilityLocked(x)
        val isAd = probability >= threshold
        val confidence = (if (isAd) probability else (1.0 - probability)).coerceIn(0.0, 1.0)

        val contributions = ArrayList<Pair<String, Double>>()
        for (i in 0 until AdFeatureExtractor.EXPLICIT_FEATURE_COUNT) {
            val effectiveWeight = baseWeights[i] + deltaWeights[i]
            val contrib = x[i] * effectiveWeight
            if (isAd && contrib > 0.0) {
                val name = featureNames.getOrElse(i) { AdFeatureExtractor.FEATURE_NAMES[i] }
                contributions += name to contrib
            } else if (!isAd && contrib < 0.0) {
                val name = featureNames.getOrElse(i) { AdFeatureExtractor.FEATURE_NAMES[i] }
                contributions += name to -contrib
            }
        }
        contributions.sortByDescending { it.second }
        val triggered = contributions.map { it.first }.toMutableList()

        var ngramContrib = 0.0
        for (i in AdFeatureExtractor.EXPLICIT_FEATURE_COUNT until baseWeights.size) {
            ngramContrib += x[i] * (baseWeights[i] + deltaWeights[i])
        }
        if (isAd && ngramContrib > 0.15) {
            triggered += "model:ngram_score"
        } else if (!isAd && ngramContrib < -0.15) {
            triggered += "model:organic_ngram"
        }
        if (learnedSamplesCount > 0) {
            triggered += "model:continual_adapted"
        }

        return AdPrediction(
            isAd = isAd,
            probability = probability,
            confidenceScore = confidence,
            triggeredSignals = triggered
        )
    }

    private fun sigmoid(z: Double): Double {
        return if (z >= 0.0) {
            1.0 / (1.0 + exp(-z))
        } else {
            val ez = exp(z)
            ez / (1.0 + ez)
        }
    }

    companion object {
        const val DEFAULT_MODEL_ASSET = "ai/ad_detector_model.json"
        const val DEFAULT_LEARNING_RATE = 0.35
        private const val ADAPTATION_FORMAT_VERSION = 1
        private const val ONLINE_STEP_GAIN = 2.5
        private const val MAX_EFFECTIVE_GAIN = 1.5
        private const val BIAS_STEP_FRACTION = 0.12
        private const val L2_DECAY = 0.01
        private const val MAX_DELTA_BIAS = 0.35
        private const val MAX_DELTA_WEIGHT = 3.0

        fun fromAsset(
            context: Context,
            assetPath: String = DEFAULT_MODEL_ASSET
        ): OnDeviceAdClassifier {
            val json = context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
            return fromJsonString(json)
        }

        fun fromJsonString(modelJson: String): OnDeviceAdClassifier {
            val root = JSONObject(modelJson)
            val version = root.optString("modelVersion", "1.0.0")
            val threshold = root.getDouble("threshold")
            val bias = root.getDouble("bias")

            val weightsJson = root.getJSONArray("weights")
            val weights = DoubleArray(weightsJson.length()) { idx ->
                weightsJson.getDouble(idx)
            }

            val namesJson = root.optJSONArray("featureNames")
            val names = if (namesJson != null) {
                List(namesJson.length()) { idx -> namesJson.getString(idx) }
            } else {
                AdFeatureExtractor.FEATURE_NAMES
            }

            return OnDeviceAdClassifier(
                modelVersion = version,
                threshold = threshold,
                baseBias = bias,
                baseWeights = weights,
                featureNames = names
            )
        }

        fun defaultEmbedded(): OnDeviceAdClassifier {
            return OnDeviceAdClassifier(
                modelVersion = "1.0.0-embedded",
                threshold = 0.5,
                baseBias = -1.673135,
                baseWeights = DEFAULT_EMBEDDED_WEIGHTS.copyOf(),
                featureNames = AdFeatureExtractor.FEATURE_NAMES
            )
        }

        private val DEFAULT_EMBEDDED_WEIGHTS = doubleArrayOf(
            // 36 explicit features (calibrated offline on independent synthetic corpus)
            2.128292,
            0.686532,
            1.535586,
            1.339029,
            1.521008,
            0.936397,
            -1.378325,
            0.980325,
            0.697139,
            -1.345772,
            0.891103,
            -0.551872,
            -1.128233,
            -1.389036,
            -1.234581,
            2.332085,
            0.718442,
            0.908232,
            1.097767,
            0.588182,
            0.310059,
            0.1998,
            0.973966,
            1.075182,
            0.573132,
            0.651371,
            0.503664,
            0.288151,
            1.378556,
            1.173524,
            0.937364,
            0.461464,
            0.782656,
            0.207692,
            0.151275,
            0.868113,
            // 64 hashed n-gram weights
            0.637116,
            0.381964,
            0.662038,
            -0.398173,
            -0.282229,
            -1.721817,
            -0.1395,
            0.651925,
            0.529062,
            -1.277081,
            0.536628,
            0.773958,
            -0.696243,
            -0.74614,
            0.215578,
            -0.568132,
            0.205855,
            0.254107,
            -1.170537,
            0.129237,
            -0.760815,
            0.502377,
            0.470594,
            -0.667685,
            -0.268449,
            0.716177,
            0.488179,
            -0.729191,
            0.10114,
            1.091732,
            0.162744,
            -0.264824,
            -1.010388,
            0.151123,
            -0.30131,
            -0.496024,
            -0.248479,
            -0.21687,
            -0.267331,
            1.011769,
            -0.787428,
            0.677429,
            0.239209,
            0.028101,
            0.131945,
            0.582519,
            -0.306113,
            0.423198,
            -0.798113,
            1.486959,
            -0.652413,
            0.306027,
            0.959443,
            0.416089,
            0.864438,
            -0.002669,
            0.429685,
            -0.45814,
            -0.516422,
            0.153016,
            0.115324,
            0.434387,
            0.623389,
            -0.225751
        )
    }
}
