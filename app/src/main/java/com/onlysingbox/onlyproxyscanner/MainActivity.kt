package com.onlysingbox.onlyproxyscanner

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class ProxyItem(val host:String,val port:Int,val protocol:String,val latency:Long?=null,val status:String="در انتظار"){
    val address:String get() = "$host:$port"
}
private const val PREFS_NAME="only_proxy_scanner_state"
private fun loadSaved(context:Context):Pair<List<ProxyItem>,Int>{
    val prefs=context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE)
    val items=mutableListOf<ProxyItem>()
    try{
        val array=JSONArray(prefs.getString("items","[]")?:"[]")
        for(i in 0 until array.length()){
            val o=array.optJSONObject(i)?:continue
            items+=ProxyItem(o.optString("host"),o.optInt("port"),o.optString("protocol","HTTP"),
                if(o.isNull("latency"))null else o.optLong("latency"),o.optString("status","در انتظار"))
        }
    }catch(_:Exception){}
    return items to prefs.getInt("scanned",items.count{it.status=="فعال"||it.status=="غیرفعال"})
}
private fun saveSaved(context:Context,items:List<ProxyItem>,scanned:Int){
    val array=JSONArray()
    items.forEach{item->array.put(JSONObject().apply{
        put("host",item.host);put("port",item.port);put("protocol",item.protocol)
        put("latency",item.latency?:JSONObject.NULL);put("status",item.status)
    })}
    context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).edit()
        .putString("items",array.toString()).putInt("scanned",scanned).apply()
}
class MainActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{MaterialTheme{ProxyScannerScreen()}}}
}

@Composable
fun ProxyScannerScreen(){
    val context=LocalContext.current
    val initial=remember{loadSaved(context)}
    var proxies by remember{mutableStateOf(initial.first)}
    var scanned by remember{mutableIntStateOf(initial.second)}
    var scanning by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf(if(initial.first.isEmpty())"برای دریافت سرورها، جستجوی منابع را اجرا کنید." else "وضعیت قبلی بازیابی شد؛ می‌توانید اسکن را ادامه دهید.")}
    var scanJob by remember{mutableStateOf<Job?>(null)}
    var filter by remember{mutableStateOf("همه")}
    val scope=rememberCoroutineScope()
    val clipboard=LocalClipboardManager.current
    val visible=proxies.filter{filter=="همه"||it.protocol==filter}
    val active=proxies.count{it.status=="فعال"}
    val finished=proxies.count{it.status=="فعال"||it.status=="غیرفعال"}
    val pending=proxies.count{it.status=="در انتظار"||it.status=="در صف آزمایش"}

    fun persist(){saveSaved(context,proxies,scanned)}
    fun runPending(source:List<ProxyItem> = proxies){
        if(scanning)return
        val queue=source.filter{it.status=="در انتظار"||it.status=="در صف آزمایش"}
        if(queue.isEmpty()){message=if(proxies.isEmpty())"ابتدا منابع را جستجو کنید." else "همه سرورها بررسی شده‌اند.";return}
        scanning=true
        message="ادامه اسکن "+queue.size+" سرور بررسی‌نشده..."
        scanJob=scope.launch{
            try{
                ProxyScanner.testAll(queue,
                    onProgress={done,_->scanned=source.count{it.status=="فعال"||it.status=="غیرفعال"}+done;message="بررسی اتصال: "+scanned+" از "+proxies.size;persist()},
                    onResult={result->
                        proxies=proxies.map{if(it.address==result.address&&it.protocol==result.protocol)result else it}
                        scanned=proxies.count{it.status=="فعال"||it.status=="غیرفعال"}
                        persist()
                    })
                scanned=proxies.count{it.status=="فعال"||it.status=="غیرفعال"}
                message="پایان اسکن: "+proxies.count{it.status=="فعال"}+" سرور فعال از "+proxies.size+" مورد."
                persist()
            }catch(_:CancellationException){
                message="اسکن متوقف شد؛ نتایج ذخیره شدند و ادامه از سرورهای بررسی‌نشده ممکن است."
                persist()
            }catch(e:Exception){
                message="خطا: "+(e.message?:"بررسی سرورها ناموفق بود")
                persist()
            }finally{scanning=false;scanJob=null}
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.fillMaxSize().padding(16.dp)){
                Text("OnlyProxyScanner",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Text("منابع فعلی: فهرست‌های عمومی GitHub؛ اتصال رسمی BlockaNet هنوز برقرار نشده است.",
                    color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    StatCard("کل سرورها",proxies.size.toString(),Modifier.weight(1f))
                    StatCard("فعال",active.toString(),Modifier.weight(1f))
                    StatCard("بررسی‌شده",finished.toString(),Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Button(onClick={runPending()},enabled=!scanning&&pending>0,modifier=Modifier.fillMaxWidth()){
                    Text("ادامه اسکن از محل توقف ("+pending+")")
                }
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
                    OutlinedButton(onClick={
                        if(!scanning&&proxies.isNotEmpty()){
                            val resetItems=proxies.map{it.copy(latency=null,status="در انتظار")}
                            proxies=resetItems;scanned=0;persist();message="همه سرورها از ابتدا در صف بررسی قرار گرفتند.";runPending(resetItems)
                        }
                    },enabled=!scanning&&proxies.isNotEmpty(),modifier=Modifier.weight(1f)){Text("شروع از اول")}
                    OutlinedButton(onClick={
                        if(!scanning){
                            scanning=true;message="در حال جستجوی دوباره منابع..."
                            scanJob=scope.launch{
                                try{
                                    val found=ProxyScanner.fetchProxies()
                                    val oldKeys=proxies.map{it.protocol+":"+it.address}.toSet()
                                    val added=found.filter{it.protocol+":"+it.address !in oldKeys}.map{it.copy(status="در انتظار")}
                                    proxies=(proxies+added).distinctBy{it.protocol+":"+it.address}
                                    scanned=proxies.count{it.status=="فعال"||it.status=="غیرفعال"}
                                    message=found.size.toString()+" مورد دریافت شد؛ "+added.size+" سرور جدید به صف اضافه شد."
                                    persist()
                                }catch(_:CancellationException){message="جستجوی منابع متوقف شد."}
                                catch(e:Exception){message="خطا در دریافت منابع: "+(e.message?:"نامشخص")}
                                finally{scanning=false;scanJob=null}
                            }
                        }
                    },enabled=!scanning,modifier=Modifier.weight(1f)){Text("جستجوی دوباره منابع")}
                }
                Spacer(Modifier.height(7.dp))
                OutlinedButton(onClick={scanJob?.cancel();message="درخواست توقف ارسال شد؛ وضعیت ذخیره می‌شود."},
                    enabled=scanning,modifier=Modifier.fillMaxWidth(),
                    colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("توقف عملیات")}
                Spacer(Modifier.height(8.dp))
                Text(message,style=MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text("تفکیک نوع پروکسی",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    listOf("همه","HTTP","HTTPS").forEach{k->FilterChip(selected=filter==k,onClick={filter=k},label={Text(k)})}
                }
                Text("سرورها",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if(visible.isEmpty()){
                    Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center){
                        Text("هنوز سروری در این دسته وجود ندارد.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }else{
                    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        items(visible,key={it.protocol+":"+it.address}){item->
                            ProxyRow(item){clipboard.setText(AnnotatedString(item.address))}
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("پروکسی عمومی ناشناس قابل اعتماد نیست. اطلاعات حساس ارسال نکنید. این برنامه فقط اتصال را آزمایش می‌کند.",
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun StatCard(label:String,value:String,modifier:Modifier=Modifier){
    Card(modifier,shape=RoundedCornerShape(14.dp)){
        Column(Modifier.padding(12.dp)){
            Text(label,style=MaterialTheme.typography.labelMedium)
            Text(value,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        }
    }
}
@Composable
fun ProxyRow(item:ProxyItem,onCopy:()->Unit){
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp)){
        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(item.address,fontWeight=FontWeight.SemiBold)
                Text(item.protocol+" • "+item.status,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment=Alignment.End){
                Text(item.latency?.let{"$it ms"}?:"—",
                    color=if(item.latency!=null)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    fontWeight=FontWeight.Bold)
                TextButton(onClick=onCopy,contentPadding=PaddingValues(horizontal=8.dp,vertical=0.dp)){Text("کپی IP")}
            }
        }
    }
}
