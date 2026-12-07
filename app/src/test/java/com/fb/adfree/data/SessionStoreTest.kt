package com.fb.adfree.data

import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsEncryptedAuthenticatedAndOfflinePreviewSessionsAcrossRestartsAndClearsOnLogout() {
        val dir = tempFolder.newFolder("session_store")
        val store1 = FileSessionStore(dir)
        assertEquals(AuthSession.LoggedOut, store1.loadSession())

        val viewer = UserProfile(
            id = "1000999",
            name = "Minh Nguyễn",
            avatarColorHex = 0xFF1877F2,
            avatarInitials = "MN",
            bio = "Android dev"
        )
        val secretToken = "EAAAA_PERSISTED_SECRET_TOKEN_XYZ"
        val secretXs = "xs_persisted_secret_value_abc"
        val secretDatr = "datr_secret_value_123"
        val auth = AuthSession.Authenticated(
            userId = "1000999",
            accessToken = secretToken,
            cookies = mapOf(
                "c_user" to "1000999",
                "xs" to secretXs,
                "datr" to secretDatr
            ),
            viewer = viewer
        )
        store1.saveSession(auth)

        // Verify fb_session.json is encrypted at rest (no plaintext secrets on disk)
        val rawOnDisk = File(dir, "fb_session.json").readText(Charsets.UTF_8)
        assertFalse("Plaintext accessToken leaked on disk", rawOnDisk.contains(secretToken))
        assertFalse("Plaintext xs cookie leaked on disk", rawOnDisk.contains(secretXs))
        assertFalse("Plaintext datr cookie leaked on disk", rawOnDisk.contains(secretDatr))
        assertFalse("Plaintext c_user leaked on disk", rawOnDisk.contains("\"c_user\":\"1000999\""))
        assertTrue(rawOnDisk.contains("enc:v1:"))

        val store2 = FileSessionStore(dir)
        val loadedAuth = store2.loadSession()
        assertTrue(loadedAuth is AuthSession.Authenticated)
        assertEquals(auth, loadedAuth)

        // Legacy offline_preview JSON from older versions is rejected and treated as LoggedOut
        File(dir, "fb_session.json").writeText("""{"type":"offline_preview"}""", Charsets.UTF_8)
        assertEquals(AuthSession.LoggedOut, FileSessionStore(dir).loadSession())

        store2.clearSession()
        assertEquals(AuthSession.LoggedOut, FileSessionStore(dir).loadSession())
    }

    @Test
    fun corruptSessionFileFallsBackSafelyToLoggedOut() {
        val dir = tempFolder.newFolder("corrupt_store")
        File(dir, "fb_session.json").writeText("{not-valid-json", Charsets.UTF_8)
        val store = FileSessionStore(dir)
        assertEquals(AuthSession.LoggedOut, store.loadSession())
    }

    @Test
    fun deviceIdentityStorePersistsValidRfc4122UuidsAcrossRestartsAndRejectsStaticFallback() {
        val dir = tempFolder.newFolder("device_identity_store")
        val idStore1 = DeviceIdentityStore(dir)
        val first = idStore1.getIdentity()

        assertTrue(DeviceIdentityStore.isValidRfc4122Uuid(first.deviceId))
        assertTrue(DeviceIdentityStore.isValidRfc4122Uuid(first.machineId))
        assertNotEquals("fb-adfree-android-device", first.deviceId)

        val idStore2 = DeviceIdentityStore(dir)
        assertEquals(first, idStore2.getIdentity())

        // Corrupt/hardcoded identity file gets regenerated as a valid RFC-4122 UUID
        File(dir, DeviceIdentityStore.FILE_NAME).writeText(
            """{"deviceId":"fb-adfree-android-device","machineId":"static"}""",
            Charsets.UTF_8
        )
        val idStore3 = DeviceIdentityStore(dir)
        val regenerated = idStore3.getIdentity()
        assertTrue(DeviceIdentityStore.isValidRfc4122Uuid(regenerated.deviceId))
        assertNotEquals("fb-adfree-android-device", regenerated.deviceId)

        // In-memory fallback without filesDir still produces valid RFC-4122 UUIDs
        val memStore = DeviceIdentityStore()
        assertTrue(DeviceIdentityStore.isValidRfc4122Uuid(memStore.getDeviceId()))
    }

    @Test
    fun multiAccountVaultStoresEncryptedAccountsSupportsSwitchingAndRemoval() {
        val dir = tempFolder.newFolder("multi_account_vault")
        val store = FileSessionStore(dir)

        val userA = UserProfile("1000111", "Tài Khoản Một", 0xFF1877F2, "T1")
        val userB = UserProfile("1000222", "Tài Khoản Hai", 0xFF31A24C, "T2")
        val sessionA = AuthSession.Authenticated(
            userId = "1000111",
            accessToken = "",
            cookies = mapOf("c_user" to "1000111", "xs" to "secret_xs_A"),
            viewer = userA
        )
        val sessionB = AuthSession.Authenticated(
            userId = "1000222",
            accessToken = "",
            cookies = mapOf("c_user" to "1000222", "xs" to "secret_xs_B"),
            viewer = userB
        )

        store.saveSession(sessionA)
        Thread.sleep(5)
        store.saveSession(sessionB)

        // Vault on disk must never contain plaintext xs cookies
        val rawVault = File(dir, "fb_accounts_vault.json").readText(Charsets.UTF_8)
        assertFalse(rawVault.contains("secret_xs_A"))
        assertFalse(rawVault.contains("secret_xs_B"))
        assertTrue(rawVault.contains("enc:v1:"))

        val saved = store.loadSavedAccounts()
        assertEquals(2, saved.size)
        assertEquals("auth_1000222", saved[0].accountKey)
        assertEquals("auth_1000111", saved[1].accountKey)

        // Logging out clears active session but keeps vault accounts for 1-tap switching
        store.clearSession()
        assertEquals(AuthSession.LoggedOut, store.loadSession())
        assertEquals(2, store.loadSavedAccounts().size)
        assertEquals(sessionA, store.loadAccountSession("auth_1000111"))
        assertEquals(sessionB, store.loadAccountSession("auth_1000222"))

        // Removing Account A leaves only Account B
        val afterRemove = store.removeSavedAccount("auth_1000111")
        assertEquals(1, afterRemove.size)
        assertEquals("auth_1000222", afterRemove[0].accountKey)
    }
}
