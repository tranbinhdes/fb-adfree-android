package com.fb.adfree.ai

import java.io.File

class AdModelAdaptationStore(private val filesDir: File) {
    private val adaptationFile = File(filesDir, FILE_NAME)

    @Synchronized
    fun save(classifier: OnDeviceAdClassifier) {
        if (!filesDir.exists()) {
            filesDir.mkdirs()
        }
        val tmpFile = File(filesDir, "$FILE_NAME.tmp")
        try {
            tmpFile.writeText(classifier.exportLearnedStateJson(), Charsets.UTF_8)
            if (adaptationFile.exists()) {
                adaptationFile.delete()
            }
            if (!tmpFile.renameTo(adaptationFile)) {
                adaptationFile.writeText(tmpFile.readText(Charsets.UTF_8), Charsets.UTF_8)
            }
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
        }
    }

    @Synchronized
    fun loadInto(classifier: OnDeviceAdClassifier): Boolean {
        if (!adaptationFile.exists()) return false
        return try {
            val json = adaptationFile.readText(Charsets.UTF_8)
            if (json.isBlank()) return false
            classifier.importLearnedStateJson(json)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun clear() {
        if (adaptationFile.exists()) {
            adaptationFile.delete()
        }
        val tmpFile = File(filesDir, "$FILE_NAME.tmp")
        if (tmpFile.exists()) {
            tmpFile.delete()
        }
    }

    companion object {
        const val FILE_NAME = "ad_model_adaptation.json"
    }
}
