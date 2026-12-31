package com.noahx.lethe

import android.content.Context
import com.noahx.lethe.core.Ring
import com.noahx.lethe.data.DevLog
import com.noahx.lethe.data.DevSettings
import com.noahx.lethe.data.DeviceIdentity
import com.noahx.lethe.data.IdentityStore
import com.noahx.lethe.data.ReplayStore
import com.noahx.lethe.data.RingStore
import com.noahx.lethe.data.SealedKeySlotStore
import com.noahx.lethe.data.VaultStore
import com.noahx.lethe.domain.CeremonyRunner

data class DeviceState(
    val identity: DeviceIdentity,
    val ring: Ring
)

/**
 * Manual dependency container for this single-module POC. No DI framework is
 * needed; the Application owns one container and the ViewModel is the only
 * caller of its mutating methods.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val devSettings = DevSettings(appContext)
    val devLog = DevLog(appContext)
    private val logger: (String, String) -> Unit = { level, message ->
        devLog.add(level, "device", message)
    }
    val identityStore = IdentityStore(appContext, logger)
    val ringStore = RingStore(appContext, logger)
    val slotStore = SealedKeySlotStore(appContext, logger)
    val vaultStore = VaultStore(appContext, slotStore, logger)
    val replayStore = ReplayStore(appContext)

    val vectorJson: String by lazy {
        appContext.assets.open("lethe_vectors.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Volatile
    private var cachedDevice: DeviceState? = null

    init {
        // Decrypted preview copies live only in cache and are cleared at process start.
        vaultStore.clearOpenedCache()
    }

    @Synchronized
    fun device(): DeviceState {
        cachedDevice?.let { return it }
        val identity = identityStore.loadOrCreate()
        val ring = ringStore.getOrCreate(identity)
        return DeviceState(identity, ring).also { cachedDevice = it }
    }

    @Synchronized
    fun renameDevice(newName: String): DeviceState {
        val identity = identityStore.rename(newName)
        val ring = ringStore.getOrCreate(identity)
        val state = DeviceState(identity, ring)
        cachedDevice = state
        devLog.add("INFO", "settings", "Device name changed to '${state.identity.name}'. The cryptographic identity and ring are unchanged.")
        return state
    }

    @Synchronized
    fun resetRing(): DeviceState {
        return repairRing()
    }

    /**
     * Explicit ring replacement for the existing identity. This can run when
     * device() is failing because the stored ring is invalid/tampered; it does
     * not silently replace rings on normal loads.
     */
    @Synchronized
    fun repairRing(): DeviceState {
        val identity = identityStore.loadOrCreate()
        val ring = ringStore.reset(identity)
        vaultStore.clearOpenedCache()
        val state = DeviceState(identity, ring)
        cachedDevice = state
        devLog.add("WARN", "device", "Ring re-provisioned for the existing device identity (new owner id and issuer signature).")
        return state
    }

    @Synchronized
    fun resetIdentity(): DeviceState {
        val identity = identityStore.reset()
        val ring = ringStore.reset(identity)
        vaultStore.clearOpenedCache()
        replayStore.clear()
        val state = DeviceState(identity, ring)
        cachedDevice = state
        devLog.add("WARN", "device", "Device identity rotated by user. Old ring invalidated; new ring provisioned. Existing packages keep their original sender binding.")
        return state
    }

    fun newCeremonyRunner(): CeremonyRunner {
        val state = device()
        return CeremonyRunner(
            identity = state.identity,
            ring = state.ring,
            replayStore = replayStore,
            vaultStore = vaultStore,
            log = logger
        )
    }
}
