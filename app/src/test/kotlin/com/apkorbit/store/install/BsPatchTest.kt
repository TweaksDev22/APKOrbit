package com.apkorbit.store.install

import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class BsPatchTest {

    private fun offset(v: Long): ByteArray {
        val b = ByteArray(8)
        var x = if (v < 0) -v else v
        for (i in 0 until 8) { b[i] = (x and 0xFF).toByte(); x = x shr 8 }
        if (v < 0) b[7] = (b[7].toInt() or 0x80).toByte()
        return b
    }

    /** Builds an ENDSLEY/BSDIFF43 patch from (diffAgainstOld, extra, seek) records. */
    private fun patch(newSize: Long, records: List<Triple<ByteArray, ByteArray, Long>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("ENDSLEY/BSDIFF43".toByteArray())
        out.write(offset(newSize))
        records.forEach { (diff, extra, seek) ->
            out.write(offset(diff.size.toLong())); out.write(offset(extra.size.toLong())); out.write(offset(seek))
            out.write(diff); out.write(extra)
        }
        return out.toByteArray()
    }

    private fun temp(bytes: ByteArray) = File.createTempFile("old", ".bin").apply { writeBytes(bytes); deleteOnExit() }

    @Test
    fun rebuildsNewFileFromOldAndPatch() {
        val old = "hello world, this is version one".toByteArray()
        val new = "hello WORLD, this is version two!!".toByteArray()
        // Diff covers the common length (byte-wise new - old), extra carries the tail.
        val common = old.size
        val diff = ByteArray(common) { i -> (new[i] - old[i]).toByte() }
        val extra = new.copyOfRange(common, new.size)
        val out = File.createTempFile("new", ".bin").apply { deleteOnExit() }
        BsPatch.apply(temp(old), patch(new.size.toLong(), listOf(Triple(diff, extra, 0L))).inputStream(), out)
        assertContentEquals(new, out.readBytes())
    }

    @Test
    fun followsSeeksAcrossRecords() {
        val old = "AAAABBBBCCCC".toByteArray()
        // New = "CCCC" (from old offset 8) + "AAAA" (back to offset 0).
        val zero4 = ByteArray(4) // a zero diff copies the old bytes unchanged
        val fixed = listOf(
            Triple(ByteArray(0), ByteArray(0), 8L),  // seek to "CCCC"
            Triple(zero4, ByteArray(0), -12L),       // copy it (old pos -> 12), then seek back to 0
            Triple(zero4, ByteArray(0), 0L),         // copy "AAAA"
        )
        val out = File.createTempFile("new", ".bin").apply { deleteOnExit() }
        BsPatch.apply(temp(old), patch(8, fixed).inputStream(), out)
        assertContentEquals("CCCCAAAA".toByteArray(), out.readBytes())
    }

    @Test
    fun rejectsOtherFormats() {
        assertFailsWith<BsPatch.MalformedPatch> {
            BsPatch.apply(temp(ByteArray(4)), "BSDIFF40xxxxxxxxxxxxxxxx".toByteArray().inputStream(), File.createTempFile("out", ".bin"))
        }
    }
}
