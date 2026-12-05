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
    private val internetTargets=listOf("www.cloudflare.com","example.com","www.google.com")
    private fun test(p:ProxyItem):Long?{
        for(target in internetTargets){
            val start=System.nanoTime()
            val ok=try{
                when(p.protocol){
                    "HTTP"->http(p.host,p.port,false,target)
                    "HTTPS"->http(p.host,p.port,true,target)
                    "SOCKS4"->socks4(p.host,p.port,target)
                    "SOCKS5"->socks5(p.host,p.port,target)
                    else->false
                }
            }catch(_:Exception){false}
            if(ok)return (System.nanoTime()-start)/1_000_000
        }
        return null
    }
    private const val TARGET_PORT=443
    private fun socket(host:String,port:Int)=Socket().apply{connect(InetSocketAddress(host,port),4500);soTimeout=6500}
    private fun readHttpLine(input:InputStream):String{
        val bytes=ByteArrayOutputStream()
        while(bytes.size()<8192){
            val b=input.read()
            if(b<0||b==10)break
            if(b!=13)bytes.write(b)
        }
        return bytes.toString("US-ASCII")
    }
    private fun tlsTunnel(raw:Socket,target:String):Boolean{
        var tls:SSLSocket?=null
        return try{
            tls=(SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(raw,target,TARGET_PORT,true) as SSLSocket
            tls.soTimeout=6500
            tls.startHandshake()
            val path=if(target=="www.cloudflare.com")"/cdn-cgi/trace" else "/"
            val request="GET $path HTTP/1.1\r\nHost: $target\r\nUser-Agent: OnlyProxyScanner/1.0\r\nAccept: */*\r\nConnection: close\r\n\r\n"
            tls.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
            tls.getOutputStream().flush()
            val input=BufferedInputStream(tls.getInputStream())
            val status=readHttpLine(input)
            val match=Regex("HTTP/1\\.[01] ([0-9]{3})(?: .*)?").matchEntire(status)?:return false
            val code=match.groupValues[1].toIntOrNull()?:return false
            if(code !in 200..399)return false
            var contentLength=-1L
            while(true){
                val line=readHttpLine(input)
                if(line.isEmpty())break
                if(line.length>8192)return false
                if(line.startsWith("Content-Length:",true))contentLength=line.substringAfter(":").trim().toLongOrNull()?:-1L
            }
            val hasBody=if(contentLength==0L)false else input.read()!=-1
            hasBody || code==204
        }catch(_:Exception){false}
        finally{try{tls?.close()}catch(_:Exception){};try{raw.close()}catch(_:Exception){}}
    }
    private fun http(host:String,port:Int,proxyTls:Boolean,target:String):Boolean{
        val raw=socket(host,port)
        try{
            val proxySocket:Socket=if(proxyTls){
                (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw,host,port,true).let{it as SSLSocket}
                    .apply{soTimeout=6500;startHandshake()}
            }else raw
            val request="CONNECT $target:$TARGET_PORT HTTP/1.1\r\nHost: $target:$TARGET_PORT\r\nProxy-Connection: keep-alive\r\n\r\n"
            proxySocket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
            proxySocket.getOutputStream().flush()
            val reader=BufferedReader(InputStreamReader(proxySocket.getInputStream(),Charsets.US_ASCII))
            val status=reader.readLine()?:return false
            if(!status.contains(" 200 "))return false
            while(true){val line=reader.readLine()?:break;if(line.isEmpty())break}
            return tlsTunnel(proxySocket,target)
        }catch(e:Exception){try{raw.close()}catch(_:Exception){};return false}
    }
    private fun socks4(host:String,port:Int,target:String):Boolean{
        val raw=socket(host,port)
        try{
            val out=DataOutputStream(raw.getOutputStream());val input=DataInputStream(raw.getInputStream())
            out.writeByte(4);out.writeByte(1);out.writeShort(TARGET_PORT)
            val ipv4=InetAddress.getAllByName(target).firstOrNull{it is Inet4Address}?:run{raw.close();return false};out.write(ipv4.address);out.writeByte(0);out.flush()
            val response=ByteArray(8);input.readFully(response)
            if((response[1].toInt() and 255)!=90){raw.close();return false}
            return tlsTunnel(raw,target)
        }catch(e:Exception){try{raw.close()}catch(_:Exception){};return false}
    }
    private fun socks5(host:String,port:Int,target:String):Boolean{
        val raw=socket(host,port)
        try{
            val input=DataInputStream(raw.getInputStream());val out=DataOutputStream(raw.getOutputStream())
            out.write(byteArrayOf(5,1,0));out.flush()
            val greeting=ByteArray(2);input.readFully(greeting)
            if(greeting[0].toInt()!=5||greeting[1].toInt()!=0){raw.close();return false}
            val domain=target.toByteArray(Charsets.US_ASCII)
            out.writeByte(5);out.writeByte(1);out.writeByte(0);out.writeByte(3)
            out.writeByte(domain.size);out.write(domain);out.writeShort(TARGET_PORT);out.flush()
            val header=ByteArray(4);input.readFully(header)
            if(header[0].toInt()!=5||header[1].toInt()!=0){raw.close();return false}
            when(header[3].toInt() and 255){
                1->input.skipBytes(4)
                3->input.skipBytes(input.readUnsignedByte())
                4->input.skipBytes(16)
                else->{raw.close();return false}
            }
            input.skipBytes(2)
            return tlsTunnel(raw,target)
        }catch(e:Exception){try{raw.close()}catch(_:Exception){};return false}
    }
}
