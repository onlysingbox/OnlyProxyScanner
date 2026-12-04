package com.onlysingbox.onlyproxyscanner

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class ProxyItem(
    val host: String,
    val port: Int,
    val protocol: String,
    val latency: Long? = null,
    val status: String = "در انتظار"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ProxyScannerScreen() } }
    }
}

@Composable
fun ProxyScannerScreen() {
    var proxies by remember { mutableStateOf<List<ProxyItem>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("برای دریافت و آزمایش سرورها، اسکن را شروع کنید.") }
    var scanned by remember { mutableIntStateOf(0) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text("OnlyProxyScanner", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("منابع دریافت: GitHub؛ اتصال BlockaNet پس از ارائه فید رسمی یا خروجی قابل‌دریافت اضافه می‌شود.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard("کل سرورها", proxies.size.toString(), Modifier.weight(1f))
                    StatCard("فعال", proxies.count { it.latency != null }.toString(), Modifier.weight(1f))
                    StatCard("بررسی‌شده", scanned.toString(), Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (!scanning) {
                                scanning = true
                                scanned = 0
                                message = "در حال دریافت فهرست‌ها از GitHub..."
                                proxies = emptyList()
                                scanJob = scope.launch {
                                    try {
                                        val found = ProxyScanner.fetchProxies()
                                        proxies = found
                                        message = "تعداد ${found.size} سرور دریافت شد؛ آزمایش اتصال شروع شد."
                                        val results = ProxyScanner.testAll(found) { done, total ->
                                            scanned = done
                                            message = "در حال آزمایش اتصال: $done از $total"
                                        }
                                        proxies = results.sortedBy { it.latency ?: Long.MAX_VALUE }
                                        message = "آزمایش تمام شد. ${results.count { it.latency != null }} سرور پاسخ‌گو هستند."
                                    } catch (cancelled: CancellationException) {
                                        message = "اسکن توسط شما متوقف شد. نتایج دریافت‌شده حفظ شدند."
                                    } catch (e: Exception) {
                                        message = "خطا: ${e.message ?: "دریافت منابع ناموفق بود"}"
                                    } finally {
                                        scanning = false
                                        scanJob = null
                                    }
                                }
                            }
                        },
                        enabled = !scanning,
                        modifier = Modifier.weight(1f)
                    ) { Text("شروع اسکن") }

                    OutlinedButton(
                        onClick = {
                            message = "در حال متوقف‌کردن اسکن..."
                            scanJob?.cancel()
                        },
                        enabled = scanning,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("توقف اسکن") }
                }
                Spacer(Modifier.height(10.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Text("فهرست سرورها", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (proxies.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("هنوز سروری دریافت نشده است.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(proxies, key = { "${it.protocol}:${it.host}:${it.port}" }) { ProxyRow(it) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "هشدار امنیتی: پروکسی عمومی ناشناس قابل اعتماد نیست. از آن برای ورود به حساب‌ها یا ارسال اطلاعات حساس استفاده نکنید. این نسخه فقط قابلیت CONNECT را آزمایش می‌کند و ترافیک شخصی شما را از پروکسی‌ها عبور نمی‌دهد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ProxyRow(item: ProxyItem) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${item.host}:${item.port}", fontWeight = FontWeight.SemiBold)
                Text("${item.protocol} Proxy • HTTPS CONNECT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(item.latency?.let { "$it ms" } ?: item.status,
                color = if (item.latency != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold)
        }
    }
}
