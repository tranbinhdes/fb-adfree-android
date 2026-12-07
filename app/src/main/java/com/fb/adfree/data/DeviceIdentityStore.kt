package com.fb.adfree.data

import org.json.JSONObject
import java.io.File
import java.util.UUID

data class DeviceIdentity(
    val deviceId: String,
    val machineId: String
)

/**
 * Generates and persists a once-per-install RFC-4122 UUID pair (`deviceId`, `machineId`)
 * so outbound API requests never fall back to a static/shared device identifier.
 */
class DeviceIdentityStore(private val filesDir: File? = null) {

    @Volatile
    private var cachedIdentity: DeviceIdentity? = null

    @Synchronized
    fun getIdentity(): DeviceIdentity {
        cachedIdentity?.let { return it }

        val loaded = filesDir?.let { loadFromDisk(it) }
        if (loaded != null) {
            cachedIdentity = loaded
            return loaded
        }

        val generated = DeviceIdentity(
            deviceId = UUID.randomUUID().toString(),
            machineId = UUID.randomUUID().toString()
        )
        if (filesDir != null) {
            saveToDisk(filesDir, generated)
        }
        cachedIdentity = generated
        return generated
    }

    fun getDeviceId(): String = getIdentity().deviceId

    fun getMachineId(): String = getIdentity().machineId

    private fun loadFromDisk(dir: File): DeviceIdentity? {
        val file = File(dir, FILE_NAME)
        if (!file.exists() || !file.isFile) return null
        return try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            val json = JSONObject(raw)
            val deviceId = json.optString("deviceId")
            val machineId = json.optString("machineId")
            if (isValidRfc4122Uuid(deviceId) && isValidRfc4122Uuid(machineId)) {
                DeviceIdentity(deviceId = deviceId, machineId = machineId)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun saveToDisk(dir: File, identity: DeviceIdentity) {
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val json = JSONObject()
            .put("deviceId", identity.deviceId)
            .put("machineId", identity.machineId)
        val target = File(dir, FILE_NAME)
        val tmp = File(dir, "$FILE_NAME.tmp")
        try {
            tmp.writeText(json.toString(), Charsets.UTF_8)
            if (target.exists()) {
                target.delete()
            }
            if (!tmp.renameTo(target)) {
                target.writeText(json.toString(), Charsets.UTF_8)
            }
        } finally {
            if (tmp.exists()) {
                tmp.delete()
            }
        }
    }

    companion object {
        const val FILE_NAME = "device_identity.json"
        private val RFC4122_UUID_REGEX = Regex(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$"
        )

        fun isValidRfc4122Uuid(value: String?): Boolean {
            if (value.isNullOrBlank()) return false
            return RFC4122_UUID_REGEX.matches(value.trim())
        }
    }
}
