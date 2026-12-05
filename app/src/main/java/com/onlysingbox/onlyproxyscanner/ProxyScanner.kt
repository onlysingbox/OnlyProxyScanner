package com.onlysingbox.onlyproxyscanner

import kotlinx.coroutines.*
import java.io.*
import java.net.*
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object ProxyScanner {
    private data class ProxySource(val url:String,val protocol:String)
    private val sources=listOf(
        ProxySource("https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/http/data.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/MADEVAL/free-proxy-list/main/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/proxio-io/proxy-list/main/http.txt","HTTP"),
        ProxySource("https://cdn.jsdelivr.net/gh/proxyscrape/free-proxy-list@main/proxies/protocols/http/data.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/Dahono-com/free-proxy-list/main/proxies/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/FusionProxies/free-proxy-list/main/proxies/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/maximilianfeix/free-proxy-list/main/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-https.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/roosterkid/openproxylist/main/HTTPS_RAW.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/https/data.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/MADEVAL/free-proxy-list/main/https.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/proxio-io/proxy-list/main/https.txt","HTTPS"),
        ProxySource("https://cdn.jsdelivr.net/gh/proxyscrape/free-proxy-list@main/proxies/protocols/https/data.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/Dahono-com/free-proxy-list/main/proxies/https.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/socks4/data.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/MADEVAL/free-proxy-list/main/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/proxio-io/proxy-list/main/socks4.txt","SOCKS4"),
        ProxySource("https://cdn.jsdelivr.net/gh/proxyscrape/free-proxy-list@main/proxies/protocols/socks4/data.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/Dahono-com/free-proxy-list/main/proxies/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/FusionProxies/free-proxy-list/main/proxies/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/maximilianfeix/free-proxy-list/main/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/socks5/data.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/MADEVAL/free-proxy-list/main/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/proxio-io/proxy-list/main/socks5.txt","SOCKS5"),
        ProxySource("https://cdn.jsdelivr.net/gh/proxyscrape/free-proxy-list@main/proxies/protocols/socks5/data.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/Dahono-com/free-proxy-list/main/proxies/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/FusionProxies/free-proxy-list/main/proxies/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/maximilianfeix/free-proxy-list/main/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/https.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/socks5.txt","SOCKS5")
    )
    fun sourceCount(protocol:String="همه"):Int=sources.count{protocol=="همه"||it.protocol==protocol}
    suspend fun fetchProxies(protocol:String="همه",startIndex:Int=0,onBatch:(Int,List<ProxyItem>)->Unit={_,_->}):List<ProxyItem> = withContext(Dispatchers.IO){
        val selected=sources.filter{protocol=="همه"||it.protocol==protocol}
        val out=linkedMapOf<String,ProxyItem>()
        selected.drop(startIndex.coerceIn(0,selected.size)).chunked(8).forEachIndexed{batchIndex,batch->
            currentCoroutineContext().ensureActive()
            val results=batch.map{src->async(Dispatchers.IO){
                val sourceContext=currentCoroutineContext()
                val found=linkedMapOf<String,ProxyItem>()
                var conn:HttpURLConnection?=null
                try{
                    conn=URL(src.url).openConnection() as HttpURLConnection
                    conn.connectTimeout=7000;conn.readTimeout=7000
                    conn.setRequestProperty("User-Agent","OnlyProxyScanner/1.0")
                    BufferedReader(InputStreamReader(conn.inputStream,Charsets.UTF_8)).useLines{lines->
                        lines.take(300).forEach{line->
                            sourceContext.ensureActive()
                            val item=parseProxyText(line,src.protocol).firstOrNull()
                            if(item!=null){
                                val normalized=item.copy(protocol=src.protocol,source="منابع عمومی")
                                found["${normalized.protocol}:${normalized.address}"]=normalized
                            }
                        }
                    }
                }catch(e:CancellationException){throw e}catch(_:Exception){}finally{conn?.disconnect()}
                found.values.toList()
            }}.awaitAll()
            val batchItems=results.flatten()
            batchItems.forEach{out["${it.protocol}:${it.address}"]=it}
            val nextOffset=(startIndex+((batchIndex+1)*8)).coerceAtMost(selected.size)
            withContext(Dispatchers.Main){onBatch(nextOffset,batchItems)}
        }
        out.values.groupBy{it.protocol}.values.flatMap{it.take(1500)}
    }
    fun parseProxyText(text:String,fallbackProtocol:String):List<ProxyItem>{
        val out=linkedMapOf<String,ProxyItem>()
        val fallback=fallbackProtocol.uppercase().takeIf{it in setOf("HTTP","HTTPS","SOCKS4","SOCKS5")}?:"HTTP"
        text.lineSequence().forEach { raw ->
            val line=raw.trim().substringBefore(" #")
            if(line.isBlank()||line.startsWith("#")||line.startsWith("//")) return@forEach
            val scheme=Regex("^([a-zA-Z0-9]+)://").find(line)?.groupValues?.get(1)?.lowercase()
            val protocol=when(scheme){"http"->"HTTP";"https"->"HTTPS";"socks4","socks4a"->"SOCKS4";"socks5","socks5h"->"SOCKS5";else->fallback}
            val auth=(if(scheme!=null)line.substringAfter("://") else line).substringBefore("/").substringBefore("?").substringAfterLast("@")
            val host:String; val portText:String
            if(auth.startsWith("[")){
                val end=auth.indexOf(']')
                if(end<2||auth.getOrNull(end+1)!=':')return@forEach
                host=auth.substring(1,end);portText=auth.substring(end+2)
            }else{
                val split=auth.lastIndexOf(':');if(split<1)return@forEach
                host=auth.substring(0,split);portText=auth.substring(split+1)
            }
            val port=portText.toIntOrNull()?:return@forEach
            if(port !in 1..65535||host.isBlank()||host.any{it.isWhitespace()})return@forEach
            out["$protocol:$host:$port"]=ProxyItem(host,port,protocol,source="ورود دستی")
        }
        return out.values.toList()
    }
    data class TestResult(val latencyMs:Long?,val downloadMbps:Double?,val uploadMbps:Double?,val error:String?=null,val internationalPassed:Int=0)
    private data class HttpResult(val status:Int,val headers:Map<String,String>,val bodyBytes:Long)

    suspend fun testAll(items:List<ProxyItem>,onProgress:(Int,Int)->Unit,onResult:(ProxyItem)->Unit):List<ProxyItem> = withContext(Dispatchers.IO){
        val result=java.util.Collections.synchronizedList(mutableListOf<ProxyItem>())
        var done=0
        coroutineScope {
            items.chunked(8).forEach { batch ->
                currentCoroutineContext().ensureActive()
                batch.map { item -> async(Dispatchers.IO) {
                    val checked=runCatching { test(item) }.getOrElse { TestResult(null,null,null,it.message ?: "خطای اتصال") }
                    currentCoroutineContext().ensureActive()
                    val status=when {
                        checked.latencyMs==null -> "غیرفعال"
                        checked.downloadMbps!=null && checked.uploadMbps!=null && checked.internationalPassed>=2 -> "فعال"
                        else -> "ناقص"
                    }
                    val updated=item.copy(latency=checked.latencyMs,downloadMbps=checked.downloadMbps,uploadMbps=checked.uploadMbps,testError=checked.error,status=status)
                    result.add(updated)
                    val n=synchronized(result){++done}
                    withContext(Dispatchers.Main){onResult(updated);onProgress(n,items.size)}
                }}.awaitAll()
            }
        }
        result.toList()
    }

    private const val TEST_HOST="httpbin.org"
    private const val TEST_PORT=443
    private const val DOWNLOAD_BYTES=262144
    private const val UPLOAD_BYTES=131072
    private const val CONNECT_TIMEOUT=7000
    private const val READ_TIMEOUT=15000

    private fun test(p:ProxyItem):TestResult {
        var latency:Long?=null
        var download:Double?=null
        var upload:Double?=null
        val errors=mutableListOf<String>()

        try {
            val started=System.nanoTime()
            val tunnel=openTlsTunnel(p,TEST_HOST)
            try {
                tunnel.soTimeout=READ_TIMEOUT
                val out=tunnel.getOutputStream()
                val input=BufferedInputStream(tunnel.getInputStream())
                val request="GET /bytes/$DOWNLOAD_BYTES HTTP/1.1\r\nHost: $TEST_HOST\r\nUser-Agent: OnlyProxyScanner/1.1\r\nAccept: application/octet-stream\r\nConnection: close\r\n\r\n"
                out.write(request.toByteArray(Charsets.US_ASCII));out.flush()
                val statusLine=readHttpLine(input)
                latency=((System.nanoTime()-started)/1_000_000).coerceAtLeast(1)
                val status=parseStatus(statusLine)
                val headers=readHeaders(input)
                if(status!=200)throw IOException("دانلود: HTTP $status")
                val expected=headers["content-length"]?.toLongOrNull()
                val transferStart=System.nanoTime()
                var received=0L
                val buffer=ByteArray(8192)
                while(true){
                    val n=input.read(buffer)
                    if(n<0)break
                    received+=n
                    if(received>DOWNLOAD_BYTES+65536L)break
                }
                val elapsed=((System.nanoTime()-transferStart)/1_000_000_000.0).coerceAtLeast(0.001)
                val actual=expected ?: received
                if(actual<DOWNLOAD_BYTES || received<DOWNLOAD_BYTES)throw IOException("دریافت ناقص: $received بایت")
                download=(actual*8.0/elapsed)/1_000_000.0
                if(download!!<=0.0)throw IOException("سرعت دانلود قابل محاسبه نیست")
            } finally { try{tunnel.close()}catch(_:Exception){} }
        } catch(e:Exception) {
            errors.add(e.message ?: "تست دانلود ناموفق")
        }

        try {
            val uploadTunnel=openTlsTunnel(p,TEST_HOST)
            try {
                uploadTunnel.soTimeout=READ_TIMEOUT
                val out=uploadTunnel.getOutputStream()
                val input=BufferedInputStream(uploadTunnel.getInputStream())
                val body=ByteArray(UPLOAD_BYTES)
                java.security.SecureRandom().nextBytes(body)
                val request="POST /post HTTP/1.1\r\nHost: $TEST_HOST\r\nUser-Agent: OnlyProxyScanner/1.1\r\nContent-Type: application/octet-stream\r\nContent-Length: $UPLOAD_BYTES\r\nConnection: close\r\n\r\n"
                val uploadStarted=System.nanoTime()
                out.write(request.toByteArray(Charsets.US_ASCII));out.write(body);out.flush()
                val status=parseStatus(readHttpLine(input))
                if(status !in 200..299)throw IOException("آپلود: HTTP $status")
                readHeaders(input)
                val elapsed=((System.nanoTime()-uploadStarted)/1_000_000_000.0).coerceAtLeast(0.001)
                upload=(UPLOAD_BYTES*8.0/elapsed)/1_000_000.0
                if(upload!!<=0.0)throw IOException("سرعت آپلود قابل محاسبه نیست")
            } finally { try{uploadTunnel.close()}catch(_:Exception){} }
        } catch(e:Exception) {
            errors.add(e.message ?: "تست آپلود ناموفق")
        }

        // A speed-test endpoint alone does not prove wider international reachability.
        val targets=listOf(
            "www.google.com" to "/generate_204",
            "www.cloudflare.com" to "/cdn-cgi/trace",
            "github.com" to "/robots.txt",
            "www.wikipedia.org" to "/robots.txt"
        )
        val reachable=mutableListOf<String>()
        targets.forEach { (host,path) ->
            try {
                if(checkHttpsTarget(p,host,path)) reachable.add(host)
            } catch(e:Exception) {
                errors.add("$host: ${e.message ?: "عدم دسترسی"}")
            }
        }
        errors.add("دسترسی بین‌المللی: ${reachable.size}/${targets.size} مقصد (${reachable.joinToString(", ").ifBlank { "هیچ‌کدام" }})")
        return TestResult(latency,download,upload,errors.joinToString(" | "),reachable.size)
    }

    private fun checkHttpsTarget(p:ProxyItem,host:String,path:String):Boolean {
        val tunnel=openTlsTunnel(p,host)
        try {
            tunnel.soTimeout=READ_TIMEOUT
            val out=tunnel.getOutputStream()
            val input=BufferedInputStream(tunnel.getInputStream())
            val request="GET $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: OnlyProxyScanner/1.2\r\nAccept: */*\r\nConnection: close\r\n\r\n"
            out.write(request.toByteArray(Charsets.US_ASCII))
            out.flush()
            val status=parseStatus(readHttpLine(input))
            readHeaders(input)
            return status in 200..399
        } finally {
            try { tunnel.close() } catch(_:Exception) {}
        }
    }

    private fun parseStatus(line:String):Int =
        Regex("HTTP/1\\.[01] ([0-9]{3})(?: .*)?").matchEntire(line)?.groupValues?.get(1)?.toIntOrNull()
            ?: throw IOException("پاسخ HTTP نامعتبر: $line")

    private fun socket(host:String,port:Int)=Socket().apply {
        connect(InetSocketAddress(host,port),CONNECT_TIMEOUT);soTimeout=READ_TIMEOUT;tcpNoDelay=true
    }

    private fun readHttpLine(input:InputStream):String {
        val bytes=ByteArrayOutputStream()
        while(bytes.size()<8192){
            val b=input.read()
            if(b<0)break
            if(b==10)break
            if(b!=13)bytes.write(b)
        }
        if(bytes.size()>=8192)throw IOException("سرآیند HTTP بیش از حد طولانی است")
        return bytes.toString("US-ASCII")
    }

    private fun readHeaders(input:InputStream):Map<String,String>{
        val headers=linkedMapOf<String,String>()
        var total=0
        while(true){
            val line=readHttpLine(input);total+=line.length
            if(total>32768)throw IOException("سرآیند HTTP نامعتبر")
            if(line.isEmpty())break
            val colon=line.indexOf(':')
            if(colon>0)headers[line.substring(0,colon).trim().lowercase()]=line.substring(colon+1).trim()
        }
        return headers
    }

    private fun tlsSocket(raw:Socket,host:String,port:Int=443):SSLSocket {
        val tls=(SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw,host,port,true) as SSLSocket
        tls.soTimeout=READ_TIMEOUT
        tls.sslParameters=tls.sslParameters.apply { endpointIdentificationAlgorithm="HTTPS" }
        tls.startHandshake()
        return tls
    }

    private fun openHttpConnectTunnel(p:ProxyItem,target:String,proxyTls:Boolean):SSLSocket {
        var raw:Socket?=null
        var proxySocket:Socket?=null
        try {
            val connected=socket(p.host,p.port)
            raw=connected
            proxySocket=if(proxyTls) tlsSocket(connected,p.host,p.port) else connected
            val proxy=proxySocket ?: throw IOException("پروکسی سوکت ایجاد نشد")
            val out=proxy.getOutputStream()
            val input=proxy.getInputStream()
            val request="CONNECT $target:443 HTTP/1.1\\r\\nHost: $target:443\\r\\nProxy-Connection: keep-alive\\r\\n\\r\\n"
            out.write(request.toByteArray(Charsets.US_ASCII));out.flush()
            val status=parseStatus(readHttpLine(input))
            if(status!=200)throw IOException("پروکسی CONNECT ناموفق: $status")
            readHeaders(input)
            val tls=tlsSocket(proxy,target)
            proxySocket=null;raw=null
            return tls
        } catch(e:Exception) {
            try{proxySocket?.close()}catch(_:Exception){}
            try{raw?.close()}catch(_:Exception){}
            throw e
        }
    }

    private fun openTlsTunnel(p:ProxyItem,target:String):SSLSocket {
        if(p.protocol=="HTTP") return openHttpConnectTunnel(p,target,false)
        if(p.protocol=="HTTPS") {
            // Many public lists label ordinary HTTP CONNECT proxies as "HTTPS".
            // Try TLS-to-proxy first, then plain HTTP CONNECT on a fresh socket.
            var tlsModeError:Exception?=null
            try {
                return openHttpConnectTunnel(p,target,true)
            } catch(e:Exception) {
                tlsModeError=e
            }
            try {
                return openHttpConnectTunnel(p,target,false)
            } catch(plainError:Exception) {
                throw IOException("HTTPS proxy failed in TLS and HTTP CONNECT modes; TLS: ${tlsModeError?.message}; HTTP: ${plainError.message}",plainError)
            }
        }

        var raw:Socket?=null
        var proxySocket:Socket?=null
        try {
            val connected=socket(p.host,p.port)
            raw=connected
            proxySocket=when(p.protocol){
                "SOCKS4" -> {
                    val out=DataOutputStream(connected.getOutputStream());val input=DataInputStream(connected.getInputStream())
                    val ipv4=InetAddress.getAllByName(target).firstOrNull{it is Inet4Address} ?: throw IOException("DNS مقصد ناموفق")
                    out.writeByte(4);out.writeByte(1);out.writeShort(443);out.write(ipv4.address);out.writeByte(0);out.flush()
                    val reply=ByteArray(8);input.readFully(reply)
                    if((reply[1].toInt() and 255)!=90)throw IOException("SOCKS4 مقصد را رد کرد")
                    connected
                }
                "SOCKS5" -> {
                    val input=DataInputStream(connected.getInputStream());val out=DataOutputStream(connected.getOutputStream())
                    out.write(byteArrayOf(5,1,0));out.flush()
                    val greeting=ByteArray(2);input.readFully(greeting)
                    if(greeting[0].toInt()!=5 || greeting[1].toInt()!=0)throw IOException("SOCKS5 احراز اولیه ناموفق")
                    val domain=target.toByteArray(Charsets.US_ASCII)
                    out.writeByte(5);out.writeByte(1);out.writeByte(0);out.writeByte(3);out.writeByte(domain.size);out.write(domain);out.writeShort(443);out.flush()
                    val reply=ByteArray(4);input.readFully(reply)
                    if(reply[0].toInt()!=5 || reply[1].toInt()!=0)throw IOException("SOCKS5 مقصد را رد کرد: " + (reply[1].toInt() and 255))
                    when(reply[3].toInt() and 255){
                        1 -> {val b=ByteArray(4);input.readFully(b)}
                        3 -> {val b=ByteArray(input.readUnsignedByte());input.readFully(b)}
                        4 -> {val b=ByteArray(16);input.readFully(b)}
                        else -> throw IOException("پاسخ آدرس SOCKS5 نامعتبر")
                    }
                    val portBytes=ByteArray(2);input.readFully(portBytes)
                    connected
                }
                else -> throw IOException("پروتکل پشتیبانی نمی‌شود")
            }
            val proxy=proxySocket ?: throw IOException("پروکسی سوکت ایجاد نشد")
            val tls=tlsSocket(proxy,target)
            proxySocket=null;raw=null
            return tls
        } catch(e:Exception) {
            try{proxySocket?.close()}catch(_:Exception){}
            try{raw?.close()}catch(_:Exception){}
            throw e
        }
    }
}
