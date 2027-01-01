package com.saiesh.tele.core.stream

import android.util.Log
import com.saiesh.tele.core.tdlib.TdLibClient
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "TdLibStreamServer"
private const val STREAM_CHUNK_BYTES = 1024L * 1024L
private const val IO_BUFFER_BYTES = 64 * 1024
private const val TDLIB_QUERY_TIMEOUT_SECONDS = 30L
private const val CACHE_IMMUNITY_SECONDS = 300
private const val DOWNLOAD_PRIORITY = 32
private const val SERVER_BACKLOG = 64
private const val MAX_EMPTY_RETRIES = 4
private const val EMPTY_RETRY_DELAY_MS = 250L

internal data class ByteRange(
    val start: Long,
    val end: Long,
) {
    val length: Long
        get() = end - start + 1L
}

internal fun parseRangeHeader(
    header: String?,
    totalSize: Long,
): ByteRange? {
    if (header.isNullOrBlank() || totalSize <= 0L) return null
    val trimmed = header.trim()
    if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
    val spec = trimmed.substring(6).substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startPart = spec.substring(0, dash).trim()
    val endPart = spec.substring(dash + 1).trim()
    return if (startPart.isEmpty()) {
        val suffix = endPart.toLongOrNull() ?: return null
        if (suffix <= 0L) return null
        val start = (totalSize - suffix).coerceAtLeast(0L)
        ByteRange(start, totalSize - 1L)
    } else {
        val start = startPart.toLongOrNull() ?: return null
        if (start < 0L || start >= totalSize) return null
        val rawEnd = if (endPart.isEmpty()) totalSize - 1L else endPart.toLongOrNull() ?: return null
        if (rawEnd < start) return null
        ByteRange(start, rawEnd.coerceAtMost(totalSize - 1L))
    }
}

internal fun isRangeSyntaxPresent(header: String?): Boolean =
    !header.isNullOrBlank() && header.trim().startsWith("bytes=", ignoreCase = true)

internal fun writeStreamResponseHeaders(
    out: OutputStream,
    totalSize: Long,
    mimeType: String,
    range: ByteRange?,
    rangeRequested: Boolean,
) {
    val status =
        when {
            range != null -> "206 Partial Content"
            rangeRequested -> "416 Range Not Satisfiable"
            else -> "200 OK"
        }
    val sb = StringBuilder()
    sb.append("HTTP/1.1 ").append(status).append("\r\n")
    sb.append("Accept-Ranges: bytes\r\n")
    sb.append("Content-Type: ").append(mimeType).append("\r\n")
    sb.append("Connection: close\r\n")
    when {
        range != null -> {
            sb.append("Content-Range: bytes ${range.start}-${range.end}/$totalSize\r\n")
            sb.append("Content-Length: ${range.length}\r\n")
        }

        rangeRequested -> {
            sb.append("Content-Range: bytes */$totalSize\r\n")
            sb.append("Content-Length: 0\r\n")
        }

        else -> {
            sb.append("Content-Length: $totalSize\r\n")
        }
    }
    sb.append("\r\n")
    out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
}

internal fun streamLocalFileRange(
    file: File,
    range: ByteRange,
    out: OutputStream,
) {
    val buffer = ByteArray(IO_BUFFER_BYTES)
    var remaining = range.length
    RandomAccessFile(file, "r").use { raf ->
        raf.seek(range.start)
        while (remaining > 0L) {
            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
            val read = raf.read(buffer, 0, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
    }
}

interface TdLibFileFetcher {
    fun getFile(fileId: Int): TdApi.File?

    fun downloadChunk(
        fileId: Int,
        offset: Long,
        limit: Long,
    ): TdApi.File?
}

private class ClientFileFetcher(
    private val client: Client,
) : TdLibFileFetcher {
    override fun getFile(fileId: Int): TdApi.File? {
        val obj = sendBlocking(TdApi.GetFile(fileId))
        if (obj is TdApi.Error) {
            Log.e(TAG, "GetFile($fileId) error: ${obj.code} ${obj.message}")
            return null
        }
        return obj as? TdApi.File
    }

    override fun downloadChunk(
        fileId: Int,
        offset: Long,
        limit: Long,
    ): TdApi.File? {
        val obj =
            sendBlocking(
                TdApi.DownloadFile(
                    fileId,
                    DOWNLOAD_PRIORITY,
                    offset,
                    limit,
                    true,
                ),
            )
        if (obj is TdApi.Error) {
            Log.e(TAG, "DownloadFile($fileId, offset=$offset, limit=$limit) error: ${obj.code} ${obj.message}")
            return null
        }
        return obj as? TdApi.File
    }

    private fun sendBlocking(request: TdApi.Function<*>): TdApi.Object? {
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<TdApi.Object?>()
        client.send(request) { obj ->
            resultRef.set(obj)
            latch.countDown()
        }
        return if (latch.await(TDLIB_QUERY_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            resultRef.get()
        } else {
            Log.w(TAG, "TDLib query timed out: ${request.javaClass.simpleName}")
            null
        }
    }
}

class TdLibStreamServer(
    private val client: Client = TdLibClient.client,
    private val fileFetcher: TdLibFileFetcher = ClientFileFetcher(client),
) {
    private val running = AtomicBoolean(false)
    private val lock = Any()
    private val activeStreams = AtomicInteger(0)
    private val fileLocks = ConcurrentHashMap<Int, Any>()
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workers: ExecutorService? = null

    @Volatile private var port: Int = -1

    fun activeStreamCount(): Int = activeStreams.get()

    fun ensureStarted(): Int {
        if (running.get() && port > 0 && serverSocket?.isClosed == false) return port
        synchronized(lock) {
            if (running.get() && port > 0 && serverSocket?.isClosed == false) return port
            val socket =
                ServerSocket().apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), SERVER_BACKLOG)
                }
            serverSocket = socket
            port = socket.localPort
            workers = Executors.newCachedThreadPool()
            running.set(true)
            acceptThread =
                Thread(
                    { acceptLoop(socket) },
                    "tdlib-stream-accept",
                ).apply {
                    isDaemon = true
                    start()
                }
            Log.i(TAG, "Stream server listening on 127.0.0.1:$port")
            return port
        }
    }

    fun buildStreamUrl(
        fileId: Int,
        mimeType: String? = null,
        title: String? = null,
    ): String {
        val activePort = ensureStarted()
        val mime = URLEncoder.encode(mimeType?.takeIf { it.isNotBlank() } ?: "video/mp4", "UTF-8")
        val name = URLEncoder.encode((title ?: "video").take(64), "UTF-8")
        return "http://127.0.0.1:$activePort/stream/$fileId?mime=$mime&name=$name"
    }

    fun getCacheSizeBytes(onResult: (Long) -> Unit) {
        client.send(TdApi.GetStorageStatistics(0)) { result ->
            val stats = result as? TdApi.StorageStatistics
            onResult(stats?.size ?: 0L)
        }
    }

    fun enforceCacheLimit(maxBytes: Long) {
        val fileTypes = mediaFileTypes()
        client.send(
            TdApi.OptimizeStorage(
                maxBytes,
                -1,
                -1,
                CACHE_IMMUNITY_SECONDS,
                fileTypes,
                longArrayOf(),
                longArrayOf(),
                false,
                0,
            ),
        ) { result ->
            if (result is TdApi.Error) {
                Log.w(TAG, "OptimizeStorage error: ${result.message}")
            }
        }
    }

    fun clearMediaCache(onResult: (Long, String?) -> Unit) {
        val fileTypes = mediaFileTypes()
        client.send(
            TdApi.OptimizeStorage(
                0L,
                -1,
                -1,
                0,
                fileTypes,
                longArrayOf(),
                longArrayOf(),
                false,
                0,
            ),
        ) { result ->
            when (result) {
                is TdApi.StorageStatistics -> onResult(result.size, null)
                is TdApi.Error -> onResult(0L, result.message)
                else -> onResult(0L, "Failed to clear cache")
            }
        }
    }

    fun shutdown() {
        val socketToClose: ServerSocket?
        val poolToClose: ExecutorService?
        synchronized(lock) {
            if (!running.getAndSet(false)) return
            Log.i(TAG, "Stream server shutting down (was port=$port)")
            port = -1
            socketToClose = serverSocket
            serverSocket = null
            poolToClose = workers
            workers = null
            acceptThread = null
        }
        try {
            socketToClose?.close()
        } catch (_: Exception) {
        }
        poolToClose?.shutdownNow()
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running.get()) {
            try {
                val clientSocket = socket.accept()
                workers?.execute { handleClient(clientSocket) } ?: clientSocket.close()
            } catch (e: Exception) {
                if (!running.get()) return
                Log.w(TAG, "acceptLoop error", e)
            }
        }
    }

    private fun handleClient(socket: Socket) {
        activeStreams.incrementAndGet()
        try {
            socket.use { s ->
                try {
                    s.soTimeout = 30_000
                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII))
                    val requestLine = reader.readLine() ?: return
                    val parts = requestLine.split(" ")
                    if (parts.size < 2) return
                    val method = parts[0].uppercase()
                    val target = parts[1]
                    var rangeHeader: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0 && line.substring(0, idx).trim().equals("Range", ignoreCase = true)) {
                            rangeHeader = line.substring(idx + 1).trim()
                        }
                    }
                    val out = BufferedOutputStream(s.getOutputStream(), IO_BUFFER_BYTES)
                    if (method != "GET" && method != "HEAD") {
                        out.write("HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                        out.flush()
                        return
                    }
                    val path = target.substringBefore('?')
                    val query = target.substringAfter('?', "")
                    val fileId = path.removePrefix("/stream/").substringBefore('/').toIntOrNull()
                    if (fileId == null) {
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                        out.flush()
                        return
                    }
                    val mime = parseQueryParam(query, "mime") ?: "video/mp4"
                    Log.i(TAG, "$method /stream/$fileId range=$rangeHeader mime=$mime")
                    serveTdLibFile(fileId, mime, rangeHeader, method == "HEAD", out)
                    out.flush()
                } catch (e: Exception) {
                    Log.w(TAG, "Client stream error: ${e.javaClass.simpleName}: ${e.message}")
                }
            }
        } finally {
            activeStreams.decrementAndGet()
        }
    }

    private fun serveTdLibFile(
        fileId: Int,
        mimeType: String,
        rangeHeader: String?,
        headOnly: Boolean,
        out: OutputStream,
    ) {
        val meta = fileFetcher.getFile(fileId)
        val totalSize =
            meta?.let { if (it.size > 0L) it.size else it.expectedSize } ?: 0L
        Log.i(
            TAG,
            "file=$fileId size=${meta?.size} expected=${meta?.expectedSize} " +
                "localPath='${meta?.local?.path}' done=${meta?.local?.isDownloadingCompleted} " +
                "offset=${meta?.local?.downloadOffset} prefix=${meta?.local?.downloadedPrefixSize} " +
                "downloaded=${meta?.local?.downloadedSize}",
        )
        if (meta == null || totalSize <= 0L) {
            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            return
        }
        val rangeRequested = isRangeSyntaxPresent(rangeHeader)
        val range = parseRangeHeader(rangeHeader, totalSize)
        writeStreamResponseHeaders(out, totalSize, mimeType, range, rangeRequested)
        out.flush()
        if (headOnly || (rangeRequested && range == null)) return

        val effectiveRange = range ?: ByteRange(0L, totalSize - 1L)
        var currentPos = effectiveRange.start
        val buffer = ByteArray(IO_BUFFER_BYTES)
        var emptyRetries = 0
        var totalSent = 0L

        val fileLock = fileLocks.computeIfAbsent(fileId) { Any() }
        while (running.get() && currentPos <= effectiveRange.end) {
            val remaining = effectiveRange.end - currentPos + 1L
            val chunkSize = minOf(remaining, STREAM_CHUNK_BYTES)
            var bytesReadTotal = 0L
            var shouldBreak = false
            var shouldSleep = false

            synchronized(fileLock) {
                val downloaded = fileFetcher.downloadChunk(fileId, currentPos, chunkSize)
                if (downloaded == null) {
                    Log.w(TAG, "file=$fileId downloadChunk returned null at pos=$currentPos")
                    shouldBreak = true
                    return@synchronized
                }
                val local = downloaded.local
                val localPath = local?.path
                val localFile = if (!localPath.isNullOrBlank()) File(localPath) else null
                val fileLen = localFile?.takeIf { it.exists() }?.length() ?: 0L
                Log.d(
                    TAG,
                    "file=$fileId pos=$currentPos req=$chunkSize path='$localPath' fileLen=$fileLen " +
                        "offset=${local?.downloadOffset} prefix=${local?.downloadedPrefixSize} " +
                        "done=${local?.isDownloadingCompleted} active=${local?.isDownloadingActive}",
                )

                if (localFile == null || !localFile.exists() || fileLen <= currentPos) {
                    if (emptyRetries < MAX_EMPTY_RETRIES && local?.isDownloadingActive == true) {
                        emptyRetries++
                        shouldSleep = true
                    } else {
                        Log.w(
                            TAG,
                            "file=$fileId stopping early: path='$localPath' exists=${localFile?.exists()} " +
                                "fileLen=$fileLen pos=$currentPos offset=${local?.downloadOffset} " +
                                "prefix=${local?.downloadedPrefixSize} active=${local?.isDownloadingActive}",
                        )
                        shouldBreak = true
                    }
                    return@synchronized
                }

                emptyRetries = 0
                val maxReadable =
                    if (local.isDownloadingCompleted) {
                        fileLen
                    } else if (local.downloadedPrefixSize > 0L && currentPos == local.downloadOffset) {
                        minOf(fileLen, local.downloadOffset + local.downloadedPrefixSize)
                    } else {
                        // Sparse temp file: only read the requested slice we just asked TDLib to sync.
                        minOf(fileLen, currentPos + chunkSize)
                    }
                val readableEnd = minOf(effectiveRange.end, maxReadable - 1L)
                if (readableEnd < currentPos) {
                    Log.w(TAG, "file=$fileId readableEnd=$readableEnd < currentPos=$currentPos")
                    shouldBreak = true
                    return@synchronized
                }
                RandomAccessFile(localFile, "r").use { raf ->
                    raf.seek(currentPos)
                    var pos = currentPos
                    while (pos <= readableEnd && running.get()) {
                        val toRead = minOf(readableEnd - pos + 1L, buffer.size.toLong()).toInt()
                        val read = raf.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        pos += read
                        bytesReadTotal += read
                    }
                }
            }
            if (shouldBreak) break
            if (shouldSleep) {
                Thread.sleep(EMPTY_RETRY_DELAY_MS)
                continue
            }
            out.flush()
            if (bytesReadTotal <= 0L) break
            currentPos += bytesReadTotal
            totalSent += bytesReadTotal
        }
        Log.i(TAG, "file=$fileId finished streaming totalSent=$totalSent range=${effectiveRange.start}-${effectiveRange.end}")
    }

    private fun parseQueryParam(
        query: String,
        key: String,
    ): String? {
        if (query.isBlank()) return null
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0 && pair.substring(0, eq) == key) {
                return runCatching {
                    URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                }.getOrNull()
            }
        }
        return null
    }

    private fun mediaFileTypes(): Array<TdApi.FileType> =
        arrayOf(
            TdApi.FileTypeVideo(),
            TdApi.FileTypeVideoNote(),
            TdApi.FileTypeAnimation(),
            TdApi.FileTypeDocument(),
        )

    companion object {
        val shared: TdLibStreamServer by lazy { TdLibStreamServer() }
    }
}
