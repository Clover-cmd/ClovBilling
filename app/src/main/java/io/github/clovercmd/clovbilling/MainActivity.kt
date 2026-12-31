package io.github.clovercmd.clovbilling

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Brand {
    val Bg = Color(0xFF0A0A0B)
    val Surface = Color(0xFF161618)
    val Surface2 = Color(0xFF1E1E21)
    val Red = Color(0xFFE10600)
    val RedSoft = Color(0xFFFF3B30)
    val Text = Color(0xFFF5F5F7)
    val Muted = Color(0xFF9A9AA3)
    val Green = Color(0xFF30D158)
    val Yellow = Color(0xFFFFD60A)
}

fun rupiah(value: Long): String = "Rp" + "%,d".format(value).replace(',', '.')

fun remainingLabel(seconds: Long): String {
    if (seconds <= 0) return "00:00"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** Mode simulasi lokal: data contoh jujur, bukan Smart Billing nyata. */
object LocalSimulation {
    private var pcs: List<SmartBillingPc> = (1..7).map { i ->
        when (i) {
            1 -> SmartBillingPc("1", "PC 1", status = "active", packageName = "2 jam", remainingSeconds = 5400, amount = 5000)
            2 -> SmartBillingPc("2", "PC 2", status = "active", packageName = "1 jam", remainingSeconds = 480, amount = 3000)
            4 -> SmartBillingPc("4", "PC 4", status = "active", packageName = "2 jam", remainingSeconds = 2700, amount = 5000)
            else -> SmartBillingPc(i.toString(), "PC $i", status = "free")
        }
    }
    private var tx: List<BillingTransaction> = listOf(
        BillingTransaction("", "PC 1", "Mulai billing 2 jam (simulasi)", 5000),
        BillingTransaction("", "PC 2", "Mulai billing 1 jam (simulasi)", 3000),
        BillingTransaction("", "PC 4", "Mulai billing 2 jam (simulasi)", 5000),
    )

    fun snapshot(): SmartBillingSnapshot = SmartBillingSnapshot(
        bridgeVersion = "simulasi-lokal", bridgeId = "simulasi", bridgeName = "Simulasi lokal",
        source = "simulation", smartBillingFound = false,
        databaseStatus = "Mode simulasi lokal di HP",
        schemaRecognized = false,
        diagnostic = "Data simulasi untuk pengujian, bukan Smart Billing nyata.",
        pcs = pcs, activeSessions = pcs.count { it.status == "active" },
        transactionsToday = tx.size, revenueToday = tx.sumOf { it.amount },
        timestamp = "", readOnly = false, transport = "simulasi",
        commandsEnabled = true, transactions = tx,
    )

    fun command(command: PcCommand, pcName: String, minutes: Int, targetPc: String): String {
        val idx = pcs.indexOfFirst { it.name == pcName }
        if (idx < 0) error("PC tidak ditemukan")
        val pc = pcs[idx]
        val mins = if (minutes == 0) 60 else minutes
        val price = if (mins <= 60) 3000L else 5000L
        pcs = pcs.toMutableList().also { list ->
            when (command) {
                PcCommand.START -> {
                    if (pc.status == "active") error("${pc.name} sedang dipakai")
                    list[idx] = pc.copy(status = "active", packageName = "${mins / 60} jam",
                        remainingSeconds = mins * 60L, amount = price)
                    tx = listOf(BillingTransaction("", pc.name, "Mulai billing (simulasi)", price)) + tx
                }
                PcCommand.EXTEND -> {
                    if (pc.status != "active") error("${pc.name} tidak aktif")
                    list[idx] = pc.copy(remainingSeconds = pc.remainingSeconds + mins * 60L,
                        amount = pc.amount + price)
                    tx = listOf(BillingTransaction("", pc.name, "Tambah waktu (simulasi)", price)) + tx
                }
                PcCommand.STOP -> list[idx] = pc.copy(status = "free", packageName = "",
                    remainingSeconds = 0, amount = 0)
                PcCommand.MOVE -> {
                    val t = list.indexOfFirst { it.name == targetPc }
                    if (t < 0 || list[t].status == "active") error("PC tujuan tidak kosong")
                    list[t] = list[t].copy(status = pc.status, packageName = pc.packageName,
                        remainingSeconds = pc.remainingSeconds, amount = pc.amount)
                    list[idx] = pc.copy(status = "free", packageName = "", remainingSeconds = 0, amount = 0)
                }
                PcCommand.LOCK, PcCommand.UNLOCK -> Unit
            }
        }
        return "Simulasi: perintah ${command.name.lowercase()} untuk $pcName diterapkan."
    }
}

object BillingNotifier {
    private const val CHANNEL = "billing"
    private val notified = mutableSetOf<String>()

    fun notifyTransitions(context: Context, before: SmartBillingSnapshot?, after: SmartBillingSnapshot) {
        if (before == null) return
        val old = before.pcs.associateBy { it.id }
        after.pcs.forEach { pc ->
            val prev = old[pc.id] ?: return@forEach
            when {
                prev.status == "active" && pc.status != "active" ->
                    send(context, pc.id.hashCode(), "Billing ${pc.name} selesai", "Sesi berakhir, PC siap pelanggan berikutnya.")
                pc.status == "active" && pc.remainingSeconds in 1..300 &&
                    prev.remainingSeconds > 300 ->
                    send(context, pc.id.hashCode() + 1, "${pc.name} sisa 5 menit", "Billing hampir habis.")
                pc.status == "active" && pc.remainingSeconds in 301..600 &&
                    prev.remainingSeconds > 600 ->
                    send(context, pc.id.hashCode() + 2, "${pc.name} sisa 10 menit", "Billing hampir habis.")
            }
        }
    }

    private fun send(context: Context, id: Int, title: String, body: String) {
        val key = "$id|$title|${System.currentTimeMillis() / 60000}"
        if (!notified.add(key)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Billing warnet", NotificationManager.IMPORTANCE_HIGH)
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        runCatching { manager.notify(id, notification) }
    }
}

class BillingCheckWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val connection = SmartBillingStore.load(applicationContext) ?: return Result.success()
        return runCatching {
            val snapshot = withContext(Dispatchers.IO) { SmartBillingClient.snapshot(connection) }
            val prefs = applicationContext.getSharedPreferences("clovbilling_worker", Context.MODE_PRIVATE)
            val previous = prefs.getString("last", null)
            val encoded = snapshot.pcs.joinToString(";") { "${it.id}:${it.status}:${it.remainingSeconds}" }
            if (previous != null && previous != encoded) {
                val old = previous.split(";").mapNotNull {
                    val p = it.split(":"); if (p.size == 3) p[0] to p[1] else null
                }.toMap()
                snapshot.pcs.forEach { pc ->
                    if (old[pc.id] == "active" && pc.status != "active") {
                        BillingNotifier.notifyTransitions(
                            applicationContext,
                            snapshot.copy(pcs = snapshot.pcs.map {
                                if (it.id == pc.id) it.copy(status = "active") else it
                            }),
                            snapshot,
                        )
                    }
                }
            }
            prefs.edit().putString("last", encoded).apply()
            Result.success()
        }.getOrElse { Result.retry() }
    }
}

@ExperimentalGetImage
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "clovbilling-check", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BillingCheckWorker>(15, TimeUnit.MINUTES).build(),
        )
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Brand.Red, background = Brand.Bg, surface = Brand.Surface,
                    onPrimary = Color.White, onBackground = Brand.Text, onSurface = Brand.Text,
                )
            ) { ClovBillingApp() }
        }
    }
}

@ExperimentalGetImage
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClovBillingApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var connection by remember { mutableStateOf(SmartBillingStore.load(context)) }
    var simulation by remember { mutableStateOf(connection == null) }
    var snapshot by remember { mutableStateOf<SmartBillingSnapshot?>(null) }
    var status by remember { mutableStateOf("") }
    var selectedPc by remember { mutableStateOf<SmartBillingPc?>(null) }
    var showScanner by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    suspend fun refresh() {
        val before = snapshot
        runCatching {
            val next = if (simulation) LocalSimulation.snapshot()
            else withContext(Dispatchers.IO) {
                val conn = connection ?: error("Belum terhubung ke Bridge")
                try {
                    SmartBillingClient.snapshot(conn)
                } catch (e: Throwable) {
                    // IP counter bisa berubah: cari ulang lewat broadcast LAN.
                    val found = SmartBillingClient.discover(conn.bridgeId)
                    if (found != null && (found.first != conn.host || found.second != conn.port)) {
                        val updated = conn.copy(host = found.first, port = found.second)
                        SmartBillingStore.save(context, updated)
                        connection = updated
                        SmartBillingClient.snapshot(updated)
                    } else throw e
                }
            }
            snapshot = next
            BillingNotifier.notifyTransitions(context, before, next)
            status = ""
        }.onFailure { status = SmartBillingLogic.friendlyError(it) }
    }

    LaunchedEffect(connection, simulation) {
        while (true) { refresh(); delay(5000) }
    }

    fun runCommand(command: PcCommand, pc: SmartBillingPc, minutes: Int = 0, target: String = "") {
        scope.launch {
            runCatching {
                val message = if (simulation) LocalSimulation.command(command, pc.name, minutes, target)
                else withContext(Dispatchers.IO) {
                    SmartBillingClient.command(connection ?: error("Belum terhubung"), command, pc.name, minutes, target)
                }
                status = message
                refresh()
            }.onFailure { status = SmartBillingLogic.friendlyError(it) }
        }
    }

    Scaffold(
        containerColor = Brand.Bg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("ClovBilling", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(
                            when {
                                simulation -> "Mode simulasi — bukan data nyata"
                                snapshot?.isLive == true -> "Live Smart Billing · ${snapshot?.transport}"
                                snapshot != null -> "Bridge terhubung · mode baca"
                                else -> "Belum terhubung"
                            },
                            color = Brand.Muted, fontSize = 12.sp,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Brand.Bg),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Brand.Surface) {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.Computer, null) }, label = { Text("Peta PC") })
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Filled.Payments, null) }, label = { Text("Pemasukan") })
                NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Filled.History, null) }, label = { Text("Riwayat") })
                NavigationBarItem(tab == 3, { tab = 3 }, { Icon(Icons.Filled.QrCodeScanner, null) }, label = { Text("Sambung") })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            if (status.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Brand.Surface2),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                ) { Text(status, Modifier.padding(12.dp), color = Brand.Yellow, fontSize = 13.sp) }
            }
            when (tab) {
                0 -> PcMap(snapshot, simulation) { selectedPc = it }
                1 -> Income(snapshot)
                2 -> History(snapshot)
                else -> Connect(
                    connection = connection, simulation = simulation, snapshot = snapshot,
                    onScan = { showScanner = true },
                    onSimulation = { simulation = it },
                    onManual = { host, code ->
                        scope.launch {
                            runCatching {
                                val pairing = SmartBillingPairing(host, listOf(host), 8766, code, "", "ClovBilling Bridge")
                                val conn = withContext(Dispatchers.IO) {
                                    SmartBillingClient.pair(pairing, Build.MODEL ?: "HP operator")
                                }
                                SmartBillingStore.save(context, conn)
                                connection = conn; simulation = false
                                status = "Terhubung ke ${conn.bridgeName}."
                            }.onFailure { status = SmartBillingLogic.friendlyError(it) }
                        }
                    },
                    onDisconnect = {
                        SmartBillingStore.clear(context); connection = null; simulation = true
                        status = "Koneksi Bridge diputus. Mode simulasi aktif."
                    },
                )
            }
        }
    }

    selectedPc?.let { pc ->
        PcControlDialog(
            pc = snapshot?.pcs?.firstOrNull { it.id == pc.id } ?: pc,
            allPcs = snapshot?.pcs.orEmpty(),
            commandsEnabled = simulation || snapshot?.commandsEnabled == true,
            onDismiss = { selectedPc = null },
            onCommand = { command, minutes, target -> runCommand(command, pc, minutes, target) },
        )
    }
    if (showScanner) {
        QrScannerDialog(
            onDismiss = { showScanner = false },
            onScanned = { raw ->
                showScanner = false
                val pairing = SmartBillingLogic.parseQr(raw)
                if (pairing == null) {
                    status = "QR bukan QR ClovBilling Bridge."
                } else scope.launch {
                    runCatching {
                        val conn = withContext(Dispatchers.IO) {
                            SmartBillingClient.pair(pairing, Build.MODEL ?: "HP operator")
                        }
                        SmartBillingStore.save(context, conn)
                        connection = conn; simulation = false
                        status = "Scan berhasil, terhubung ke ${conn.bridgeName}."
                    }.onFailure { status = SmartBillingLogic.friendlyError(it) }
                }
            },
        )
    }
}

@Composable
fun PcMap(snapshot: SmartBillingSnapshot?, simulation: Boolean, onSelect: (SmartBillingPc) -> Unit) {
    val pcs = snapshot?.pcs.orEmpty()
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("7 PC Warnet Jemi", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                "${pcs.count { it.status == "free" }} kosong · ${pcs.count { it.status == "active" }} dipakai",
                color = Brand.Muted, fontSize = 13.sp,
            )
        }
        if (snapshot != null && !snapshot.commandsEnabled && !simulation) {
            Text(
                "Kontrol live terkunci sampai skema Smart Billing terverifikasi di PC kasir. Mode baca tetap jalan.",
                color = Brand.Yellow, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(pcs.chunked(2)) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { pc -> PcCard(pc, Modifier.weight(1f)) { onSelect(pc) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (pcs.isEmpty()) Text("Menunggu data Bridge…", color = Brand.Muted)
    }
}

@Composable
fun PcCard(pc: SmartBillingPc, modifier: Modifier, onClick: () -> Unit) {
    val color = when {
        pc.status == "active" && pc.remainingSeconds in 1..600 -> Brand.Yellow
        pc.status == "active" -> Brand.RedSoft
        pc.status == "free" -> Brand.Green
        else -> Brand.Muted
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Brand.Surface),
        modifier = modifier.border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Computer, null, tint = color, modifier = Modifier.size(22.dp))
                Spacer(Modifier.size(8.dp))
                Text(pc.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when (pc.status) {
                    "active" -> "Dipakai · ${pc.packageName.ifBlank { "billing" }}"
                    "free" -> "Kosong"
                    "offline" -> "Offline"
                    else -> "Belum terbaca"
                },
                color = color, fontSize = 13.sp,
            )
            if (pc.status == "active") {
                Text(remainingLabel(pc.remainingSeconds), fontWeight = FontWeight.Bold, fontSize = 24.sp)
                if (pc.amount > 0) Text(rupiah(pc.amount), color = Brand.Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun Income(snapshot: SmartBillingSnapshot?) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Pemasukan hari ini", color = Brand.Muted)
        Text(rupiah(snapshot?.revenueToday ?: 0), fontWeight = FontWeight.Bold, fontSize = 40.sp, color = Brand.RedSoft)
        Card(colors = CardDefaults.cardColors(containerColor = Brand.Surface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Transaksi hari ini"); Text("${snapshot?.transactionsToday ?: 0}", fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Sesi aktif"); Text("${snapshot?.activeSessions ?: 0} PC", fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Sumber data")
                    Text(
                        when (snapshot?.source) {
                            "smart_billing" -> "Smart Billing live"
                            "simulation" -> "Simulasi"
                            else -> "Diagnostik Bridge"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Text(
            "Angka dari Bridge PC kasir. Bila skema Smart Billing belum terbaca, Bridge menampilkan diagnostik jujur, bukan angka karangan.",
            color = Brand.Muted, fontSize = 13.sp,
        )
    }
}

@Composable
fun History(snapshot: SmartBillingSnapshot?) {
    val tx = snapshot?.transactions.orEmpty()
    Column {
        Text("Riwayat transaksi", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(12.dp))
        if (tx.isEmpty()) {
            Text(
                "Belum ada riwayat terbaca. Riwayat muncul dari tabel transaksi Smart Billing bila skemanya dikenali, atau dari perintah di mode simulasi.",
                color = Brand.Muted,
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tx) { item ->
                Card(colors = CardDefaults.cardColors(containerColor = Brand.Surface), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.description.ifBlank { "Transaksi" }, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOf(item.pc, item.at.replace('T', ' ').take(16))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                color = Brand.Muted, fontSize = 12.sp,
                            )
                        }
                        Text(rupiah(item.amount), color = Brand.Green, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun Connect(
    connection: SmartBillingConnection?,
    simulation: Boolean,
    snapshot: SmartBillingSnapshot?,
    onScan: () -> Unit,
    onSimulation: (Boolean) -> Unit,
    onManual: (String, String) -> Unit,
    onDisconnect: () -> Unit,
) {
    var host by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Sambungkan Bridge PC kasir", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                "Jalankan ClovBillingBridge.exe di PC kasir, klik Mulai, lalu scan QR-nya. HP dan PC kasir harus satu LAN operator untuk pairing pertama; setelah itu relay internet bisa dipakai dari jaringan lain.",
                color = Brand.Muted, fontSize = 13.sp,
            )
        }
        item {
            Button(
                onClick = onScan, modifier = Modifier.fillMaxWidth().height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Brand.Red),
            ) {
                Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.size(8.dp))
                Text("Scan QR Bridge", fontWeight = FontWeight.Bold)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Input manual (cadangan)", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(host, { host = it }, label = { Text("IP PC kasir") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) },
                        label = { Text("Kode pairing 6 digit") }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = { onManual(host.trim(), code.trim()) },
                        enabled = host.isNotBlank() && code.length == 6,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Sambungkan manual") }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Status", fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            simulation -> "Mode simulasi lokal aktif."
                            connection != null -> "Terhubung ke ${connection.bridgeName} (${connection.host}:${connection.port})" +
                                if (connection.relayUrl.isNotBlank()) " · relay internet siap" else " · relay belum dikonfigurasi"
                            else -> "Belum terhubung."
                        },
                        color = Brand.Muted, fontSize = 13.sp,
                    )
                    snapshot?.diagnostic?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Brand.Yellow, fontSize = 13.sp)
                    }
                    snapshot?.databaseStatus?.takeIf { it.isNotBlank() }?.let {
                        Text("Database: $it", color = Brand.Muted, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { onSimulation(!simulation) }) {
                            Text(if (simulation) "Matikan simulasi" else "Mode simulasi")
                        }
                        if (connection != null) {
                            OutlinedButton(onClick = onDisconnect) { Text("Putuskan") }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "ClovBilling oleh Fikri · TikTok @gtfelaina · GitHub Clover-cmd · GPL-3.0",
                color = Brand.Muted, fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun PcControlDialog(
    pc: SmartBillingPc,
    allPcs: List<SmartBillingPc>,
    commandsEnabled: Boolean,
    onDismiss: () -> Unit,
    onCommand: (PcCommand, Int, String) -> Unit,
) {
    var moveTarget by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Brand.Surface,
        title = { Text("${pc.name} — kontrol billing") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    when (pc.status) {
                        "active" -> "Dipakai · ${pc.packageName} · sisa ${remainingLabel(pc.remainingSeconds)}"
                        "free" -> "Kosong, siap dimulai."
                        else -> "Status belum terbaca."
                    },
                    color = Brand.Muted,
                )
                if (!commandsEnabled) {
                    Text(
                        "Kontrol live terkunci: skema Smart Billing belum terverifikasi di PC kasir. Tombol di bawah akan ditolak Bridge (423) sampai verifikasi selesai.",
                        color = Brand.Yellow, fontSize = 13.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onCommand(PcCommand.START, 60, "") },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.Red)) {
                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Text("1 jam")
                    }
                    Button(onClick = { onCommand(PcCommand.START, 120, "") },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.Red)) {
                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Text("2 jam")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onCommand(PcCommand.EXTEND, 60, "") }) {
                        Icon(Icons.Filled.Timer, null, Modifier.size(18.dp)); Text("+1 jam")
                    }
                    OutlinedButton(onClick = { onCommand(PcCommand.EXTEND, 120, "") }) {
                        Icon(Icons.Filled.Timer, null, Modifier.size(18.dp)); Text("+2 jam")
                    }
                    OutlinedButton(onClick = { onCommand(PcCommand.STOP, 0, "") }) {
                        Icon(Icons.Filled.Stop, null, Modifier.size(18.dp)); Text("Stop")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onCommand(PcCommand.LOCK, 0, "") }) {
                        Icon(Icons.Filled.Lock, null, Modifier.size(18.dp)); Text("Kunci")
                    }
                    OutlinedButton(onClick = { onCommand(PcCommand.UNLOCK, 0, "") }) {
                        Icon(Icons.Filled.LockOpen, null, Modifier.size(18.dp)); Text("Buka")
                    }
                }
                Text("Pindah sesi ke PC kosong:", color = Brand.Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allPcs.filter { it.status == "free" && it.id != pc.id }.forEach { target ->
                        OutlinedButton(onClick = {
                            moveTarget = target.name
                            onCommand(PcCommand.MOVE, 0, target.name)
                        }) {
                            Icon(Icons.Filled.SwapHoriz, null, Modifier.size(16.dp)); Text(target.name)
                        }
                    }
                }
                if (moveTarget.isNotBlank()) Text("Tujuan: $moveTarget", color = Brand.Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}

@ExperimentalGetImage
@Composable
fun QrScannerDialog(onDismiss: () -> Unit, onScanned: (String) -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) launcher.launch(Manifest.permission.CAMERA) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Brand.Surface,
        title = { Text("Scan QR ClovBilling Bridge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Arahkan kamera ke QR di PC kasir.", color = Brand.Muted)
                if (hasPermission) QrCameraPreview(onScanned)
                else Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                    Text("Izinkan kamera")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@ExperimentalGetImage
@Composable
fun QrCameraPreview(onScanned: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var done by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    Box(Modifier.fillMaxWidth().height(320.dp).background(Color.Black, RoundedCornerShape(16.dp))) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    val provider = future.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val scanner = BarcodeScanning.getClient()
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor) { proxy: ImageProxy ->
                        val media = proxy.image
                        if (media == null || done) {
                            proxy.close()
                        } else {
                            val image = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                            scanner.process(image)
                                .addOnSuccessListener { codes ->
                                    val raw = codes.firstOrNull()?.rawValue
                                    if (!raw.isNullOrBlank() && !done) {
                                        done = true
                                        onScanned(raw)
                                    }
                                }
                                .addOnCompleteListener { proxy.close() }
                        }
                    }
                    runCatching {
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis,
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
