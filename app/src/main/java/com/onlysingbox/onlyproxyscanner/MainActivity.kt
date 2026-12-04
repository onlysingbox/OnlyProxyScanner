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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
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
) {
    val address: String get() = "$host:$port"
}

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
    var filter by remember { mutableStateOf("همه") }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val visible = proxies.filter { filter == "همه" || it.protocol == filter }
    val activeCount = proxies.count { it.latency != null }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text("OnlyProxyScanner", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("منابع: فهرست‌های عمومی GitHub؛ اتصال رسمی BlockaNet هنوز برقرار نشده است.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard("کل سرورها", proxies.size.toString(), Modifier.weight(1f))
                    StatCard("فعال", activeCount.toString(), Modifier.weight(1f))
                    StatCard("بررسی‌شده", scanned.toString(), Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = {
                        if (!scanning) {
                            scanning = true
                            scanned = 0
                            proxies = emptyList()
                            message = "در حال دریافت فهرست‌ها..."
                            scanJob = scope.launch {
                                try {
                                    val found = ProxyScanner.fetchProxies()
                                    proxies = found.map { it.copy(status = "در صف آزمایش") }
                                    message = "تعداد ${found.size} سرور دریافت شد؛ بررسی زنده آغاز شد."
                                    val results = ProxyScanner.testAll(found,
                                        onProgress = { done, total -> scanned = done; message = "بررسی اتصال: $done از $total" },
                                        onResult = { item -> proxies = (proxies.filterNot { it.address == item.address && it.protocol == item.protocol } + item).sortedBy { it.latency ?: Long.MAX_VALUE } }
                                    )
                                    proxies = results.sortedBy { it.latency ?: Long.MAX_VALUE }
                                    message = "پایان اسکن: ${results.count { it.latency != null }} سرور فعال از ${results.size} مورد."
                                } catch (cancelled: CancellationException) {
                                    message = "اسکن متوقف شد؛ نتایج بررسی‌شده حفظ شدند."
                                } catch (e: Exception) {
                                    message = "خطا: ${e.message ?: "دریافت منابع ناموفق بود"}"
                                } finally { scanning = false; scanJob = null }
                            }
                        }
                    }, enabled = !scanning, modifier = Modifier.weight(1f)) { Text("شروع اسکن") }
                    OutlinedButton(onClick = { scanJob?.cancel(); message = "درخواست توقف ارسال شد..." },
                        enabled = scanning, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("توقف اسکن") }
                }
                Spacer(Modifier.height(8.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text("تفکیک نوع پروکسی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("همه", "HTTP", "HTTPS").forEach { kind ->
                        FilterChip(selected = filter == kind, onClick = { filter = kind }, label = { Text(kind) })
                    }
                }
                Text("سرورها", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("هنوز سروری در این دسته وجود ندارد.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visible, key = { "${it.protocol}:${it.address}" }) { item ->
                            ProxyRow(item) { clipboard.setText(AnnotatedString(item.address)) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("توجه: پروکسی عمومی ناشناس قابل اعتماد نیست. اطلاعات حساس ارسال نکنید. این برنامه فقط اتصال را آزمایش می‌کند.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
fun ProxyRow(item: ProxyItem, onCopy: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.address, fontWeight = FontWeight.SemiBold)
                Text("${item.protocol} • ${item.status}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(item.latency?.let { "$it ms" } ?: "—",
                    color = if (item.latency != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold)
                TextButton(onClick = onCopy, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                    Text("کپی IP")
                }
            }
        }
    }
}
