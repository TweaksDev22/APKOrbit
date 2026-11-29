package com.apkorbit.store.install

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/**
 * Applies a Google Play delta patch. Play's GZIPPED_BSDIFF patches are gzip streams of the
 * `ENDSLEY/BSDIFF43` layout: a 16-byte magic, the new file's size, then records of
 * (diff length, extra length, seek) each followed by the diff bytes (added to the old file's
 * bytes) and the extra bytes (copied as is). Numbers are 8-byte little-endian sign-magnitude.
 */
object BsPatch {
    private const val MAGIC = "ENDSLEY/BSDIFF43"

    class MalformedPatch(message: String) : IOException(message)

    /** Rebuilds [output] from [old] and an already-decompressed [patch] stream. */
    fun apply(old: File, patch: InputStream, output: File) {
        val input = DataInputStream(patch.buffered(64 * 1024))
        val magic = ByteArray(16).also { input.readFully(it) }
        if (String(magic, Charsets.US_ASCII) != MAGIC) throw MalformedPatch("Not an $MAGIC patch")
        val newSize = readOffset(input)
        if (newSize < 0) throw MalformedPatch("Negative output size")

        RandomAccessFile(old, "r").use { oldFile ->
            val oldSize = oldFile.length()
            output.outputStream().buffered(64 * 1024).use { out ->
                var newPos = 0L
                var oldPos = 0L
                val buf = ByteArray(64 * 1024)
                val oldBuf = ByteArray(64 * 1024)
                while (newPos < newSize) {
                    val diffLen = readOffset(input)
                    val extraLen = readOffset(input)
                    val seek = readOffset(input)
                    if (diffLen < 0 || extraLen < 0 || newPos + diffLen + extraLen > newSize) throw MalformedPatch("Bad record")

                    // Diff: new = old + delta, byte by byte; bytes past the old file count as zero.
                    var left = diffLen
                    while (left > 0) {
                        val n = minOf(left, buf.size.toLong()).toInt()
                        input.readFully(buf, 0, n)
                        val readable = (oldSize - oldPos).coerceIn(0, n.toLong()).toInt()
                        if (readable > 0 && oldPos >= 0) {
                            oldFile.seek(oldPos)
                            oldFile.readFully(oldBuf, 0, readable)
                        }
                        for (i in 0 until n) {
                            val o = if (i < readable && oldPos >= 0) oldBuf[i] else 0
                            buf[i] = (buf[i] + o).toByte()
                        }
                        out.write(buf, 0, n)
                        left -= n
                        oldPos += n
                        newPos += n
                    }

                    // Extra: copied straight from the patch.
                    left = extraLen
                    while (left > 0) {
                        val n = minOf(left, buf.size.toLong()).toInt()
                        input.readFully(buf, 0, n)
                        out.write(buf, 0, n)
                        left -= n
                        newPos += n
                    }
                    oldPos += seek
                }
            }
        }
    }

    private fun readOffset(input: DataInputStream): Long {
        val b = ByteArray(8)
        try {
            input.readFully(b)
        } catch (e: EOFException) {
            throw MalformedPatch("Truncated patch")
        }
        var y = (b[7].toLong() and 0x7F)
        for (i in 6 downTo 0) y = (y shl 8) or (b[i].toLong() and 0xFF)
        return if (b[7].toInt() and 0x80 != 0) -y else y
    }
}
