package com.onlysingbox.onlyproxyscanner

import kotlinx.coroutines.*
import java.io.*
import java.net.*
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

private data class ProxySource(val url:String,val protocol:String)
object ProxyScanner {
    private val sources=listOf(
        // HTTP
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

        // HTTPS-capable HTTP CONNECT proxies
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-https.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/roosterkid/openproxylist/main/HTTPS_RAW.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/https/data.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/MADEVAL/free-proxy-list/main/https.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/proxio-io/proxy-list/main/https.txt","HTTPS"),
        ProxySource("https://cdn.jsdelivr.net/gh/proxyscrape/free-proxy-list@main/proxies/protocols/https/data.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/Dahono-com/free-proxy-list/main/proxies/https.txt","HTTPS"),

        // SOCKS4
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/socks4/data.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/MADEVAL/free-proxy-list/main/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/proxio-io/proxy-list/main/socks4.txt","SOCKS4"),
        ProxySource("https://cdn.jsdelivr.net/gh/proxyscrape/free-proxy-list@main/proxies/protocols/socks4/data.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/Dahono-com/free-proxy-list/main/proxies/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/FusionProxies/free-proxy-list/main/proxies/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/maximilianfeix/free-proxy-list/main/socks4.txt","SOCKS4"),

        // SOCKS5
        ProxySource("https://raw.githubusercontent.com/proxifly/free-proxy-list/main/proxies/protocols/socks5/data.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/jetkai/proxy-list/main/online-proxies/txt/proxies-socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/MADEVAL/free-proxy-list/main/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/proxio-io/proxy-list/main/socks5.txt","SOCKS5"),
        ProxySource("https://cdn.jsdelivr.net/gh/proxyscrape/free-proxy-list@main/proxies/protocols/socks5/data.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/Dahono-com/free-proxy-list/main/proxies/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/FusionProxies/free-proxy-list/main/proxies/socks5.txt","SOCKS5"),
        ProxySource("https://raw.githubusercontent.com/maximilianfeix/free-proxy-list/main/socks5.txt","SOCKS5"),

        // HProxy: live-checked protocol-specific lists
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/http.txt","HTTP"),
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/https.txt","HTTPS"),
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/socks4.txt","SOCKS4"),
        ProxySource("https://raw.githubusercontent.com/hproxy-com/free-proxy-list/main/socks5.txt","SOCKS5")
    )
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
    fun sourceCount(protocol:String="همه"):Int = sources.count{protocol=="همه"||it.protocol==protocol}

    suspend fun fetchProxies(protocol:String="همه"):List<ProxyItem> = withContext(Dispatchers.IO){
        val selected=sources.filter{protocol=="همه"||it.protocol==protocol}
        val out=linkedMapOf<String,ProxyItem>()
        selected.chunked(8).forEach { batch ->
            currentCoroutineContext().ensureActive()
            val results=batch.map { src ->
                async(Dispatchers.IO) {
                    val sourceContext=currentCoroutineContext()
                    val sourceItems=linkedMapOf<String,ProxyItem>()
                    var conn:HttpURLConnection?=null
                    try{
                        conn=URL(src.url).openConnection() as HttpURLConnection
                        conn.connectTimeout=7000
                        conn.readTimeout=7000
                        conn.setRequestProperty("User-Agent","OnlyProxyScanner/1.3")
                        BufferedReader(InputStreamReader(conn.inputStream,Charsets.UTF_8)).useLines { lines ->
                            lines.take(300).forEach { line ->
                                sourceContext.ensureActive()
                                val parsed=parseProxyText(line,src.protocol).firstOrNull()
                                if(parsed!=null){
                                    val item=parsed.copy(protocol=src.protocol,source="منابع عمومی")
                                    sourceItems["${item.protocol}:${item.host}:${item.port}"]=item
                                }
                            }
                        }
                    }catch(e:CancellationException){throw e}catch(_:Exception){}finally{conn?.disconnect()}
                    sourceItems.values.toList()
                }
            }.awaitAll()
            results.flatten().forEach { item ->
                out["${item.protocol}:${item.host}:${item.port}"]=item
            }
        }
        out.values.groupBy{it.protocol}.values.flatMap{it.take(2000)}
    }
    suspend fun testAll(items:List<ProxyItem>,onProgress:(Int,Int)->Unit,onResult:(ProxyItem)->Unit):List<ProxyItem> = withContext(Dispatchers.IO){
        val result=java.util.Collections.synchronizedList(mutableListOf<ProxyItem>());var done=0
        coroutineScope{
            items.chunked(24).forEach { batch ->
                currentCoroutineContext().ensureActive()
                batch.map { item -> async(Dispatchers.IO){
                    val ms=test(item);currentCoroutineContext().ensureActive()
                    val updated=item.copy(latency=ms,status=if(ms==null)"غیرفعال" else "فعال")
                    result.add(updated);val n= synchronized(result){++done}
                    withContext(Dispatchers.Main){onResult(updated);onProgress(n,items.size)}
                }}.awaitAll()
            }
        }
        result.toList()
    }
    private fun test(p:ProxyItem):Long?{
        val start=System.nanoTime()
        return try{
            val ok=when(p.protocol){
                "HTTP","HTTPS"->http(p.host,p.port,false)
                "SOCKS4"->socks4(p.host,p.port)
                "SOCKS5"->socks5(p.host,p.port)
                else->false
            }
            if(ok)(System.nanoTime()-start)/1_000_000 else null
        }catch(_:Exception){null}
    }
    private fun socket(host:String,port:Int)=Socket().apply{connect(InetSocketAddress(host,port),3500);soTimeout=3500}
    private fun http(host:String,port:Int,tls:Boolean):Boolean{
        val raw=socket(host,port)
        val s:Socket=if(tls)try{((SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw,host,port,true) as SSLSocket).apply{soTimeout=3500;startHandshake()}}catch(e:Exception){raw.close();throw e}else raw
        s.use{
            it.getOutputStream().write("CONNECT example.com:443 HTTP/1.1\r\nHost: example.com:443\r\nProxy-Connection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            it.getOutputStream().flush()
            return (BufferedReader(InputStreamReader(it.getInputStream(),Charsets.US_ASCII)).readLine()?:return false).contains(" 200 ")
        }
    }
    private fun socks4(host:String,port:Int):Boolean{
        socket(host,port).use{s->
            val out=DataOutputStream(s.getOutputStream());val input=DataInputStream(s.getInputStream())
            out.writeByte(4);out.writeByte(1);out.writeShort(443);out.write(InetAddress.getByName("1.1.1.1").address);out.writeByte(0);out.flush()
            val r=ByteArray(8);input.readFully(r);return (r[1].toInt() and 255)==90
        }
    }
    private fun socks5(host:String,port:Int):Boolean{
        socket(host,port).use{s->
            val input=DataInputStream(s.getInputStream());val out=DataOutputStream(s.getOutputStream())
            out.write(byteArrayOf(5,1,0));out.flush();val g=ByteArray(2);input.readFully(g)
            if(g[0].toInt()!=5||g[1].toInt()!=0)return false
            val d="example.com".toByteArray(Charsets.US_ASCII)
            out.writeByte(5);out.writeByte(1);out.writeByte(0);out.writeByte(3);out.writeByte(d.size);out.write(d);out.writeShort(443);out.flush()
            val h=ByteArray(4);input.readFully(h);if(h[0].toInt()!=5||h[1].toInt()!=0)return false
            when(h[3].toInt() and 255){1->input.skipBytes(4);3->input.skipBytes(input.readUnsignedByte());4->input.skipBytes(16);else->return false}
            input.skipBytes(2);return true
        }
    }
}
