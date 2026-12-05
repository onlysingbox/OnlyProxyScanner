package com.onlysingbox.onlyproxyscanner

import kotlinx.coroutines.*
import java.io.*
import java.net.*
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object ProxyScanner {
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
    private fun test(p:ProxyItem):Long?{
        val start=System.nanoTime()
        return try{
            val ok=when(p.protocol){
                "HTTP"->http(p.host,p.port,false)
                "HTTPS"->http(p.host,p.port,true)
                "SOCKS4"->socks4(p.host,p.port)
                "SOCKS5"->socks5(p.host,p.port)
                else->false
            }
            if(ok)(System.nanoTime()-start)/1_000_000 else null
        }catch(_:Exception){null}
    }
    private const val TARGET_HOST="api.telegram.org"
    private const val TARGET_PORT=443
    private fun socket(host:String,port:Int)=Socket().apply{connect(InetSocketAddress(host,port),5000);soTimeout=7000}
    private fun tlsTunnel(raw:Socket):Boolean{
        return try{
            (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(raw,TARGET_HOST,TARGET_PORT,true)
                .let{it as SSLSocket}
                .apply{soTimeout=7000;startHandshake();close()}
            true
        }catch(e:Exception){try{raw.close()}catch(_:Exception){};false}
    }
    private fun http(host:String,port:Int,proxyTls:Boolean):Boolean{
        val raw=socket(host,port)
        try{
            val proxySocket:Socket=if(proxyTls){
                (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw,host,port,true).let{it as SSLSocket}
                    .apply{soTimeout=7000;startHandshake()}
            }else raw
            proxySocket.getOutputStream().write(
                "CONNECT $TARGET_HOST:$TARGET_PORT HTTP/1.1\\r\\nHost: $TARGET_HOST:$TARGET_PORT\\r\\nProxy-Connection: keep-alive\\r\\n\\r\\n"
                    .toByteArray(Charsets.US_ASCII)
            )
            proxySocket.getOutputStream().flush()
            val reader=BufferedReader(InputStreamReader(proxySocket.getInputStream(),Charsets.US_ASCII))
            val status=reader.readLine()?:return false
            if(!status.contains(" 200 "))return false
            while(true){val line=reader.readLine()?:break;if(line.isEmpty())break}
            return tlsTunnel(proxySocket)
        }catch(e:Exception){try{raw.close()}catch(_:Exception){};return false}
    }
    private fun socks4(host:String,port:Int):Boolean{
        val raw=socket(host,port)
        try{
            val out=DataOutputStream(raw.getOutputStream());val input=DataInputStream(raw.getInputStream())
            out.writeByte(4);out.writeByte(1);out.writeShort(TARGET_PORT)
            val ipv4=InetAddress.getAllByName(TARGET_HOST).firstOrNull{it is Inet4Address}?:run{raw.close();return false};out.write(ipv4.address);out.writeByte(0);out.flush()
            val response=ByteArray(8);input.readFully(response)
            if((response[1].toInt() and 255)!=90){raw.close();return false}
            return tlsTunnel(raw)
        }catch(e:Exception){try{raw.close()}catch(_:Exception){};return false}
    }
    private fun socks5(host:String,port:Int):Boolean{
        val raw=socket(host,port)
        try{
            val input=DataInputStream(raw.getInputStream());val out=DataOutputStream(raw.getOutputStream())
            out.write(byteArrayOf(5,1,0));out.flush()
            val greeting=ByteArray(2);input.readFully(greeting)
            if(greeting[0].toInt()!=5||greeting[1].toInt()!=0){raw.close();return false}
            val domain=TARGET_HOST.toByteArray(Charsets.US_ASCII)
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
            return tlsTunnel(raw)
        }catch(e:Exception){try{raw.close()}catch(_:Exception){};return false}
    }
}
