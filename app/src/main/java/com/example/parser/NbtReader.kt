package com.example.parser

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

sealed interface NbtTag {
    data object End : NbtTag
    data class ByteTag(val value: Byte) : NbtTag
    data class ShortTag(val value: Short) : NbtTag
    data class IntTag(val value: Int) : NbtTag
    data class LongTag(val value: Long) : NbtTag
    data class FloatTag(val value: Float) : NbtTag
    data class DoubleTag(val value: Double) : NbtTag
    data class ByteArrayTag(val value: ByteArray) : NbtTag
    data class StringTag(val value: String) : NbtTag
    data class ListTag(val elementType: Int, val items: List<NbtTag>) : NbtTag
    data class CompoundTag(val entries: Map<String, NbtTag>) : NbtTag {
        fun getCompound(key: String): CompoundTag? = entries[key] as? CompoundTag
        fun getList(key: String): ListTag? = entries[key] as? ListTag
        fun getString(key: String): String? = (entries[key] as? StringTag)?.value
        fun getInt(key: String): Int? = (entries[key] as? IntTag)?.value
    }
    data class IntArrayTag(val value: IntArray) : NbtTag
    data class LongArrayTag(val value: LongArray) : NbtTag
}

object NbtReader {
    private const val MAX_DEPTH = 64
    private const val MAX_COLLECTION_SIZE = 2_000_000

    fun readRootCompound(
        bytes: ByteArray,
        offset: Int = 0,
        littleEndian: Boolean = true,
    ): Pair<String, NbtTag.CompoundTag> {
        val buf = ByteBuffer.wrap(bytes, offset, bytes.size - offset)
            .order(if (littleEndian) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        if (!buf.hasRemaining()) throw IllegalArgumentException("Empty NBT payload")
        val rootType = buf.get().toInt() and 0xFF
        if (rootType != 10) {
            throw IllegalArgumentException("Expected root CompoundTag (10), got $rootType")
        }
        val rootName = readString(buf)
        val root = readCompound(buf, 0)
        return rootName to root
    }

    private fun readTagPayload(buf: ByteBuffer, type: Int, depth: Int): NbtTag {
        if (depth > MAX_DEPTH) throw IllegalArgumentException("NBT nesting depth exceeded")
        return when (type) {
            0 -> NbtTag.End
            1 -> NbtTag.ByteTag(buf.get())
            2 -> NbtTag.ShortTag(buf.short)
            3 -> NbtTag.IntTag(buf.int)
            4 -> NbtTag.LongTag(buf.long)
            5 -> NbtTag.FloatTag(buf.float)
            6 -> NbtTag.DoubleTag(buf.double)
            7 -> {
                val len = buf.int
                require(len in 0..MAX_COLLECTION_SIZE) { "Invalid byte array length: $len" }
                val arr = ByteArray(len)
                buf.get(arr)
                NbtTag.ByteArrayTag(arr)
            }
            8 -> NbtTag.StringTag(readString(buf))
            9 -> {
                val elemType = buf.get().toInt() and 0xFF
                val len = buf.int
                require(len in 0..MAX_COLLECTION_SIZE) { "Invalid list length: $len" }
                val items = ArrayList<NbtTag>(minOf(len, 1024))
                for (i in 0 until len) {
                    items.add(readTagPayload(buf, elemType, depth + 1))
                }
                NbtTag.ListTag(elemType, items)
            }
            10 -> readCompound(buf, depth + 1)
            11 -> {
                val len = buf.int
                require(len in 0..MAX_COLLECTION_SIZE) { "Invalid int array length: $len" }
                val arr = IntArray(len)
                for (i in 0 until len) arr[i] = buf.int
                NbtTag.IntArrayTag(arr)
            }
            12 -> {
                val len = buf.int
                require(len in 0..MAX_COLLECTION_SIZE) { "Invalid long array length: $len" }
                val arr = LongArray(len)
                for (i in 0 until len) arr[i] = buf.long
                NbtTag.LongArrayTag(arr)
            }
            else -> throw IllegalArgumentException("Unknown NBT tag type: $type")
        }
    }

    private fun readCompound(buf: ByteBuffer, depth: Int): NbtTag.CompoundTag {
        if (depth > MAX_DEPTH) throw IllegalArgumentException("NBT nesting depth exceeded")
        val map = LinkedHashMap<String, NbtTag>()
        while (buf.hasRemaining()) {
            val type = buf.get().toInt() and 0xFF
            if (type == 0) break
            val name = readString(buf)
            val payload = readTagPayload(buf, type, depth + 1)
            map[name] = payload
        }
        return NbtTag.CompoundTag(map)
    }

    private fun readString(buf: ByteBuffer): String {
        val len = buf.short.toInt() and 0xFFFF
        require(len <= buf.remaining()) { "String length $len exceeds remaining bytes ${buf.remaining()}" }
        val bytes = ByteArray(len)
        buf.get(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}

object NbtWriter {
    fun writeRootCompound(name: String, compound: NbtTag.CompoundTag): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(10)
        writeString(out, name)
        writeCompoundPayload(out, compound)
        return out.toByteArray()
    }

    private fun writeCompoundPayload(out: ByteArrayOutputStream, compound: NbtTag.CompoundTag) {
        for ((k, v) in compound.entries) {
            val type = tagTypeOf(v)
            if (type == 0) continue
            out.write(type)
            writeString(out, k)
            writePayload(out, v)
        }
        out.write(0)
    }

    private fun writePayload(out: ByteArrayOutputStream, tag: NbtTag) {
        when (tag) {
            is NbtTag.End -> Unit
            is NbtTag.ByteTag -> out.write(tag.value.toInt())
            is NbtTag.ShortTag -> writeShortLE(out, tag.value.toInt())
            is NbtTag.IntTag -> writeIntLE(out, tag.value)
            is NbtTag.LongTag -> writeLongLE(out, tag.value)
            is NbtTag.FloatTag -> writeIntLE(out, java.lang.Float.floatToIntBits(tag.value))
            is NbtTag.DoubleTag -> writeLongLE(out, java.lang.Double.doubleToLongBits(tag.value))
            is NbtTag.ByteArrayTag -> {
                writeIntLE(out, tag.value.size)
                out.write(tag.value)
            }
            is NbtTag.StringTag -> writeString(out, tag.value)
            is NbtTag.ListTag -> {
                out.write(tag.elementType)
                writeIntLE(out, tag.items.size)
                for (item in tag.items) {
                    writePayload(out, item)
                }
            }
            is NbtTag.CompoundTag -> writeCompoundPayload(out, tag)
            is NbtTag.IntArrayTag -> {
                writeIntLE(out, tag.value.size)
                for (v in tag.value) writeIntLE(out, v)
            }
            is NbtTag.LongArrayTag -> {
                writeIntLE(out, tag.value.size)
                for (v in tag.value) writeLongLE(out, v)
            }
        }
    }

    private fun tagTypeOf(tag: NbtTag): Int = when (tag) {
        is NbtTag.End -> 0
        is NbtTag.ByteTag -> 1
        is NbtTag.ShortTag -> 2
        is NbtTag.IntTag -> 3
        is NbtTag.LongTag -> 4
        is NbtTag.FloatTag -> 5
        is NbtTag.DoubleTag -> 6
        is NbtTag.ByteArrayTag -> 7
        is NbtTag.StringTag -> 8
        is NbtTag.ListTag -> 9
        is NbtTag.CompoundTag -> 10
        is NbtTag.IntArrayTag -> 11
        is NbtTag.LongArrayTag -> 12
    }

    private fun writeString(out: ByteArrayOutputStream, s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeShortLE(out, bytes.size)
        out.write(bytes)
    }

    private fun writeShortLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeLongLE(out: ByteArrayOutputStream, v: Long) {
        for (shift in 0..56 step 8) {
            out.write(((v ushr shift) and 0xFFL).toInt())
        }
    }
}
