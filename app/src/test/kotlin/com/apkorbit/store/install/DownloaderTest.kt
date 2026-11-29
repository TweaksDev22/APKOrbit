package com.apkorbit.store.install

import com.apkorbit.store.data.play.DownloadFile
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Test

class DownloaderTest {
    private val data = Random(7).nextBytes(13 * 1024 * 1024 + 123) // above the parallel threshold

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun server(ranges: Boolean, hits: MutableList<String>) = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val range = request.headers["Range"]
                hits += range ?: "full"
                if (!ranges || range == null) return MockResponse.Builder().body(Buffer().write(data)).build()
                val (a, b) = range.removePrefix("bytes=").split('-').let { it[0].toLong() to (it[1].ifBlank { "${data.size - 1}" }).toLong() }
                return MockResponse.Builder().code(206)
                    .addHeader("Content-Range", "bytes $a-$b/${data.size}")
                    .body(Buffer().write(data, a.toInt(), (b - a + 1).toInt())).build()
            }
        }
    }

    private fun download(ranges: Boolean): Pair<ByteArray, List<String>> {
        val hits = mutableListOf<String>()
        server(ranges, hits).use { s ->
            s.start()
            val dir = File(System.getProperty("java.io.tmpdir"), "dl-" + System.nanoTime())
            val file = DownloadFile("base.apk", s.url("/app.apk").toString(), data.size.toLong(), sha256(data), "", DownloadFile.Kind.BASE)
            var last = 0L
            val out = runBlocking { Downloader(OkHttpClient(), dir).download("p", 1, listOf(file)) { done, _ -> last = done } }
            assertEquals(data.size.toLong(), last, "progress reaches the full size")
            return out.single().readBytes().also { dir.deleteRecursively() } to hits
        }
    }

    @Test
    fun bigFilesComeDownInParallelSegments() {
        val (bytes, hits) = download(ranges = true)
        assertContentEquals(data, bytes)
        assertEquals(5, hits.size, "one probe + four segments: $hits")
    }

    @Test
    fun serversWithoutRangesFallBackToOneStream() {
        val (bytes, hits) = download(ranges = false)
        assertContentEquals(data, bytes)
        assertEquals(listOf("bytes=0-0", "full"), hits)
    }
}
