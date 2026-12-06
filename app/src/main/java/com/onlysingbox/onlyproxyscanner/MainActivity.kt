package com.onlysingbox.onlyproxyscanner

import android.content.Context
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class ProxyItem(val host:String,val port:Int,val protocol:String,val latency:Long?=null,val status:String="در انتظار",val source:String="منابع عمومی",val downloadMbps:Double?=null,val uploadMbps:Double?=null,val testError:String?=null,val username:String?=null,val password:String?=null){
    val address:String get()="$host:$port"
}
private const val PREFS_NAME="only_proxy_scanner_state"
private fun loadSaved(context:Context):Pair<List<ProxyItem>,Int>{
    val prefs=context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE);val items=mutableListOf<ProxyItem>()
    try{val a=JSONArray(prefs.getString("items","[]")?:"[]");for(i in 0 until a.length()){
        val o=a.optJSONObject(i)?:continue
        items+=ProxyItem(o.optString("host"),o.optInt("port"),o.optString("protocol","HTTP"),if(o.isNull("latency"))null else o.optLong("latency"),o.optString("status","در انتظار"),o.optString("source","منابع عمومی"),if(o.isNull("downloadMbps"))null else o.optDouble("downloadMbps"),if(o.isNull("uploadMbps"))null else o.optDouble("uploadMbps"),if(o.isNull("testError"))null else o.optString("testError"),if(o.isNull("username"))null else o.optString("username"),if(o.isNull("password"))null else o.optString("password"))
    }}catch(_:Exception){}
    return items to prefs.getInt("scanned",items.count{it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق"||it.status=="غیرفعال"})
}
private fun saveSaved(context:Context,items:List<ProxyItem>,scanned:Int){
    val a=JSONArray();items.forEach{p->a.put(JSONObject().apply{put("host",p.host);put("port",p.port);put("protocol",p.protocol);put("latency",p.latency?:JSONObject.NULL);put("status",p.status);put("source",p.source);put("downloadMbps",p.downloadMbps?:JSONObject.NULL);put("uploadMbps",p.uploadMbps?:JSONObject.NULL);put("testError",p.testError?:JSONObject.NULL);put("username",p.username?:JSONObject.NULL);put("password",p.password?:JSONObject.NULL)})}
    context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).edit().putString("items",a.toString()).putInt("scanned",scanned).apply()
}
class MainActivity:ComponentActivity(){override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{MaterialTheme{ProxyScannerScreen()}}}}

@Composable
fun ProxyScannerScreen(){
    val context=LocalContext.current;val initial=remember{loadSaved(context)}
    val screenHeight=LocalConfiguration.current.screenHeightDp.dp
    var proxies by remember{mutableStateOf(initial.first)}
    var scanned by remember{mutableIntStateOf(initial.second)}
    var scanning by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf(if(initial.first.isEmpty())"پروکسی را دستی وارد کنید یا فایل TXT انتخاب کنید." else "اطلاعات قبلی بازیابی شد؛ اسکن را ادامه دهید.")}
    var job by remember{mutableStateOf<Job?>(null)}
    var protocolFilter by remember{mutableStateOf("همه")}
    var statusFilter by remember{mutableStateOf("همه")}
    var sourceFilter by remember{mutableStateOf("همه")}
    var searchProtocol by remember{mutableStateOf(context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).getString("search_protocol","همه")?:"همه")}
    var fetchOffset by remember{mutableIntStateOf(context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).getInt("fetch_offset",0))}
    var searchPhase by remember{mutableStateOf(context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).getString("search_phase","FETCH")?:"FETCH")}
    var showClearConfirm by remember{mutableStateOf(false)}
    var showImport by remember{mutableStateOf(false)}
    var text by remember{mutableStateOf("")}
    var fallback by remember{mutableStateOf(context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).getString("manual_protocol","HTTP")?: "HTTP")}
    var expanded by remember{mutableStateOf(false)}
    val scope= rememberCoroutineScope();val clipboard=LocalClipboardManager.current
    val filePicker= rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)try{text=context.contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}.orEmpty();showImport=true}catch(e:Exception){message="خطا در خواندن فایل: "+(e.message?:"نامشخص")}
    }
    val active=proxies.count{it.status=="سایت تلگرام پاسخ داد"};val finished=proxies.count{it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق"||it.status=="غیرفعال"}
    val pending=proxies.count{it.status=="در انتظار"||it.status=="در صف آزمایش"}
    fun persist(){saveSaved(context,proxies,scanned)}
    fun runPending(list:List<ProxyItem> = proxies){
        if(scanning)return
        val queue=list.filter{it.status=="در انتظار"||it.status=="در صف آزمایش"}
        if(queue.isEmpty()){message="سرور بررسی‌نشده‌ای باقی نمانده است.";return}
        scanning=true;message="آزمایش "+queue.size+" سرور..."
        job=scope.launch{
            try{
                ProxyScanner.testAll(queue,{done,total->scanned=list.count{it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق"||it.status=="غیرفعال"||it.status=="ناقص"}+done;message="بررسی اتصال: "+scanned+" از "+proxies.size;persist()},{r->
                    proxies=proxies.map{if(it.protocol==r.protocol&&it.address==r.address)r else it};scanned=proxies.count{it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق"||it.status=="غیرفعال"||it.status=="ناقص"};persist()
                })
                message="پایان آزمایش؛ "+proxies.count{it.status=="سایت تلگرام پاسخ داد"}+" سرور فعال."
            }catch(_:CancellationException){message="متوقف شد؛ نتایج ذخیره شدند. ادامه از سرورهای باقی‌مانده ممکن است.";persist()}
            catch(e:Exception){message="خطا: "+(e.message?:"نامشخص");persist()}
            finally{scanning=false;job=null}
        }
    }
    fun runManualTests(){
        if(scanning)return
        val manual=proxies.filter{it.source=="ورود دستی"}
        if(manual.isEmpty()){message="ابتدا پروکسی‌ها را دستی وارد کنید.";return}
        scanning=true
        message="آزمایش ${manual.size} پروکسی دستی..."
        job=scope.launch{
            try{
                ProxyScanner.testAll(manual,{done,total->
                    message="بررسی پروکسی‌های دستی: $done از $total"
                },{result->
                    proxies=proxies.map{if(it.protocol==result.protocol&&it.address==result.address)result.copy(source="ورود دستی") else it}
                    scanned=proxies.count{it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق"||it.status=="غیرفعال"||it.status=="ناقص"}
                    persist()
                })
                val alive=proxies.count{it.source=="ورود دستی"&&it.status=="سایت تلگرام پاسخ داد"}
                val incomplete=0
                message="پایان بررسی دستی: $alive سالم، ${manual.size-alive} غیرفعال."
                persist()
            }catch(_:CancellationException){
                message="بررسی دستی متوقف شد؛ نتایج ذخیره شدند."
                persist()
            }catch(e:Exception){
                message="خطا در بررسی دستی: "+(e.message?:"نامشخص")
                persist()
            }finally{scanning=false;job=null}
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.fillMaxSize().padding(horizontal=12.dp, vertical=8.dp), verticalArrangement=Arrangement.spacedBy(5.dp)){
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween){
                    Text("OnlyProxyScanner",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text("Android ${Build.VERSION.RELEASE}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(3.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    listOf("کل" to proxies.size, "فعال" to active, "بررسی‌شده" to finished).forEach { (label, value) ->
                        Surface(
                            modifier=Modifier.weight(1f),
                            shape=RoundedCornerShape(8.dp),
                            color=MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal=7.dp, vertical=4.dp),
                                horizontalArrangement=Arrangement.SpaceBetween,
                                verticalAlignment=Alignment.CenterVertically
                            ) {
                                Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
                                Text(value.toString(),style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold)
                            }
                        }
                    }
                }
                CompactDropdown("نوع پروکسی جستجو خودکار",searchProtocol,listOf("همه","HTTP","HTTPS","SOCKS4","SOCKS5"),!scanning,labelColor=Color(0xFF7B3FE4)){k->
                    if(searchProtocol!=k){
                        searchProtocol=k;fetchOffset=0;searchPhase="FETCH"
                        context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).edit().putString("search_protocol",k).putInt("fetch_offset",0).putString("search_phase","FETCH").apply()
                        message="نوع جستجوی خودکار روی $k تنظیم شد."
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Button(onClick={
                        if(!scanning){
                            scanning=true
                            message="جستجوی خودکار و بررسی اتصال..."
                            job=scope.launch{
                                try{
                                    val prefs=context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE)
                                    if(searchPhase=="FETCH"){
                                        prefs.edit().putString("search_protocol",searchProtocol).apply()
                                        ProxyScanner.fetchProxies(searchProtocol,fetchOffset){next,batch->
                                            fetchOffset=next
                                            val manual=proxies.filter{it.source=="ورود دستی"}
                                            val additions=batch.distinctBy{it.protocol+":"+it.address}.map{it.copy(status="در صف آزمایش",latency=null,source="منابع عمومی")}
                                            proxies=(manual+proxies.filter{it.source=="منابع عمومی"&&(it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق")}+additions).distinctBy{it.protocol+":"+it.address}
                                            prefs.edit().putInt("fetch_offset",next).putString("search_phase","FETCH").apply()
                                            message="دریافت منابع: $next از ${ProxyScanner.sourceCount(searchProtocol)}"
                                            persist()
                                        }
                                        fetchOffset=0
                                        searchPhase="TEST"
                                        prefs.edit().putInt("fetch_offset",0).putString("search_phase","TEST").apply()
                                    }
                                    val queue=proxies.filter{
                                        it.source=="منابع عمومی" &&
                                        (searchProtocol=="همه" || it.protocol==searchProtocol) &&
                                        (it.status=="در صف آزمایش" || it.status=="در انتظار")
                                    }
                                    if(queue.isEmpty()){
                                        searchPhase="FETCH"
                                        prefs.edit().putString("search_phase","FETCH").putInt("fetch_offset",0).apply()
                                        message="جستجو تمام شد؛ پروکسی قابل آزمایشی پیدا نشد."
                                    }else{
                                        searchPhase="TEST"
                                        prefs.edit().putString("search_phase","TEST").apply()
                                        ProxyScanner.testAll(queue,{done,total->
                                            message="آزمایش اتصال اینترنت: $done از $total"
                                            persist()
                                        },{result->
                                            proxies=if(result.status=="سایت تلگرام پاسخ داد"||result.status=="سایت تلگرام ناموفق"){
                                                (proxies.filterNot{it.protocol==result.protocol&&it.address==result.address}+result)
                                            }else{
                                                proxies.filterNot{it.protocol==result.protocol&&it.address==result.address}
                                            }
                                            scanned=proxies.count{it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق"||it.status=="غیرفعال"}
                                            persist()
                                        })
                                        val alive=proxies.count{it.source=="منابع عمومی"&&it.status=="سایت تلگرام پاسخ داد"}
                                        searchPhase="FETCH"
                                        fetchOffset=0
                                        prefs.edit().putString("search_phase","FETCH").putInt("fetch_offset",0).apply()
                                        message="پایان بررسی: $alive پروکسی عمومی قابل اتصال باقی ماند."
                                        persist()
                                    }
                                }catch(_:CancellationException){
                                    message="متوقف شد؛ نتایج و محل ادامه ذخیره شدند."
                                    persist()
                                }catch(e:Exception){
                                    message="خطا: "+(e.message?:"نامشخص")
                                    persist()
                                }finally{scanning=false;job=null}
                            }
                        }
                    },enabled=!scanning,modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF6F35C8),contentColor=Color.White)){Text("جستجو خودکار",maxLines=1,color=Color.White)}
                    OutlinedButton(onClick={ProxyScanner.cancelActiveTests();job?.cancel();message="اسکن متوقف شد."},enabled=scanning,modifier=Modifier.weight(1f),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("توقف")}
                }
                OutlinedButton(onClick={showClearConfirm=true},enabled=!scanning&&proxies.isNotEmpty(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("پاک کردن همه")}
                Text("افزودن پروکسی",style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(7.dp),modifier=Modifier.fillMaxWidth()){
                    OutlinedButton(onClick={clipboard.getText()?.text?.let{text=it;showImport=true}?:run{message="متن کلیپ‌بورد خالی است."}},enabled=!scanning,modifier=Modifier.weight(1f)){Text("چسباندن دستی")}
                    OutlinedButton(onClick={filePicker.launch(arrayOf("text/plain","text/*","application/octet-stream"))},enabled=!scanning,modifier=Modifier.weight(1f)){Text("فایل متنی (TXT)")}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                    Button(onClick={runManualTests()},enabled=!scanning&&proxies.any{it.source=="ورود دستی"},modifier=Modifier.weight(1.15f).height(42.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF1976D2),contentColor=Color.White)){
                        Text("جستجوی دستی (${proxies.count{it.source=="ورود دستی"}})",maxLines=1,color=Color.White)
                    }
                    CompactDropdown("نوع پروکسی دستی",fallback,listOf("HTTP","HTTPS","SOCKS4","SOCKS5"),!scanning,modifier=Modifier.weight(0.85f),labelColor=Color(0xFF00AFA5)){k->
                        fallback=k
                        protocolFilter=k
                        searchProtocol=k
                        fetchOffset=0
                        searchPhase="FETCH"
                        context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).edit().putString("manual_protocol",k).putString("search_protocol",k).putInt("fetch_offset",0).putString("search_phase","FETCH").apply()
                        message="نوع پروکسی دستی و جستجوی خودکار روی $k تنظیم شد."
                    }
                }

                }
                Column(Modifier.weight(1f).fillMaxWidth().heightIn(min=screenHeight*0.5f), verticalArrangement=Arrangement.spacedBy(3.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                    Text("سرورها (${proxies.size})",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                    Text("نوع پروکسی",style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold)
                }
                CompactDropdown("نوع پروکسی",protocolFilter,listOf("همه","HTTP","HTTPS","SOCKS4","SOCKS5"),true,compact=true){protocolFilter=it}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    CompactDropdown("وضعیت",statusFilter,listOf("همه","سایت تلگرام پاسخ داد","سایت تلگرام ناموفق","غیرفعال"),true,modifier=Modifier.weight(1f),compact=true){statusFilter=it}
                    CompactDropdown("منبع",sourceFilter,listOf("همه","ورود دستی","منابع عمومی"),true,modifier=Modifier.weight(1f),compact=true){sourceFilter=it}
                }
                Text(message,style=MaterialTheme.typography.bodySmall,maxLines=1,color=MaterialTheme.colorScheme.onSurfaceVariant)
                val visible=proxies.filter{(protocolFilter=="همه"||it.protocol==protocolFilter)&&(statusFilter=="همه"||it.status==statusFilter)&&(sourceFilter=="همه"||it.source==sourceFilter)}.sortedWith(compareBy<ProxyItem>({when(it.status){"سایت تلگرام پاسخ داد"->0;"سایت تلگرام ناموفق"->1;"غیرفعال"->2;else->3}},{it.latency?:Long.MAX_VALUE}))
                if(visible.isEmpty())Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){Text("موردی برای نمایش نیست.")}
                else LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){items(visible,key={it.protocol+":"+it.address}){p->ProxyRow(p){clipboard.setText(AnnotatedString(p.address))}}}
                Text("تست اتصال از مسیر پروکسی و زمان پاسخ URL.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("پروکسی عمومی ناشناس قابل اعتماد نیست؛ اطلاعات حساس ارسال نکنید.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.error,maxLines=1)
            }
        }
    }
    if(showClearConfirm)AlertDialog(onDismissRequest={showClearConfirm=false},title={Text("پاک کردن همه سرورها؟")},text={Text("تمام سرورهای دستی و منابع عمومی و نتایج آزمایش از فهرست حذف می‌شوند.")},confirmButton={TextButton(onClick={proxies=emptyList();scanned=0;persist();message="همه سرورها پاک شدند.";showClearConfirm=false}){Text("پاک کردن همه")}},dismissButton={TextButton(onClick={showClearConfirm=false}){Text("انصراف")}})
    if(showImport)AlertDialog(onDismissRequest={showImport=false},title={Text("ورود پروکسی از هر منبع")},text={
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("نوع پروکسی را قبل از وارد کردن انتخاب کنید. آدرس‌های بدون پیشوند مثل IP:PORT دقیقاً با همین نوع ثبت و آزمایش می‌شوند؛ اگر آدرس پیشوندی مثل socks5:// داشته باشد، نوع داخل آدرس ملاک است.")
            Box{
                OutlinedButton(onClick={expanded=true}){Text("نوع انتخاب‌شده: $fallback")}
                DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                    listOf("HTTP","HTTPS","SOCKS4","SOCKS5").forEach{p->DropdownMenuItem(text={Text(p)},onClick={fallback=p;context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).edit().putString("manual_protocol",p).apply();expanded=false})}
                }
            }
            OutlinedTextField(value=text,onValueChange={text=it},modifier=Modifier.fillMaxWidth().heightIn(min=140.dp,max=260.dp),minLines=5,placeholder={Text("192.0.2.1:8080\\nsocks5://192.0.2.2:1080")})
        }
    },confirmButton={TextButton(onClick={
        val parsed=ProxyScanner.parseProxyText(text,fallback);val keys=proxies.map{it.protocol+":"+it.address}.toSet()
        val added=parsed.filter{it.protocol+":"+it.address !in keys}
        proxies=(proxies+added).distinctBy{it.protocol+":"+it.address};if(added.isNotEmpty()){protocolFilter=added.first().protocol;fallback=added.first().protocol;context.getSharedPreferences(PREFS_NAME,Context.MODE_PRIVATE).edit().putString("manual_protocol",fallback).apply()};scanned=proxies.count{it.status=="سایت تلگرام پاسخ داد"||it.status=="سایت تلگرام ناموفق"||it.status=="غیرفعال"}
        if(parsed.isNotEmpty()){protocolFilter=if(parsed.map{it.protocol}.distinct().size==1)parsed.first().protocol else "همه";sourceFilter="ورود دستی"}
        persist();message="${parsed.size} مورد با نوع ${parsed.map{it.protocol}.distinct().joinToString()} شناسایی شد؛ ${added.size} مورد جدید اضافه شد. نوع انتخابی فقط برای آدرس‌های بدون پیشوند استفاده می‌شود.";text="";showImport=false
    }){Text("وارد کردن و تفکیک")}},dismissButton={TextButton(onClick={showImport=false}){Text("انصراف")}})
}

@Composable
fun StatCard(label:String,value:String,modifier:Modifier=Modifier){Card(modifier,shape=RoundedCornerShape(12.dp)){Column(Modifier.padding(10.dp)){Text(label,style=MaterialTheme.typography.labelMedium);Text(value,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)}}}
@Composable
fun CompactDropdown(label:String,value:String,options:List<String>,enabled:Boolean=true,modifier:Modifier=Modifier,labelColor:Color=MaterialTheme.colorScheme.primary,compact:Boolean=false,onSelect:(String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(if(compact) 0.dp else 2.dp)){
        Text(label,style=if(compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,color=labelColor,maxLines=1)
        Box{
            OutlinedButton(onClick={expanded=true},enabled=enabled,modifier=Modifier.fillMaxWidth().height(if(compact) 36.dp else 42.dp),contentPadding=PaddingValues(horizontal=if(compact) 7.dp else 12.dp,vertical=if(compact) 2.dp else 5.dp),shape=RoundedCornerShape(9.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                    Text(value,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.Medium,maxLines=1)
                    Text("⌄",style=MaterialTheme.typography.titleSmall,color=labelColor)
                }
            }
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.fillMaxWidth(0.82f)){
                options.forEach{option->DropdownMenuItem(text={Text(option)},onClick={expanded=false;onSelect(option)})}
            }
        }
    }
}

@Composable
fun ProxyRow(item:ProxyItem,onCopy:()->Unit){Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(10.dp)){Row(Modifier.fillMaxWidth().padding(9.dp),verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
        Text(item.address,fontWeight=FontWeight.SemiBold)
        Text(item.protocol+" • "+item.source,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        val statusLabel=when(item.status){"سایت تلگرام پاسخ داد"->"فعال";"سایت تلگرام ناموفق"->"اینترنت خارجی، تلگرام ناموفق";"غیرفعال"->"غیرفعال";else->"بررسی‌نشده"}
        Text("وضعیت: $statusLabel  •  پاسخ URL: "+(item.latency?.let{"$it ms"}?:"ناموفق"),style=MaterialTheme.typography.labelSmall,fontWeight=FontWeight.Medium,color=when(item.status){"سایت تلگرام پاسخ داد"->MaterialTheme.colorScheme.primary;"غیرفعال"->MaterialTheme.colorScheme.error;else->MaterialTheme.colorScheme.onSurface})
        if(!item.testError.isNullOrBlank()&&item.status!="سایت تلگرام پاسخ داد")Text(item.testError,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
    }
    Column(horizontalAlignment=Alignment.End){Text(item.latency?.let{"$it ms"}?:"—",fontWeight=FontWeight.Bold);TextButton(onClick=onCopy){Text("کپی IP:PORT")}}
}}}
