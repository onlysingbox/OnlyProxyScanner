packagecom.onlys ingbox.onlyproxyscanner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.io.BufferedReader
import java.io.InputStreamReader

object ProxyScanner {
    private val sources = listOf(
        "https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/http.txt",
        "https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/https.txt",
        "https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/all/data.txt"
    )

    suspend fun fetchProxies(): List<ProxyItem> = withContext(Dispatchers.IO) {
        val output = linkedSetOf<Pair<String, Int>>()
        sources.forEach { source ->
            runCatching {
                val connection = URL(source).openConnection()
                connection.connectTimeout = 8000
                connection.readTimeout = 10000
                connection.setRequestProperty("User-Agent", "OnlyProxyScanner/1.0")
                BufferedReader(InputStreamReader(connection.getInputStream())).useLines { lines ->
                    lines.forEach { raw ->
                        val candidate = raw.trim().substringAfter("://", raw.trim()).substringBefore("/")
                        val parts = candidate.split(":")
                        if (parts.size == 2) {
                            val host = parts[0].trim()
                            val port = parts[1].trim().toIntOrNull()
                            if (host.matches(Regex("^[a-zA-Z0-9.-]{3,253}$")) && port != null && port in 1..65535) {
                                output.add(host to port)
                            }
                        }
                    }
                }
            }
        }
        output.take(500).map { ProxyItem(it.first, it.second) }
    }

    suspend fun testAll(items: List<ProxyItem>, progress: (Int, Int) -> Unit): List<ProxyItem> =
        withContext(Dispatchers.IO) {
            val results = java.util.Collections.synchronizedList(mutableListOf<ProxyItem>())
            var completed = 0
            coroutineScope {
                items.chunked(30).forEach { batch ->
                    batch.map { item ->
                        async(Dispatchers.IO) {
                            val latency = testConnect(item.host, item.port)
                            results.add(item.copy(latency = latency, status = if (latency == null) "بدون پاسخ" else "فعال"))
                            val done = synchronized(results) { ++completed }
                            progress(done, items.size)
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
            val request = "CONNECT example.com:443 HTTP/1.1\\r\\nHost: example.com:443\\r\\nProxy-Connection: close\\r\\n\\r\\n"
            socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
            val status = reader.readLine() ?: return null
            if (!status.contains(" 200 ")) return null
        }
        (System.nanoTime() - start) / 1_000_000
    } catch (_: Exception) { null }
}
