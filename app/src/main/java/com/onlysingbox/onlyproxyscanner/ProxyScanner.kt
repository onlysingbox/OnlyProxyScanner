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
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

private data class ProxySource(val url: String, val protocol: String)

object ProxyScanner {
    // Public proxy feeds hosted on GitHub. BlockaNet does not publish a documented
    // raw-list/API endpoint; do not scrape or reverse-engineer its proprietary app.
    private val sources = listOf(
        ProxySource("https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/http.txt", "HTTP"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-http.txt", "HTTP"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/http/data.txt", "HTTP"),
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
                        val candidate = raw.trim().substringAfter("://", raw.trim()).substringBefore("/")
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
                // A failed feed must not prevent the remaining GitHub feeds from loading.
            } finally {
                connection?.disconnect()
            }
        }
        output.take(600).map { ProxyItem(it.first, it.second, it.third) }
    }

    suspend fun testAll(items: List<ProxyItem>, progress: (Int, Int) -> Unit): List<ProxyItem> =
        withContext(Dispatchers.IO) {
            val results = java.util.Collections.synchronizedList(mutableListOf<ProxyItem>())
            val completed = AtomicInteger(0)
            coroutineScope {
                items.chunked(30).forEach { batch ->
                    currentCoroutineContext().ensureActive()
                    batch.map { item ->
                        async(Dispatchers.IO) {
                            val latency = testConnect(item.host, item.port, item.protocol)
                            currentCoroutineContext().ensureActive()
                            results.add(item.copy(latency = latency, status = if (latency == null) "بدون پاسخ" else "فعال"))
                            val done = completed.incrementAndGet()
                            withContext(Dispatchers.Main) { progress(done, items.size) }
                        }
                    }.awaitAll()
                }
            }
            results.toList()
        }

    private fun testConnect(host: String, port: Int, protocol: String): Long? = try {
        val start = System.nanoTime()
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), 3500)
        raw.soTimeout = 3500
        val transport: Socket = if (protocol == "HTTPS") {
            ((SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, host, port, true) as SSLSocket).apply {
                soTimeout = 3500
                startHandshake()
            }
        } else raw
        transport.use { socket ->
            val request = "CONNECT example.com:443 HTTP/1.1\r\nHost: example.com:443\r\nProxy-Connection: close\r\n\r\n"
            socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
            val status = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII)).readLine()
                ?: return null
            if (!status.contains(" 200 ")) return null
        }
        (System.nanoTime() - start) / 1_000_000
    } catch (_: Exception) { null }
}
