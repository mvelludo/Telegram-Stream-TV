package com.saiesh.tele.core.stream

import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TdLibStreamServerTest {
    @Test
    fun parsesOpenClosedAndSuffixRanges() {
        assertEquals(ByteRange(0, 99), parseRangeHeader("bytes=0-", 100))
        assertEquals(ByteRange(10, 20), parseRangeHeader("bytes=10-20", 100))
        assertEquals(ByteRange(90, 99), parseRangeHeader("bytes=-10", 100))
        assertEquals(ByteRange(50, 99), parseRangeHeader("bytes=50-999", 100))
        assertNull(parseRangeHeader("bytes=100-120", 100))
        assertNull(parseRangeHeader("bytes=20-10", 100))
        assertNull(parseRangeHeader("items=0-5", 100))
    }

    @Test
    fun writes206And416HeadersAndStreamsFileSlice() {
        val temp = File.createTempFile("tele-stream-test", ".bin")
        try {
            temp.writeBytes("0123456789ABCDEF".toByteArray(StandardCharsets.US_ASCII))
            val out = ByteArrayOutputStream()
            val range = parseRangeHeader("bytes=4-9", temp.length())!!
            writeStreamResponseHeaders(out, temp.length(), "video/mp4", range, rangeRequested = true)
            streamLocalFileRange(temp, range, out)
            val response = out.toString(StandardCharsets.US_ASCII.name())
            assertTrue(response.startsWith("HTTP/1.1 206 Partial Content\r\n"))
            assertTrue(response.contains("Content-Range: bytes 4-9/16\r\n"))
            assertTrue(response.contains("Content-Length: 6\r\n"))
            assertTrue(response.endsWith("\r\n\r\n456789"))

            val out416 = ByteArrayOutputStream()
            writeStreamResponseHeaders(out416, temp.length(), "video/mp4", null, rangeRequested = true)
            val resp416 = out416.toString(StandardCharsets.US_ASCII.name())
            assertTrue(resp416.startsWith("HTTP/1.1 416 Range Not Satisfiable\r\n"))
            assertTrue(resp416.contains("Content-Range: bytes */16\r\n"))
        } finally {
            temp.delete()
        }
    }
}
