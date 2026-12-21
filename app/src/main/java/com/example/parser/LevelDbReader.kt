package com.example.parser

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater

/**
 * Pure Kotlin reader for Minecraft Bedrock Edition LevelDB files (.ldb SSTables and .log WAL)
 * specifically extracting `structuretemplate_*` records stored by Structure Blocks.
 */
object LevelDbReader {

    private const val SSTABLE_MAGIC = -2646017456237118633L // 0xdb4775248b80fb57L
    private const val FOOTER_SIZE = 48
    private const val LOG_BLOCK_SIZE = 32768
    private const val LOG_HEADER_SIZE = 7

    private val STRUCTURE_KEY_PREFIX = "structuretemplate_".toByteArray(Charsets.UTF_8)

    data class ExtractedRecord(
        val key: String,
        val value: ByteArray,
    )

    class StreamingExtractor {
        private val merged = LinkedHashMap<String, Pair<Long, ByteArray?>>()
        var totalRecordsScanned: Int = 0
            private set

        fun feedLdb(bytes: ByteArray) {
            runCatching {
                parseSstTable(bytes) { rawInternalKey, value, seq, isPut ->
                    totalRecordsScanned++
                    if (startsWithPrefix(rawInternalKey, STRUCTURE_KEY_PREFIX)) {
                        val keyStr = String(rawInternalKey, Charsets.UTF_8)
                        val prev = merged[keyStr]
                        if (prev == null || seq >= prev.first) {
                            merged[keyStr] = seq to if (isPut) value else null
                        }
                    }
                }
            }
        }

        fun feedLog(bytes: ByteArray) {
            runCatching {
                parseLogFile(bytes) { keyBytes, value, seq, isPut ->
                    totalRecordsScanned++
                    if (startsWithPrefix(keyBytes, STRUCTURE_KEY_PREFIX)) {
                        val keyStr = String(keyBytes, Charsets.UTF_8)
                        val prev = merged[keyStr]
                        if (prev == null || seq >= prev.first) {
                            merged[keyStr] = seq to if (isPut) value else null
                        }
                    }
                }
            }
        }

        fun buildActiveRecords(): List<ExtractedRecord> {
            return merged.entries.mapNotNull { (k, pair) ->
                val v = pair.second
                if (v != null && v.isNotEmpty()) ExtractedRecord(k, v) else null
            }
        }
    }

    fun extractStructureTemplates(
        ldbFiles: List<Pair<String, ByteArray>>,
        logFiles: List<Pair<String, ByteArray>>,
    ): Pair<List<ExtractedRecord>, Int> {
        val extractor = StreamingExtractor()
        ldbFiles.sortedBy { extractFileNumber(it.first) }.forEach { extractor.feedLdb(it.second) }
        logFiles.sortedBy { extractFileNumber(it.first) }.forEach { extractor.feedLog(it.second) }
        return extractor.buildActiveRecords() to extractor.totalRecordsScanned
    }

    private fun extractFileNumber(path: String): Long {
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        return name.toLongOrNull() ?: 0L
    }

    private fun startsWithPrefix(data: ByteArray, prefix: ByteArray): Boolean {
        if (data.size < prefix.size) return false
        for (i in prefix.indices) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }

    private fun parseSstTable(
        bytes: ByteArray,
        onEntry: (userKey: ByteArray, value: ByteArray, seq: Long, isPut: Boolean) -> Unit,
    ) {
        if (bytes.size < FOOTER_SIZE) return
        val footerStart = bytes.size - FOOTER_SIZE
        val footerBuf = ByteBuffer.wrap(bytes, footerStart, FOOTER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        readVarint64(footerBuf) // metaindex offset
        readVarint64(footerBuf) // metaindex size
        val indexOffset = readVarint64(footerBuf)
        val indexSize = readVarint64(footerBuf)

        val magicBuf = ByteBuffer.wrap(bytes, bytes.size - 8, 8).order(ByteOrder.LITTLE_ENDIAN)
        val magic = magicBuf.long
        if (magic != SSTABLE_MAGIC) return

        val indexData = readAndDecompressBlock(bytes, indexOffset.toInt(), indexSize.toInt()) ?: return
        val dataBlockHandles = ArrayList<Pair<Long, Long>>()

        iterateDataBlock(indexData) { _, handleBytes ->
            val hBuf = ByteBuffer.wrap(handleBytes)
            val blockOff = readVarint64(hBuf)
            val blockSz = readVarint64(hBuf)
            dataBlockHandles.add(blockOff to blockSz)
        }

        for ((off, sz) in dataBlockHandles) {
            val block = readAndDecompressBlock(bytes, off.toInt(), sz.toInt()) ?: continue
            iterateDataBlock(block) { internalKey, value ->
                if (internalKey.size >= 8) {
                    val userKeyLen = internalKey.size - 8
                    val userKey = internalKey.copyOfRange(0, userKeyLen)
                    val tag = ByteBuffer.wrap(internalKey, userKeyLen, 8)
                        .order(ByteOrder.LITTLE_ENDIAN).long
                    val valueType = (tag and 0xFFL).toInt()
                    val seq = tag ushr 8
                    onEntry(userKey, value, seq, valueType == 1)
                }
            }
        }
    }

    private fun readAndDecompressBlock(file: ByteArray, offset: Int, size: Int): ByteArray? {
        if (offset < 0 || size <= 0 || offset + size + 1 > file.size) return null
        val compressionType = file[offset + size].toInt() and 0xFF
        val compressed = file.copyOfRange(offset, offset + size)
        return when (compressionType) {
            0 -> compressed
            1 -> runCatching { decompressSnappy(compressed) }.getOrNull()
            2 -> runCatching { decompressZlib(compressed, nowrap = false) }.getOrNull()
            4 -> runCatching { decompressZlib(compressed, nowrap = true) }.getOrNull()
            else -> null
        }
    }

    private fun iterateDataBlock(
        block: ByteArray,
        onEntry: (key: ByteArray, value: ByteArray) -> Unit,
    ) {
        if (block.size < 4) return
        val numRestarts = ByteBuffer.wrap(block, block.size - 4, 4)
            .order(ByteOrder.LITTLE_ENDIAN).int
        if (numRestarts < 0 || numRestarts * 4 + 4 > block.size) return
        val dataEnd = block.size - 4 - numRestarts * 4
        val buf = ByteBuffer.wrap(block, 0, dataEnd)
        var prevKey = ByteArray(0)

        while (buf.hasRemaining()) {
            val shared = readVarint32(buf)
            val nonShared = readVarint32(buf)
            val valueLen = readVarint32(buf)
            if (shared < 0 || nonShared < 0 || valueLen < 0) break
            if (shared > prevKey.size || buf.remaining() < nonShared + valueLen) break

            val key = ByteArray(shared + nonShared)
            if (shared > 0) System.arraycopy(prevKey, 0, key, 0, shared)
            buf.get(key, shared, nonShared)
            val value = ByteArray(valueLen)
            buf.get(value)
            prevKey = key
            onEntry(key, value)
        }
    }

    private fun parseLogFile(
        bytes: ByteArray,
        onEntry: (key: ByteArray, value: ByteArray, seq: Long, isPut: Boolean) -> Unit,
    ) {
        var offset = 0
        var fragmentBuffer = ByteArrayOutputStream()
        var inFragment = false

        while (offset < bytes.size) {
            val blockOffset = offset % LOG_BLOCK_SIZE
            val remainingInBlock = LOG_BLOCK_SIZE - blockOffset
            if (remainingInBlock < LOG_HEADER_SIZE) {
                offset += remainingInBlock
                continue
            }
            if (offset + LOG_HEADER_SIZE > bytes.size) break

            val length = (bytes[offset + 4].toInt() and 0xFF) or
                ((bytes[offset + 5].toInt() and 0xFF) shl 8)
            val type = bytes[offset + 6].toInt() and 0xFF
            offset += LOG_HEADER_SIZE

            if (length < 0 || offset + length > bytes.size) break

            when (type) {
                1 -> {
                    parseWriteBatch(bytes.copyOfRange(offset, offset + length), onEntry)
                    inFragment = false
                }
                2 -> {
                    fragmentBuffer = ByteArrayOutputStream()
                    fragmentBuffer.write(bytes, offset, length)
                    inFragment = true
                }
                3 -> {
                    if (inFragment) fragmentBuffer.write(bytes, offset, length)
                }
                4 -> {
                    if (inFragment) {
                        fragmentBuffer.write(bytes, offset, length)
                        parseWriteBatch(fragmentBuffer.toByteArray(), onEntry)
                        inFragment = false
                    }
                }
            }
            offset += length
        }
    }

    private fun parseWriteBatch(
        batch: ByteArray,
        onEntry: (key: ByteArray, value: ByteArray, seq: Long, isPut: Boolean) -> Unit,
    ) {
        if (batch.size < 12) return
        val header = ByteBuffer.wrap(batch, 0, 12).order(ByteOrder.LITTLE_ENDIAN)
        var seq = header.long
        val count = header.int
        val buf = ByteBuffer.wrap(batch, 12, batch.size - 12)

        for (i in 0 until count) {
            if (!buf.hasRemaining()) break
            val recordType = buf.get().toInt() and 0xFF
            val keyLen = readVarint32(buf)
            if (keyLen < 0 || keyLen > buf.remaining()) break
            val key = ByteArray(keyLen)
            buf.get(key)
            when (recordType) {
                1 -> {
                    val valLen = readVarint32(buf)
                    if (valLen < 0 || valLen > buf.remaining()) break
                    val value = ByteArray(valLen)
                    buf.get(value)
                    onEntry(key, value, seq, true)
                }
                0 -> {
                    onEntry(key, ByteArray(0), seq, false)
                }
                else -> break
            }
            seq++
        }
    }

    private fun readVarint32(buf: ByteBuffer): Int {
        var result = 0
        var shift = 0
        while (buf.hasRemaining() && shift < 35) {
            val b = buf.get().toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        return -1
    }

    private fun readVarint64(buf: ByteBuffer): Long {
        var result = 0L
        var shift = 0
        while (buf.hasRemaining() && shift < 70) {
            val b = (buf.get().toInt() and 0xFF).toLong()
            result = result or ((b and 0x7FL) shl shift)
            if ((b and 0x80L) == 0L) return result
            shift += 7
        }
        return 0L
    }

    private fun decompressZlib(input: ByteArray, nowrap: Boolean): ByteArray {
        val inflater = Inflater(nowrap)
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream(input.size * 2)
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buffer, 0, count)
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    private fun decompressSnappy(input: ByteArray): ByteArray {
        val buf = ByteBuffer.wrap(input)
        val uncompressedLen = readVarint32(buf)
        if (uncompressedLen < 0 || uncompressedLen > 64_000_000) {
            throw IllegalArgumentException("Invalid snappy length")
        }
        val out = ByteArray(uncompressedLen)
        var outPos = 0

        while (buf.hasRemaining() && outPos < uncompressedLen) {
            val tag = buf.get().toInt() and 0xFF
            when (tag and 0x03) {
                0 -> {
                    var len = (tag ushr 2) + 1
                    if (len > 60) {
                        val extraBytes = len - 60
                        var actualLen = 0
                        for (i in 0 until extraBytes) {
                            actualLen = actualLen or ((buf.get().toInt() and 0xFF) shl (8 * i))
                        }
                        len = actualLen + 1
                    }
                    buf.get(out, outPos, len)
                    outPos += len
                }
                1 -> {
                    val len = ((tag ushr 2) and 0x07) + 4
                    val offset = ((tag and 0xE0) shl 3) or (buf.get().toInt() and 0xFF)
                    copyOverlap(out, outPos, offset, len)
                    outPos += len
                }
                2 -> {
                    val len = (tag ushr 2) + 1
                    val offset = (buf.get().toInt() and 0xFF) or ((buf.get().toInt() and 0xFF) shl 8)
                    copyOverlap(out, outPos, offset, len)
                    outPos += len
                }
                3 -> {
                    val len = (tag ushr 2) + 1
                    val offset = (buf.get().toInt() and 0xFF) or
                        ((buf.get().toInt() and 0xFF) shl 8) or
                        ((buf.get().toInt() and 0xFF) shl 16) or
                        ((buf.get().toInt() and 0xFF) shl 24)
                    copyOverlap(out, outPos, offset, len)
                    outPos += len
                }
            }
        }
        return out
    }

    private fun copyOverlap(out: ByteArray, outPos: Int, offset: Int, len: Int) {
        require(offset in 1..outPos) { "Invalid Snappy backreference offset=$offset at $outPos" }
        for (i in 0 until len) {
            out[outPos + i] = out[outPos - offset + i]
        }
    }
}
