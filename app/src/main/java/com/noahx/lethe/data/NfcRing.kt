package com.noahx.lethe.data

import android.content.Context
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.NfcManager
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import com.noahx.lethe.core.Ring
import java.io.IOException

/**
 * Real NFC path for the static 128-byte ring identity.
 *
 * The ring is written as one NDEF MIME record (application/vnd.lethe.ring)
 * whose payload is exactly Ring.pack() (128 bytes). Dynamic Tap1/Tap2
 * transcripts are larger than NTAG215 user memory and are not stored on the
 * ring; the two-phone flow pins the peer's read ring image and carries taps
 * over a real untrusted peer link. The single-phone demo still uses an
 * in-process logical field.
 *
 * Reading is strict: exactly one MIME record, correct type, 128-byte payload,
 * issuer signature verified under the POC issuer public key. The tag UID and
 * MIME type are not authentication.
 */
object NfcRing {
    fun isAvailable(context: Context): Boolean =
        (context.getSystemService(Context.NFC_SERVICE) as? NfcManager)?.defaultAdapter != null

    @Throws(IOException::class)
    fun read(tag: Tag, issuerPub: ByteArray): Ring {
        val ndef = Ndef.get(tag) ?: throw IOException("Tag is not NDEF-formatted")
        try {
            ndef.connect()
            val message = ndef.ndefMessage ?: throw IOException("Tag holds no NDEF message")
            if (message.records.size != 1) throw IOException("Expected exactly one NDEF record on the ring")
            val record = message.records[0]
            if (record.tnf != NdefRecord.TNF_MIME_MEDIA) throw IOException("Ring record is not a MIME record")
            val type = String(record.type, Charsets.US_ASCII)
            if (type != Ring.NDEF_MIME_TYPE) throw IOException("Unexpected ring MIME type: $type")
            val payload = record.payload
            if (payload.size != Ring.PACKED_BYTES) {
                throw IOException("Ring payload must be exactly 128 bytes (found ${payload.size})")
            }
            val ring = Ring.unpack(payload)
            if (!ring.verify(issuerPub)) throw IOException("Issuer seal invalid — not a LETHE ring for this POC issuer")
            return ring
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e.message ?: "Could not read the ring", e)
        } finally {
            try {
                ndef.close()
            } catch (_: Exception) {
            }
        }
    }

    @Throws(IOException::class)
    fun write(tag: Tag, ring: Ring, issuerPub: ByteArray) {
        if (!ring.verify(issuerPub)) throw IOException("Refusing to write a ring with an invalid issuer seal")
        val payload = ring.pack()
        if (payload.size != Ring.PACKED_BYTES) throw IOException("Ring image must be 128 bytes")
        val message = NdefMessage(arrayOf(NdefRecord.createMime(Ring.NDEF_MIME_TYPE, payload)))
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            try {
                ndef.connect()
                if (!ndef.isWritable) throw IOException("Ring tag is read-only")
                val needed = message.toByteArray().size
                if (ndef.maxSize < needed) {
                    throw IOException("Ring tag is too small: need $needed B of NDEF space, tag has ${ndef.maxSize} B")
                }
                ndef.writeNdefMessage(message)
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException(e.message ?: "Could not write the ring", e)
            } finally {
                try {
                    ndef.close()
                } catch (_: Exception) {
                }
            }
        } else {
            val formatable = NdefFormatable.get(tag)
                ?: throw IOException("Tag is neither NDEF-formatted nor NDEF-formattable")
            try {
                formatable.connect()
                formatable.format(message)
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException(e.message ?: "Could not format the ring tag", e)
            } finally {
                try {
                    formatable.close()
                } catch (_: Exception) {
                }
            }
        }
        // A write is only reported as successful after a read-back proves the
        // tag now holds one issuer-valid 128-byte ring record. A lost/torn write
        // or early tag removal therefore surfaces as an error.
        val readBack = try {
            read(tag, issuerPub)
        } catch (e: IOException) {
            throw IOException("Write could not be verified by read-back: ${e.message}", e)
        }
        if (!readBack.pack().contentEquals(payload)) {
            throw IOException("Ring read-back does not match the image that was written")
        }
    }
}
