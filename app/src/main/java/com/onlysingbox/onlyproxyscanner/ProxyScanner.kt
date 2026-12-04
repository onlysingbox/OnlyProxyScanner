package com.onlysingbox.onlyproxyscanner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicInteger

private data class ProxySource(val url: String, val protocol: String)

object ProxyScanner {
    // The HTTP/HTTPS labels describe the published list category. Both are tested
    // as plain HTTP proxy transports using CONNECT; HTTPS here means CONNECT support
    // for HTTPS destinations, not TLS wrapped transport to the proxy itself.
    private val sources = listOf(
        ProxySource("https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/http.txt", "HTTP"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-http.txt", "HTTP"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/http/data.txt", "HTTP"),
        ProxySource("https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/http.txt", "HTTP"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-https.txt", "HTTPS"),
        ProxySource("https://raw.githubusercontent.com/roosterkid/openproxylist/main/HTTPS_RAW.txt", "HTTPS"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/https/data.txt", "HTTPS")
    )

    suspend fun fetchProxies(): List<ProxyItem> = withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        val output = linkedSetOf<Triple<String, Int, String>>()
        sources.forEach { source ->
            context.ensureActive()
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(source.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "OnlyProxyScanner/1.1")
                }
                BufferedReader(InputStreamReader(connection.inputStream)).useLines { lines ->
                    lines.forEach { raw ->
                        context.ensureActive()
                        val line = raw.trim()
                        val candidate = line.substringAfter("://", line).substringBefore("/")
                        val parts = candidate.split(":")
                        if (parts.size == 2) {
                            val host = parts[0].trim()
                            val port = parts[1].trim().toIntOrNull()
                            if (host.matches(Regex("^[a-zA-Z0-9.-]{3,253}$")) &&
                                port != null && port in 1..65535) {
                                output.add(Triple(host, port, source.protocol))
                            }
                        }
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep loading the other feeds if one source is unavailable.
            } finally {
                connection?.disconnect()
            }
        }
        output.take(600).map { ProxyItem(it.first, it.second, it.third) }
    }

    suspend fun testAll(
        items: List<ProxyItem>,
        onProgress: (Int, Int) -> Unit,
        onResult: (ProxyItem) -> Unit
    ): List<ProxyItem> = withContext(Dispatchers.IO) {
        val results = java.util.Collections.synchronizedList(mutableListOf<ProxyItem>())
        val completed = AtomicInteger(0)
        coroutineScope {
            items.chunked(30).forEach { batch ->
                currentCoroutineContext().ensureActive()
                batch.map { item ->
                    async(Dispatchers.IO) {
                        val latency = testConnect(item.host, item.port)
                        currentCoroutineContext().ensureActive()
                        val result = item.copy(
                            latency = latency,
                            status = if (latency == null) "غیرفعال" else "فعال"
                        )
                        results.add(result)
                        val done = completed.incrementAndGet()
                        withContext(Dispatchers.Main) {
                            onResult(result)
                            onProgress(done, items.size)
                        }
                    }
                }.awaitAll()
            }
        }
        results.toList()
    }

    private fun testConnect(host: String, port: Int): Long? = try {
        val start = System.nanoTime()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 3500)
            socket.soTimeout = 3500
            val request = "CONNECT example.com:443 HTTP/1.1\r\nHost: example.com:443\r\nProxy-Connection: close\r\n\r\n"
            socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
            val status = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII)).readLine()
                ?: return null
            if (!status.contains(" 200 ")) return null
        }
        (System.nanoTime() - start) / 1_000_000
    } catch (_: Exception) {
        null
    }
}
