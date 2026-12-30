package com.example.ui.education

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.Closeable
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.min

/**
 * Pure Kotlin random-access AES-128-CTR decryptor operating strictly in RAM.
 *
 * Computes the exact 128-bit big-endian CTR block counter for any byte offset
 * so Media3/ExoPlayer can seek instantaneously without writing plaintext media to disk.
 */
internal class AesCtrRandomAccessDecryptor(
    private val file: File,
    private val keyBytes: ByteArray = DEFAULT_KEY_BYTES,
    private val ivBytes: ByteArray = DEFAULT_IV_BYTES
) : Closeable {

    private var raf: RandomAccessFile? = null
    private var cipher: Cipher? = null
    private var scratchBuffer = ByteArray(SCRATCH_BUFFER_SIZE)
    private var fileLengthBytes: Long = 0L

    val fileLength: Long
        get() = fileLengthBytes

    fun open(position: Long) {
        if (!file.exists() || !file.isFile) {
            throw FileNotFoundException("Encrypted video file not found: ${file.name}")
        }
        val openedRaf = RandomAccessFile(file, "r")
        raf = openedRaf
        fileLengthBytes = openedRaf.length()
        if (position < 0L || position > fileLengthBytes) {
            close()
            throw IOException("Seek position $position out of bounds for length $fileLengthBytes")
        }
        seekInternal(openedRaf, position)
    }

    /**
     * Repositions the underlying file and AES-CTR keystream to [position] without reopening the file.
     */
    fun seek(position: Long) {
        val currentRaf = raf ?: throw IOException("Decryptor is not open")
        if (position < 0L || position > fileLengthBytes) {
            throw IOException("Seek position $position out of bounds for length $fileLengthBytes")
        }
        seekInternal(currentRaf, position)
    }

    private fun seekInternal(openedRaf: RandomAccessFile, position: Long) {
        val blockIndex = position / AES_BLOCK_SIZE
        val blockOffset = (position % AES_BLOCK_SIZE).toInt()
        val counterIv = computeCounterIv(ivBytes, blockIndex)

        val newCipher = Cipher.getInstance("AES/CTR/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(counterIv))
        }
        if (blockOffset > 0) {
            // Advance keystream within the current 16-byte block so the next update aligns exactly to `position`.
            val skipIn = ByteArray(blockOffset)
            val skipOut = ByteArray(blockOffset)
            newCipher.update(skipIn, 0, blockOffset, skipOut, 0)
        }
        openedRaf.seek(position)
        cipher = newCipher
    }

    /**
     * Reads up to [length] decrypted bytes into [target] starting at [offset].
     * Returns `-1` at EOF.
     */
    fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val currentRaf = raf ?: throw IOException("Decryptor is not open")
        val currentCipher = cipher ?: throw IOException("Cipher is not initialized")

        val toRead = min(length, scratchBuffer.size)
        val bytesRead = currentRaf.read(scratchBuffer, 0, toRead)
        if (bytesRead == -1) return -1

        val produced = currentCipher.update(scratchBuffer, 0, bytesRead, target, offset)
        return if (produced > 0) {
            produced
        } else {
            val fallback = currentCipher.update(scratchBuffer, 0, bytesRead) ?: return 0
            System.arraycopy(fallback, 0, target, offset, fallback.size)
            fallback.size
        }
    }

    override fun close() {
        cipher = null
        val toClose = raf
        raf = null
        runCatching { toClose?.close() }
        // Clear scratch buffer containing ciphertext chunks.
        scratchBuffer.fill(0)
    }

    companion object {
        const val AES_KEY: String = "LabRAC_Excel_K26"
        const val AES_IV: String = "LabRAC_InitVec16"
        const val AES_BLOCK_SIZE: Long = 16L
        private const val SCRATCH_BUFFER_SIZE: Int = 64 * 1024

        val DEFAULT_KEY_BYTES: ByteArray = AES_KEY.toByteArray(Charsets.UTF_8)
        val DEFAULT_IV_BYTES: ByteArray = AES_IV.toByteArray(Charsets.UTF_8)

        /**
         * Adds [blockIndex] to a 16-byte big-endian unsigned initial counter vector.
         */
        fun computeCounterIv(baseIv: ByteArray, blockIndex: Long): ByteArray {
            require(baseIv.size == 16) { "AES-CTR IV must be exactly 16 bytes" }
            require(blockIndex >= 0L) { "CTR block index must be non-negative" }
            val result = baseIv.copyOf()
            var carry = blockIndex
            var i = 15
            while (i >= 0 && carry > 0L) {
                val sum = (result[i].toLong() and 0xFFL) + (carry and 0xFFL)
                result[i] = (sum and 0xFFL).toByte()
                carry = (carry ushr 8) + (sum ushr 8)
                i--
            }
            return result
        }
    }
}

/**
 * Media3 [DataSource] that streams and decrypts local AES-128-CTR `.enc` lesson videos
 * purely in RAM with instant random-access seeking.
 */
@OptIn(UnstableApi::class)
class EncryptedFileDataSource(
    private val keyBytes: ByteArray = AesCtrRandomAccessDecryptor.DEFAULT_KEY_BYTES,
    private val ivBytes: ByteArray = AesCtrRandomAccessDecryptor.DEFAULT_IV_BYTES
) : BaseDataSource(/* isNetwork = */ false) {

    private var decryptor: AesCtrRandomAccessDecryptor? = null
    private var currentUri: Uri? = null
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        currentUri = uri
        transferInitializing(dataSpec)

        val path = uri.path ?: throw IOException("Missing file path in URI: $uri")
        val targetFile = File(path)
        val localDecryptor = AesCtrRandomAccessDecryptor(targetFile, keyBytes, ivBytes)
        try {
            localDecryptor.open(dataSpec.position)
            val available = localDecryptor.fileLength - dataSpec.position
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                min(dataSpec.length, available)
            } else {
                available
            }
            decryptor = localDecryptor
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: IOException) {
            localDecryptor.close()
            throw e
        } catch (e: Exception) {
            localDecryptor.close()
            throw IOException("Failed to open encrypted lesson: ${e.message}", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val activeDecryptor = decryptor ?: return C.RESULT_END_OF_INPUT

        val bytesToRead = min(length.toLong(), bytesRemaining).toInt()
        val bytesRead = activeDecryptor.read(buffer, offset, bytesToRead)
        if (bytesRead == -1) {
            return C.RESULT_END_OF_INPUT
        }
        bytesRemaining -= bytesRead
        bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        val activeDecryptor = decryptor
        decryptor = null
        activeDecryptor?.close()
        bytesRemaining = 0L
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val keyBytes: ByteArray = AesCtrRandomAccessDecryptor.DEFAULT_KEY_BYTES,
        private val ivBytes: ByteArray = AesCtrRandomAccessDecryptor.DEFAULT_IV_BYTES
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = EncryptedFileDataSource(keyBytes, ivBytes)
    }
}
