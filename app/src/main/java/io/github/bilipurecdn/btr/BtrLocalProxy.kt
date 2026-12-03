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
import java.net.URLEncoder
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lazily started loopback HTTP/1.1 range-accelerating proxy.
 *
 * Low-power & anti-403 guarantees:
 * - Never started unless `btrEnabled == true`.
 * - Core threads time out after 15 seconds of inactivity (`allowCoreThreadTimeOut(true)`).
 * - Uses native `HttpURLConnection` (HTTP/1.1 keep-alive) with zero OkHttp/Netty overhead.
 * - Never injects a forged web `Referer` header; passes through only the player's own User-Agent.
 * - Immediately cancels in-flight range fetches when the player seeks or closes the socket.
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
            client.soTimeout = 15_000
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

            val targetEncoded = path.substringAfter("?u=", "")
            if (targetEncoded.isEmpty()) {
                writeSimpleError(client, 400, "Bad Request")
                return
            }
            val donorUrl = URLDecoder.decode(targetEncoded, StandardCharsets.UTF_8.name())
            val config = configSupplier()
            val effectiveUa = userAgent?.takeIf { it.isNotBlank() } ?: BtrCore.FALLBACK_USER_AGENT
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

    private fun serveSingleRange(
        client: Socket,
        stream: BtrCore.StreamState,
        rangeHeader: String?,
        userAgent: String
    ) {
        val out = BufferedOutputStream(client.getOutputStream(), 32 * 1024)
        var attempts = 0
        val maxAttempts = (stream.candidateHosts.size).coerceAtMost(4).coerceAtLeast(1)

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
            // Player seeked/closed or upstream failed: cancel every remaining chunk immediately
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
