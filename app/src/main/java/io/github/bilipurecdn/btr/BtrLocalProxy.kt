package io.github.bilipurecdn.btr

import io.github.bilipurecdn.core.BtrCore
import io.github.bilipurecdn.core.RouteEngine
import io.github.bilipurecdn.core.ShieldConfig
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lazily started loopback HTTP/1.1 proxy supporting:
 * 1. Low-power VOD range acceleration (`/btr?u=...`).
 * 2. Zero-disconnect live FLV pre-first-byte multi-line failover (`/live?u=...&orig=...`).
 *
 * Anti-disconnect guarantees for live FLV streams:
 * - Pre-first-byte failover ONLY: upstream candidates are probed until HTTP 200 AND >= 1 byte
 *   of FLV payload arrives (3.5s first-byte timeout).
 * - Once the first chunk is received, `HTTP/1.1 200 OK` headers are written ONCE and the proxy
 *   locks onto that upstream socket with a 30s read timeout (`LIVE_READ_TIMEOUT_MS`), never
 *   injecting duplicate HTTP 200 headers or switching hosts mid-stream.
 * - If all candidates fail before first byte, returns clean HTTP 502 so IjkMediaPlayer falls
 *   back to its native backup URL without hanging.
 */
class BtrLocalProxy(
    private val btrCore: BtrCore,
    private val configSupplier: () -> ShieldConfig
) {
    private val started = AtomicBoolean(false)
    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    var listenPort: Int = -1
        private set

    private val streamStates = ConcurrentHashMap<String, BtrCore.StreamState>()

    private val workerPool: ThreadPoolExecutor by lazy {
        ThreadPoolExecutor(
            4,
            12,
            15L,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(64)
        ).apply {
            allowCoreThreadTimeOut(true)
        }
    }

    fun ensureStarted(): Int {
        if (started.get() && listenPort > 0) return listenPort
        synchronized(this) {
            if (started.get() && listenPort > 0) return listenPort
            val ss = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            listenPort = ss.localPort
            started.set(true)
            Thread({ acceptLoop(ss) }, "BtrProxyAccept").apply {
                isDaemon = true
                start()
            }
            return listenPort
        }
    }

    fun buildProxyUrl(donorUrl: String): String? {
        val port = try {
            ensureStarted()
        } catch (_: Throwable) {
            return null
        }
        val encoded = URLEncoder.encode(donorUrl, StandardCharsets.UTF_8.name())
        return "http://127.0.0.1:$port/btr?u=$encoded"
    }

    fun buildLiveProxyUrl(routedUrl: String, originalUrl: String): String? {
        val port = try {
            ensureStarted()
        } catch (_: Throwable) {
            return null
        }
        val encRouted = URLEncoder.encode(routedUrl, StandardCharsets.UTF_8.name())
        val encOrig = URLEncoder.encode(originalUrl, StandardCharsets.UTF_8.name())
        return "http://127.0.0.1:$port/live?u=$encRouted&orig=$encOrig"
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (started.get() && !ss.isClosed) {
            val client = try {
                ss.accept()
            } catch (_: Throwable) {
                break
            }
            workerPool.execute { handleClient(client) }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val path = parts[1]

            var rangeHeader: String? = null
            var userAgent: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    when (key) {
                        "range" -> rangeHeader = value
                        "user-agent" -> userAgent = value
                    }
                }
            }

            val config = configSupplier()
            val effectiveUa = userAgent?.takeIf { it.isNotBlank() } ?: BtrCore.FALLBACK_USER_AGENT

            if (path.startsWith("/live?")) {
                client.soTimeout = BtrCore.LIVE_READ_TIMEOUT_MS
                handleLiveRequest(client, path, config, effectiveUa)
                return
            }

            client.soTimeout = 15_000
            val targetEncoded = extractQueryParam(path, "u")
            if (targetEncoded.isNullOrEmpty()) {
                writeSimpleError(client, 400, "Bad Request")
                return
            }
            val donorUrl = URLDecoder.decode(targetEncoded, StandardCharsets.UTF_8.name())
            val stream = streamStates.computeIfAbsent(donorUrl) { btrCore.createStreamState(it, config) }

            val rangeBounds = parseByteRange(rangeHeader)
            val chunkBytes = config.btrChunkSizeKb.coerceIn(128, 2048) * 1024L
            val concurrency = btrCore.effectiveConcurrency(config)

            if (rangeBounds != null && concurrency > 1 && (rangeBounds.second - rangeBounds.first + 1) > chunkBytes * 2) {
                serveConcurrentRange(client, stream, rangeBounds.first, rangeBounds.second, chunkBytes, concurrency, effectiveUa)
            } else {
                serveSingleRange(client, stream, rangeHeader, effectiveUa)
            }
        }
    }

    private fun handleLiveRequest(
        client: Socket,
        path: String,
        config: ShieldConfig,
        userAgent: String
    ) {
        val encRouted = extractQueryParam(path, "u")
        if (encRouted.isNullOrEmpty()) {
            writeSimpleError(client, 400, "Bad Request")
            return
        }
        val routedUrl = URLDecoder.decode(encRouted, StandardCharsets.UTF_8.name())
        val encOrig = extractQueryParam(path, "orig")
        val originalUrl = if (!encOrig.isNullOrEmpty()) {
            URLDecoder.decode(encOrig, StandardCharsets.UTF_8.name())
        } else {
            routedUrl
        }

        val candidates = btrCore.buildLiveCandidateUrls(routedUrl, originalUrl, config)
        val out = BufferedOutputStream(client.getOutputStream(), 32 * 1024)

        for (candidateUrl in candidates) {
            var conn: HttpURLConnection? = null
            var handoffToStream = false
            try {
                val activeConn = (URL(candidateUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3_500
                    readTimeout = BtrCore.LIVE_READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Connection", "keep-alive")
                }
                conn = activeConn

                // Enforce tight 3.5s TTFB + first-byte check BEFORE writing HTTP 200 to player
                val probeBuf = ByteArray(16 * 1024)
                val firstReadFuture = workerPool.submit<Pair<Int, BufferedInputStream>?> {
                    val code = activeConn.responseCode
                    if (code !in 200..299) return@submit null
                    val bis = BufferedInputStream(activeConn.inputStream, 32 * 1024)
                    val n = bis.read(probeBuf)
                    if (n <= 0) return@submit null
                    n to bis
                }

                val firstResult = try {
                    firstReadFuture.get(BtrCore.LIVE_FIRST_BYTE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                } catch (_: Throwable) {
                    firstReadFuture.cancel(true)
                    activeConn.disconnect()
                    null
                } ?: continue

                val (firstBytesCount, bis) = firstResult
                // First byte arrived cleanly: write HTTP 200 headers ONCE and lock this stream
                handoffToStream = true
                val sb = StringBuilder()
                sb.append("HTTP/1.1 200 OK\r\n")
                sb.append("Content-Type: ").append(activeConn.contentType ?: "video/x-flv").append("\r\n")
                sb.append("Connection: close\r\n\r\n")
                out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
                out.write(probeBuf, 0, firstBytesCount)
                out.flush()

                val streamBuf = ByteArray(32 * 1024)
                bis.use { input ->
                    while (true) {
                        val read = input.read(streamBuf)
                        if (read < 0) break
                        out.write(streamBuf, 0, read)
                    }
                }
                out.flush()
                return
            } catch (_: Throwable) {
                if (handoffToStream) {
                    // Player already received 200 OK + FLV bytes: stop cleanly without rewriting headers
                    return
                }
            } finally {
                conn?.disconnect()
            }
        }

        // All live candidates failed before first byte: return clean 502 for native player fallback
        writeSimpleError(client, 502, "Bad Gateway")
    }

    private fun serveSingleRange(
        client: Socket,
        stream: BtrCore.StreamState,
        rangeHeader: String?,
        userAgent: String
    ) {
        val out = BufferedOutputStream(client.getOutputStream(), 32 * 1024)
        var attempts = 0
        val maxAttempts = stream.candidateHosts.size.coerceAtMost(4).coerceAtLeast(1)

        while (attempts < maxAttempts) {
            attempts++
            val host = stream.nextHealthyHost() ?: break
            val urlStr = RouteEngine.replaceHostPreservingRawQuery(stream.donorUrl, host)
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Connection", "keep-alive")
                    if (rangeHeader != null) setRequestProperty("Range", rangeHeader)
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    val statusText = if (code == 206) "Partial Content" else "OK"
                    val sb = StringBuilder()
                    sb.append("HTTP/1.1 ").append(code).append(' ').append(statusText).append("\r\n")
                    conn.contentType?.let { sb.append("Content-Type: ").append(it).append("\r\n") }
                    conn.getHeaderField("Content-Length")?.let { sb.append("Content-Length: ").append(it).append("\r\n") }
                    conn.getHeaderField("Content-Range")?.let { sb.append("Content-Range: ").append(it).append("\r\n") }
                    sb.append("Accept-Ranges: bytes\r\nConnection: close\r\n\r\n")
                    out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
                    BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read < 0) break
                            out.write(buf, 0, read)
                        }
                    }
                    out.flush()
                    return
                } else {
                    btrCore.reportHostStatus(stream, host, code)
                }
            } catch (_: Throwable) {
                btrCore.reportHostStatus(stream, host, 502)
            } finally {
                conn?.disconnect()
            }
        }
        writeSimpleError(client, 502, "Bad Gateway")
    }

    private fun serveConcurrentRange(
        client: Socket,
        stream: BtrCore.StreamState,
        start: Long,
        end: Long,
        chunkBytes: Long,
        concurrency: Int,
        userAgent: String
    ) {
        val totalLength = end - start + 1
        val out = BufferedOutputStream(client.getOutputStream(), 64 * 1024)
        val futures = ArrayList<Future<ByteArray?>>()
        var cursor = start
        val inFlight = ArrayDeque<Future<ByteArray?>>()

        try {
            val header = buildString {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Type: application/octet-stream\r\n")
                append("Content-Length: ").append(totalLength).append("\r\n")
                append("Content-Range: bytes ").append(start).append('-').append(end).append("/*\r\n")
                append("Accept-Ranges: bytes\r\nConnection: close\r\n\r\n")
            }
            out.write(header.toByteArray(StandardCharsets.US_ASCII))
            out.flush()

            while (cursor <= end || inFlight.isNotEmpty()) {
                while (cursor <= end && inFlight.size < concurrency) {
                    val segStart = cursor
                    val segEnd = minOf(cursor + chunkBytes - 1, end)
                    cursor = segEnd + 1
                    val f = workerPool.submit<ByteArray?> {
                        fetchChunkWithRetry(stream, segStart, segEnd, userAgent)
                    }
                    inFlight.addLast(f)
                    futures.add(f)
                }
                val next = inFlight.removeFirst()
                val data = next.get() ?: throw IllegalStateException("Chunk fetch failed")
                out.write(data)
            }
            out.flush()
        } catch (_: Throwable) {
            for (f in futures) {
                if (!f.isDone) f.cancel(true)
            }
        }
    }

    private fun fetchChunkWithRetry(
        stream: BtrCore.StreamState,
        start: Long,
        end: Long,
        userAgent: String
    ): ByteArray? {
        val maxAttempts = stream.candidateHosts.size.coerceIn(1, 4)
        repeat(maxAttempts) {
            if (Thread.currentThread().isInterrupted) return null
            val host = stream.nextHealthyHost() ?: return null
            val urlStr = RouteEngine.replaceHostPreservingRawQuery(stream.donorUrl, host)
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 12_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Range", "bytes=$start-$end")
                    setRequestProperty("Connection", "keep-alive")
                }
                val code = conn.responseCode
                if (code == 206 || code == 200) {
                    return conn.inputStream.use { it.readBytes() }
                } else {
                    btrCore.reportHostStatus(stream, host, code)
                }
            } catch (_: Throwable) {
                btrCore.reportHostStatus(stream, host, 502)
            } finally {
                conn?.disconnect()
            }
        }
        return null
    }

    private fun extractQueryParam(path: String, key: String): String? {
        val qIdx = path.indexOf('?')
        if (qIdx < 0) return null
        val query = path.substring(qIdx + 1)
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0 && pair.substring(0, eq) == key) {
                return pair.substring(eq + 1)
            }
        }
        return null
    }

    private fun parseByteRange(header: String?): Pair<Long, Long>? {
        if (header.isNullOrBlank() || !header.startsWith("bytes=")) return null
        val spec = header.removePrefix("bytes=").substringBefore(',').trim()
        val parts = spec.split('-')
        if (parts.size != 2) return null
        val start = parts[0].toLongOrNull() ?: return null
        val end = parts[1].toLongOrNull() ?: return null
        return if (start >= 0 && end >= start) start to end else null
    }

    private fun writeSimpleError(client: Socket, code: Int, message: String) {
        try {
            val resp = "HTTP/1.1 $code $message\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            client.getOutputStream().write(resp.toByteArray(StandardCharsets.US_ASCII))
            client.getOutputStream().flush()
        } catch (_: Throwable) {
        }
    }
}
