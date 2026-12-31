package com.noahx.lethe.data

import android.content.Context
import com.noahx.lethe.core.ACCESS_DENIED
import com.noahx.lethe.core.Crypto
import com.noahx.lethe.core.KeySlot
import com.noahx.lethe.core.LetheException
import com.noahx.lethe.core.wipe
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class SlotInfo(
    val exists: Boolean,
    val live: Boolean,
    val views: Long = 0,
    val maxViews: Long = 0,
    val expiresAt: Long? = null,
    val keyLength: Int = 0,
    val error: String? = null
) {
    val viewsRemaining: Long get() = (maxViews - views).coerceAtLeast(0L)
}

/**
 * Android at-rest KeySlot storage.
 *
 * The reference's 68-byte KeySlot blob is kept as the logical format, but it
 * is never written in the clear. Each package/slot has its own non-exportable
 * AndroidKeyStore AES-256-GCM wrapping key; the wrapped blob is stored in
 * noBackupFilesDir. On final-view eager destruction the wrapping key is
 * deleted, the slot file is zeroed/unlinked, and the in-memory key is wiped.
 * This is crypto-erase style, not a validated physical media-sanitisation claim.
 */
class SealedKeySlotStore(
    context: Context,
    private val log: (String, String) -> Unit = { _, _ -> }
) {
    private val root = File(context.noBackupFilesDir, "slots")
    private val idPattern = Regex("^[A-Za-z0-9._-]{1,80}$")

    @Synchronized
    fun create(
        slotId: String,
        key: ByteArray,
        maxViews: Long,
        expiresAt: Long?,
        created: Long,
        clock: () -> Long = { System.currentTimeMillis() / 1000L }
    ): KeySlot {
        requireValidId(slotId)
        root.mkdirs()
        // A new package id should never reuse an old wrapping key.
        KeystoreCrypto.deleteKey(alias(slotId))
        KeystoreCrypto.ensureAesKey(alias(slotId))
        val (persist, onDestroy) = callbacks(slotId)
        return KeySlot(
            created = created,
            maxViews = maxViews,
            expiresAt = expiresAt,
            key = key,
            initialViews = 0L,
            persist = persist,
            onDestroy = onDestroy,
            clock = clock
        )
    }

    /**
     * Load and decrypt a slot. Missing wrapping key or GCM failure is treated
     * as "key destroyed" and cleans up the unusable slot. KeySlot.load()
     * re-wraps the blob on load, so the view counter stays authoritative and
     * authenticated on disk.
     */
    @Synchronized
    fun loadSlot(slotId: String, clock: () -> Long = { System.currentTimeMillis() / 1000L }): KeySlot {
        requireValidId(slotId)
        val file = fileFor(slotId)
        val alias = alias(slotId)
        if (!file.isFile || !KeystoreCrypto.hasKey(alias)) {
            hardDelete(slotId)
            throw LetheException.AccessError(ACCESS_DENIED)
        }
        val (persist, onDestroy) = callbacks(slotId)
        val wrapped = try {
            file.readBytes()
        } catch (_: Exception) {
            hardDelete(slotId)
            throw LetheException.AccessError(ACCESS_DENIED)
        }
        val blob = try {
            KeystoreCrypto.unwrap(alias, wrapped)
        } catch (_: Exception) {
            hardDelete(slotId)
            throw LetheException.AccessError(ACCESS_DENIED)
        }
        return try {
            KeySlot.load(blob, persist, onDestroy, clock)
        } catch (e: LetheException.AccessError) {
            hardDelete(slotId)
            throw e
        } catch (_: Exception) {
            hardDelete(slotId)
            throw LetheException.AccessError(ACCESS_DENIED)
        } finally {
            wipe(blob)
        }
    }

    /**
     * Read slot state without mutating it. Used for the UI's "authoritative"
     * view counter and for reconciliation after crashes.
     */
    fun inspect(slotId: String): SlotInfo {
        if (!idPattern.matches(slotId)) return SlotInfo(false, false, error = "invalid slot id")
        val file = fileFor(slotId)
        val alias = alias(slotId)
        if (!file.isFile) return SlotInfo(false, false)
        if (!KeystoreCrypto.hasKey(alias)) return SlotInfo(false, false, error = "wrapping key missing")
        val blob = try {
            KeystoreCrypto.unwrap(alias, file.readBytes())
        } catch (e: Exception) {
            return SlotInfo(false, false, error = "slot cannot be unwrapped (${e.message ?: "error"})")
        }
        return try {
            if (blob.size < KeySlot.HEADER_BYTES) return SlotInfo(false, false, error = "truncated slot")
            val buffer = ByteBuffer.wrap(blob).order(ByteOrder.BIG_ENDIAN)
            val magic = buffer.long
            if (magic != KeySlot.MAGIC) return SlotInfo(false, false, error = "bad slot magic")
            buffer.int // created (displayed from metadata)
            val views = buffer.long
            val maxViews = buffer.long
            val expiresRaw = Integer.toUnsignedLong(buffer.int)
            val keyLen = buffer.int
            if (keyLen != KeySlot.KEY_BYTES || blob.size < KeySlot.HEADER_BYTES + keyLen) {
                return SlotInfo(false, false, error = "bad key length")
            }
            val key = blob.copyOfRange(KeySlot.HEADER_BYTES, KeySlot.HEADER_BYTES + keyLen)
            val live = key.any { it != 0.toByte() }
            wipe(key)
            SlotInfo(
                exists = true,
                live = live,
                views = views,
                maxViews = maxViews,
                expiresAt = if (expiresRaw == 0L) null else expiresRaw,
                keyLength = keyLen
            )
        } catch (e: Exception) {
            SlotInfo(false, false, error = e.message)
        } finally {
            wipe(blob)
        }
    }

    /**
     * App-layer eager cleanup: destroy a live slot immediately if expired or
     * its budget is already exhausted. Called before listing packages so a
     * crash between tryView() and the final destroy cannot leave a spent key.
     */
    @Synchronized
    fun destroyIfConsumed(slotId: String, now: Long) {
        val info = inspect(slotId)
        if (!info.exists || !info.live) return
        val expired = info.expiresAt != null && now > info.expiresAt
        if (expired || info.views >= info.maxViews) {
            try {
                val slot = loadSlot(slotId, clock = { now })
                slot.destroyIfConsumed(now)
            } catch (_: LetheException.AccessError) {
                // loadSlot already cleans up unusable slots
            }
        }
    }

    @Synchronized
    fun deleteSlot(slotId: String) {
        if (!idPattern.matches(slotId)) return
        hardDelete(slotId)
    }

    private fun hardDelete(slotId: String) {
        KeystoreCrypto.deleteKey(alias(slotId))
        val file = fileFor(slotId)
        try {
            if (file.parentFile?.exists() == true) {
                file.writeBytes(ByteArray(64))
            }
        } catch (_: Exception) {
            // Best-effort overwrite; the Keystore wrapping key is already gone.
        }
        try {
            if (file.exists()) file.delete()
        } catch (_: Exception) {
            // ignore
        }
    }

    private fun callbacks(slotId: String): Pair<(ByteArray) -> Unit, () -> Unit> {
        val alias = alias(slotId)
        val file = fileFor(slotId)
        val persist: (ByteArray) -> Unit = { blob ->
            val wrapped = KeystoreCrypto.wrap(alias, blob)
            writeAtomic(file, wrapped)
        }
        val onDestroy: () -> Unit = {
            log("INFO", "KeySlot $slotId destroyed: Keystore wrapping key deleted; slot file zeroed and unlinked; in-memory key wiped")
            hardDelete(slotId)
        }
        return persist to onDestroy
    }

    private fun writeAtomic(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, ".${file.name}.tmp-${Crypto.randomBytes(6).joinToString("") { "%02x".format(it) }}")
        try {
            temp.writeBytes(bytes)
            if (file.exists() && !file.delete()) throw IOException("cannot replace slot file")
            if (!temp.renameTo(file)) throw IOException("cannot move slot file into place")
        } catch (e: Exception) {
            try {
                temp.delete()
            } catch (_: Exception) {
            }
            throw e
        }
    }

    private fun alias(slotId: String): String = "lethe.slot.$slotId"

    private fun fileFor(slotId: String): File = File(root, "$slotId.slot")

    private fun requireValidId(slotId: String) {
        require(idPattern.matches(slotId)) { "invalid slot id" }
    }
}

