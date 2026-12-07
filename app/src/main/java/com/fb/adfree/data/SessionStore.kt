package com.fb.adfree.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.SavedAccount
import com.fb.adfree.domain.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

interface SessionStore {
    fun loadSession(): AuthSession
    fun saveSession(session: AuthSession)
    fun clearSession()
    fun loadSavedAccounts(): List<SavedAccount> = emptyList()
    fun loadAccountSession(accountKey: String): AuthSession? = null
    fun removeSavedAccount(accountKey: String): List<SavedAccount> = emptyList()
}

class FileSessionStore(private val filesDir: File) : SessionStore {

    private val sessionFile: File
        get() = File(filesDir, SESSION_FILE_NAME)

    private val vaultFile: File
        get() = File(filesDir, ACCOUNTS_VAULT_FILE_NAME)

    private val cipherHelper by lazy { SessionAesGcmCipher(filesDir) }

    override fun loadSession(): AuthSession {
        val file = sessionFile
        if (!file.exists() || !file.isFile) {
            return AuthSession.LoggedOut
        }
        return try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return AuthSession.LoggedOut
            val root = JSONObject(raw)
            when (root.optString("type")) {
                TYPE_AUTHENTICATED -> {
                    val userId = root.optString("userIdEnc").takeIf { it.isNotBlank() }
                        ?.let { cipherHelper.decrypt(it) }
                        ?: root.optString("userId")

                    val accessToken = root.optString("accessTokenEnc").takeIf { it.isNotBlank() }
                        ?.let { cipherHelper.decrypt(it) }
                        ?: root.optString("accessToken")

                    val cookies = LinkedHashMap<String, String>()
                    val cookiesEnc = root.optString("cookiesEnc")
                    if (cookiesEnc.isNotBlank()) {
                        val decryptedCookiesJson = cipherHelper.decrypt(cookiesEnc)
                        val cookiesObj = JSONObject(decryptedCookiesJson)
                        val keys = cookiesObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            cookies[k] = cookiesObj.optString(k)
                        }
                    } else {
                        val cookiesObj = root.optJSONObject("cookies") ?: JSONObject()
                        val keys = cookiesObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            cookies[k] = cookiesObj.optString(k)
                        }
                    }

                    if (accessToken.isBlank() && cookies.isEmpty()) {
                        return AuthSession.LoggedOut
                    }
                    val viewerJson = root.optJSONObject("viewer") ?: return AuthSession.LoggedOut
                    AuthSession.Authenticated(
                        userId = userId,
                        accessToken = accessToken,
                        cookies = cookies,
                        viewer = decodeProfile(viewerJson)
                    )
                }

                else -> AuthSession.LoggedOut
            }
        } catch (_: Exception) {
            AuthSession.LoggedOut
        }
    }

    override fun saveSession(session: AuthSession) {
        if (session is AuthSession.LoggedOut) {
            clearSession()
            return
        }
        if (!filesDir.exists()) {
            filesDir.mkdirs()
        }
        val root = JSONObject()
        when (session) {
            is AuthSession.Authenticated -> {
                root.put("type", TYPE_AUTHENTICATED)
                root.put("encVersion", 1)
                root.put("userIdEnc", cipherHelper.encrypt(session.userId))
                root.put("accessTokenEnc", cipherHelper.encrypt(session.accessToken))
                val cookiesObj = JSONObject()
                for ((k, v) in session.cookies) {
                    cookiesObj.put(k, v)
                }
                root.put("cookiesEnc", cipherHelper.encrypt(cookiesObj.toString()))
                root.put("viewer", encodeProfile(session.viewer))
            }

            AuthSession.LoggedOut -> Unit
        }

        val tmpFile = File(filesDir, "$SESSION_FILE_NAME.tmp")
        tmpFile.writeText(root.toString(), Charsets.UTF_8)
        if (sessionFile.exists()) {
            sessionFile.delete()
        }
        if (!tmpFile.renameTo(sessionFile)) {
            sessionFile.writeText(root.toString(), Charsets.UTF_8)
            tmpFile.delete()
        }
        upsertIntoVault(session)
    }

    override fun clearSession() {
        val file = sessionFile
        if (file.exists()) {
            file.delete()
        }
        val tmpFile = File(filesDir, "$SESSION_FILE_NAME.tmp")
        if (tmpFile.exists()) {
            tmpFile.delete()
        }
    }

    override fun loadSavedAccounts(): List<SavedAccount> {
        val entries = readVaultArray()
        if (entries.length() == 0) {
            val active = loadSession()
            if (active !is AuthSession.LoggedOut) {
                upsertIntoVault(active)
                return parseSavedAccountsFromVault(readVaultArray())
            }
            return emptyList()
        }
        return parseSavedAccountsFromVault(entries)
    }

    override fun loadAccountSession(accountKey: String): AuthSession? {
        val entries = readVaultArray()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            if (item.optString("accountKey") != accountKey) continue
            return decodeSessionObject(item)
        }
        return null
    }

    override fun removeSavedAccount(accountKey: String): List<SavedAccount> {
        val entries = readVaultArray()
        val kept = JSONArray()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            if (item.optString("accountKey") != accountKey) {
                kept.put(item)
            }
        }
        writeVaultArray(kept)
        val activeKey = SavedAccount.keyForSession(loadSession())
        if (activeKey == accountKey) {
            clearSession()
        }
        return parseSavedAccountsFromVault(kept)
    }

    private fun upsertIntoVault(session: AuthSession) {
        val key = SavedAccount.keyForSession(session) ?: return
        val now = System.currentTimeMillis()
        val encoded = encodeVaultEntry(key, session, now) ?: return

        val existing = readVaultArray()
        val updated = JSONArray()
        updated.put(encoded)
        for (i in 0 until existing.length()) {
            val item = existing.optJSONObject(i) ?: continue
            if (item.optString("accountKey") != key) {
                updated.put(item)
            }
        }
        writeVaultArray(updated)
    }

    private fun encodeVaultEntry(accountKey: String, session: AuthSession, epochMs: Long): JSONObject? {
        return when (session) {
            AuthSession.LoggedOut -> null
            is AuthSession.Authenticated -> JSONObject().apply {
                put("accountKey", accountKey)
                put("type", TYPE_AUTHENTICATED)
                put("encVersion", 1)
                put("lastActiveEpochMs", epochMs)
                put("userIdEnc", cipherHelper.encrypt(session.userId))
                put("accessTokenEnc", cipherHelper.encrypt(session.accessToken))
                val cookiesObj = JSONObject()
                for ((k, v) in session.cookies) {
                    cookiesObj.put(k, v)
                }
                put("cookiesEnc", cipherHelper.encrypt(cookiesObj.toString()))
                put("viewer", encodeProfile(session.viewer))
            }
        }
    }

    private fun decodeSessionObject(root: JSONObject): AuthSession? {
        return try {
            when (root.optString("type")) {
                TYPE_AUTHENTICATED -> {
                    val userId = root.optString("userIdEnc").takeIf { it.isNotBlank() }
                        ?.let { cipherHelper.decrypt(it) }
                        ?: root.optString("userId")
                    val accessToken = root.optString("accessTokenEnc").takeIf { it.isNotBlank() }
                        ?.let { cipherHelper.decrypt(it) }
                        ?: root.optString("accessToken")
                    val cookies = LinkedHashMap<String, String>()
                    val cookiesEnc = root.optString("cookiesEnc")
                    if (cookiesEnc.isNotBlank()) {
                        val cookiesObj = JSONObject(cipherHelper.decrypt(cookiesEnc))
                        val keys = cookiesObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            cookies[k] = cookiesObj.optString(k)
                        }
                    }
                    if (accessToken.isBlank() && cookies.isEmpty()) return null
                    val viewerJson = root.optJSONObject("viewer") ?: return null
                    AuthSession.Authenticated(
                        userId = userId,
                        accessToken = accessToken,
                        cookies = cookies,
                        viewer = decodeProfile(viewerJson)
                    )
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSavedAccountsFromVault(arr: JSONArray): List<SavedAccount> {
        val result = ArrayList<SavedAccount>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.optString("type") != TYPE_AUTHENTICATED) continue
            val key = item.optString("accountKey").takeIf { it.isNotBlank() } ?: continue
            val viewerJson = item.optJSONObject("viewer") ?: continue
            val viewer = decodeProfile(viewerJson)
            val userId = runCatching {
                item.optString("userIdEnc").takeIf { it.isNotBlank() }?.let { cipherHelper.decrypt(it) }
            }.getOrNull().orEmpty().ifBlank { viewer.id }
            result += SavedAccount(
                accountKey = key,
                userId = userId,
                displayName = viewer.name,
                avatarInitials = viewer.avatarInitials,
                avatarColorHex = viewer.avatarColorHex,
                avatarUrl = viewer.avatarUrl,
                lastActiveEpochMs = item.optLong("lastActiveEpochMs", 0L)
            )
        }
        return result.sortedByDescending { it.lastActiveEpochMs }
    }

    private fun readVaultArray(): JSONArray {
        val file = vaultFile
        if (!file.exists() || !file.isFile) return JSONArray()
        return try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) JSONArray() else JSONObject(raw).optJSONArray("accounts") ?: JSONArray()
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun writeVaultArray(accounts: JSONArray) {
        if (!filesDir.exists()) filesDir.mkdirs()
        val root = JSONObject().put("accounts", accounts)
        val tmp = File(filesDir, "$ACCOUNTS_VAULT_FILE_NAME.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (vaultFile.exists()) vaultFile.delete()
        if (!tmp.renameTo(vaultFile)) {
            vaultFile.writeText(root.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private class SessionAesGcmCipher(private val filesDir: File) {
        private val secureRandom = SecureRandom()
        private val localKeyFile = File(filesDir, LOCAL_FALLBACK_KEY_FILE)

        @Synchronized
        private fun getOrCreateKey(): SecretKey {
            try {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
                keyStore.load(null)
                val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
                if (existing != null) return existing

                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val spec = KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                return keyGenerator.generateKey()
            } catch (_: Throwable) {
                // Fallback for pure JVM / Robolectric environments without AndroidKeyStore
                return getOrCreateFallbackKey()
            }
        }

        private fun getOrCreateFallbackKey(): SecretKey {
            if (localKeyFile.exists() && localKeyFile.isFile) {
                val rawBytes = Base64.getDecoder().decode(localKeyFile.readText(Charsets.UTF_8).trim())
                if (rawBytes.size == 32) {
                    return SecretKeySpec(rawBytes, "AES")
                }
            }
            if (!filesDir.exists()) {
                filesDir.mkdirs()
            }
            val keyBytes = ByteArray(32)
            secureRandom.nextBytes(keyBytes)
            localKeyFile.writeText(Base64.getEncoder().encodeToString(keyBytes), Charsets.UTF_8)
            return SecretKeySpec(keyBytes, "AES")
        }

        fun encrypt(plaintext: String): String {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            return ENC_PREFIX + Base64.getEncoder().encodeToString(combined)
        }

        fun decrypt(encoded: String): String {
            if (!encoded.startsWith(ENC_PREFIX)) {
                throw IllegalArgumentException("Unsupported session cipher format")
            }
            val combined = Base64.getDecoder().decode(encoded.removePrefix(ENC_PREFIX))
            require(combined.size > 2) { "Invalid encrypted payload" }
            val ivLen = combined[0].toInt() and 0xff
            require(ivLen in 8..32 && combined.size > 1 + ivLen) { "Invalid IV length" }
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)

            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }

        companion object {
            private const val ANDROID_KEYSTORE = "AndroidKeyStore"
            private const val KEYSTORE_ALIAS = "fb_adfree_session_aes_key"
            private const val LOCAL_FALLBACK_KEY_FILE = ".session_key"
            private const val TRANSFORMATION = "AES/GCM/NoPadding"
            private const val GCM_TAG_BITS = 128
            private const val ENC_PREFIX = "enc:v1:"
        }
    }

    internal companion object {
        private const val SESSION_FILE_NAME = "fb_session.json"
        private const val ACCOUNTS_VAULT_FILE_NAME = "fb_accounts_vault.json"
        private const val TYPE_AUTHENTICATED = "authenticated"

        fun encodeProfile(profile: UserProfile): JSONObject {
            return JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("avatarColorHex", profile.avatarColorHex)
                put("avatarInitials", profile.avatarInitials)
                put("avatarUrl", profile.avatarUrl ?: JSONObject.NULL)
                put("coverColorHex", profile.coverColorHex)
                put("coverUrl", profile.coverUrl ?: JSONObject.NULL)
                put("bio", profile.bio)
                put("workplace", profile.workplace)
                put("city", profile.city)
                put("friendsCount", profile.friendsCount)
                put("mutualFriendsCount", profile.mutualFriendsCount)
                put("isFriend", profile.isFriend)
            }
        }

        fun decodeProfile(obj: JSONObject): UserProfile {
            return UserProfile(
                id = obj.optString("id"),
                name = obj.optString("name", "Facebook User"),
                avatarColorHex = obj.optLong("avatarColorHex", 0xFF1877F2),
                avatarInitials = obj.optString("avatarInitials", "FB"),
                avatarUrl = obj.optString("avatarUrl").takeIf { it.isNotBlank() && it != "null" },
                coverColorHex = obj.optLong("coverColorHex", 0xFF1877F2),
                coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() && it != "null" },
                bio = obj.optString("bio"),
                workplace = obj.optString("workplace"),
                city = obj.optString("city"),
                friendsCount = obj.optInt("friendsCount", 0),
                mutualFriendsCount = obj.optInt("mutualFriendsCount", 0),
                isFriend = obj.optBoolean("isFriend", false)
            )
        }
    }
}
