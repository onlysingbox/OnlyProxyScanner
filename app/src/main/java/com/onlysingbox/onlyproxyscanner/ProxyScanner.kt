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
        selected.drop(startIndex.coerceIn(0,selected.size)).chunked(12).forEachIndexed{batchIndex,batch->
            currentCoroutineContext().ensureActive()
            val results=batch.map{src->async(Dispatchers.IO){
                val sourceContext=currentCoroutineContext()
                val found=linkedMapOf<String,ProxyItem>()
                var conn:HttpURLConnection?=null
                try{
                    conn=URL(src.url).openConnection() as HttpURLConnection
                    conn.connectTimeout=4500;conn.readTimeout=4500
                    conn.setRequestProperty("User-Agent","OnlyProxyScanner/1.0")
                    BufferedReader(InputStreamReader(conn.inputStream,Charsets.UTF_8)).useLines{lines->
                        lines.take(180).forEach{line->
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
            val rawAuthority=(if(scheme!=null)line.substringAfter("://") else line).substringBefore("/").substringBefore("?")
            val userInfo=rawAuthority.substringBeforeLast("@", "").takeIf{"@" in rawAuthority}
            val auth=rawAuthority.substringAfterLast("@")
            val username=userInfo?.substringBefore(":", "")?.takeIf{it.isNotEmpty()}
            val password=userInfo?.substringAfter(":", "")?.takeIf{it.isNotEmpty()}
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
            out["$protocol:$host:$port"]=ProxyItem(host,port,protocol,source="ورود دستی",username=username,password=password)
        }
        return out.values.toList()
    }
    data class TestResult(val latencyMs:Long?,val downloadMbps:Double?,val uploadMbps:Double?,val error:String?=null,val internationalPassed:Int=0)

    suspend fun testAll(items:List<ProxyItem>,onProgress:(Int,Int)->Unit,onResult:(ProxyItem)->Unit):List<ProxyItem> = withContext(Dispatchers.IO){
        stopRequested = false
        val result=java.util.Collections.synchronizedList(mutableListOf<ProxyItem>())
        var done=0
        coroutineScope {
            items.chunked(16).forEach { batch ->
                currentCoroutineContext().ensureActive()
                batch.map { item -> async(Dispatchers.IO) {
                    val checked = try { test(item) } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { TestResult(null,null,null,e.message ?: "خطای اتصال") }
                    currentCoroutineContext().ensureActive()
                    val status=when(checked.internationalPassed){2->"سایت تلگرام پاسخ داد";1->"سایت تلگرام ناموفق";else->"غیرفعال"}
                    val updated=item.copy(latency=checked.latencyMs,downloadMbps=null,uploadMbps=null,testError=checked.error,status=status)
                    result.add(updated)
                    val n=synchronized(result){++done}
                    withContext(Dispatchers.Main){onResult(updated);onProgress(n,items.size)}
                }}.awaitAll()
            }
        }
        result.toList()
    }

    // Fast practical check: proxy tunnel + TLS + a real response from an international site.
    private const val CONNECT_TIMEOUT=2500
    private const val READ_TIMEOUT=3000
    private val activeSockets = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
    @Volatile private var stopRequested = false

    fun cancelActiveTests() {
        stopRequested = true
        activeSockets.toList().forEach { try { it.close() } catch (_:Exception) {} }
        activeSockets.clear()
    }

    private fun test(p:ProxyItem):TestResult {
        // URL reachability check through a proxy tunnel; this does not emulate the Telegram app or Xray core.
        // Telegram is the decisive check; generic international URLs are diagnostic fallback.
        val targets=listOf(
            Triple("web.telegram.org","/","telegram"),
            Triple("telegram.org","/","telegram"),
            Triple("www.google.com","/generate_204","internet"),
            Triple("www.cloudflare.com","/cdn-cgi/trace","internet")
        )
        val errors=mutableListOf<String>()
        var telegramSiteLatency:Long?=null
        var genericLatency:Long?=null
        for ((host,path,kind) in targets) {
            if (stopRequested) throw CancellationException("اسکن متوقف شد")
            val started=System.nanoTime()
            try {
                val tunnel=openTlsTunnel(p,host)
                try {
                    tunnel.soTimeout=READ_TIMEOUT
                    val out=tunnel.getOutputStream()
                    val input=BufferedInputStream(tunnel.getInputStream())
                    val request="GET $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: OnlyProxyScanner/2.1\r\nAccept: */*\r\nConnection: close\r\n\r\n"
                    out.write(request.toByteArray(Charsets.US_ASCII))
                    out.flush()
                    val status=parseStatus(readHttpLine(input))
                    readHeaders(input)
                    val latency=((System.nanoTime()-started)/1_000_000).coerceAtLeast(1)
                    if(status in 200..399) {
                        if(kind=="telegram" && telegramSiteLatency==null) telegramSiteLatency=latency
                        if(kind=="internet" && genericLatency==null) genericLatency=latency
                    } else errors.add("$host پاسخ HTTP $status")
                } finally { try{tunnel.close()}catch(_:Exception){}; activeSockets.remove(tunnel) }
            } catch(e:CancellationException) {
                throw e
            } catch(e:Exception) {
                if (stopRequested) throw CancellationException("اسکن متوقف شد")
                errors.add("$host: ${e.message ?: "عدم دسترسی"}")
            }
        }
        if(telegramSiteLatency!=null) {
            return TestResult(telegramSiteLatency,null,null,"سایت تلگرام پاسخ HTTP معتبر داد؛ اتصال اپ تلگرام با این تست تأیید نمی‌شود.",2)
        }
        if(genericLatency!=null) {
            return TestResult(genericLatency,null,null,"اینترنت خارجی وصل است؛ سایت تلگرام پاسخ نداد و اپ تلگرام آزمایش نشده است.",1)
        }
        return TestResult(null,null,null,errors.joinToString(" | ").ifBlank{"اتصال به سایت‌های آزمایش برقرار نشد"},0)
    }

    private fun parseStatus(line:String):Int =
        Regex("HTTP/1\\.[01] ([0-9]{3})(?: .*)?").matchEntire(line)?.groupValues?.get(1)?.toIntOrNull()
            ?: throw IOException("پاسخ HTTP نامعتبر: $line")

    private fun socket(host:String,port:Int)=Socket().apply {
        activeSockets.removeIf { it.isClosed }
        activeSockets.add(this)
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
        activeSockets.add(tls)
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
            val authHeader=if(!p.username.isNullOrEmpty()) "Proxy-Authorization: Basic "+java.util.Base64.getEncoder().encodeToString("${p.username}:${p.password.orEmpty()}".toByteArray(Charsets.UTF_8))+"\r\n" else ""
            val request="CONNECT $target:443 HTTP/1.1\r\nHost: $target:443\r\n${authHeader}Proxy-Connection: keep-alive\r\n\r\n"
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
                    out.writeByte(4);out.writeByte(1);out.writeShort(443);out.write(ipv4.address);out.write((p.username?: "").toByteArray(Charsets.ISO_8859_1));out.writeByte(0);out.flush()
                    val reply=ByteArray(8);input.readFully(reply)
                    if((reply[1].toInt() and 255)!=90)throw IOException("SOCKS4 مقصد را رد کرد")
                    connected
                }
                "SOCKS5" -> {
                    val input=DataInputStream(connected.getInputStream());val out=DataOutputStream(connected.getOutputStream())
                    val hasAuth=!p.username.isNullOrEmpty()
                    out.write(if(hasAuth) byteArrayOf(5,2,0,2) else byteArrayOf(5,1,0));out.flush()
                    val greeting=ByteArray(2);input.readFully(greeting)
                    if(greeting[0].toInt()!=5)throw IOException("پاسخ SOCKS5 نامعتبر")
                    when(greeting[1].toInt() and 255){
                        0 -> Unit
                        2 -> {
                            val user=p.username?.toByteArray(Charsets.UTF_8)?:throw IOException("پروکسی SOCKS5 نام کاربری می‌خواهد")
                            val pass=p.password.orEmpty().toByteArray(Charsets.UTF_8)
                            if(user.size>255||pass.size>255)throw IOException("طول نام کاربری یا رمز SOCKS5 بیش از حد مجاز است")
                            out.writeByte(1);out.writeByte(user.size);out.write(user);out.writeByte(pass.size);out.write(pass);out.flush()
                            val authReply=ByteArray(2);input.readFully(authReply)
                            if(authReply[1].toInt()!=0)throw IOException("احراز هویت SOCKS5 ناموفق")
                        }
                        255 -> throw IOException("پروکسی SOCKS5 روش احراز هویت مشترک ندارد")
                        else -> throw IOException("روش احراز هویت SOCKS5 پشتیبانی نمی‌شود")
                    }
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
