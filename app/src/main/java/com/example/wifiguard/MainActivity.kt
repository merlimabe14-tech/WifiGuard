package com.example.wifiguard

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.wifiguard.scanner.Device
import com.example.wifiguard.ui.MainViewModel
import com.example.wifiguard.wifi.NetworkInfo

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { WifiGuardScreen(vm) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiGuardScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) vm.refreshNetwork()
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) vm.refreshNetwork()
        else launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    Scaffold(topBar = { TopAppBar(title = { Text("WifiGuard") }) }) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NetworkCard(state.network)

            Button(
                onClick = { if (state.scanning) vm.stopScan() else vm.startScan() },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.scanning) "Detener" else "Escanear red") }

            if (state.scanning) {
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Text("Dispositivos encontrados: ${state.devices.size}", style = MaterialTheme.typography.titleMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.devices, key = { it.ip }) { DeviceRow(it, gateway = state.network?.gateway) }
            }
        }
    }
}

@Composable
private fun NetworkCard(n: NetworkInfo?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (n == null) {
                Text("Sin conexión Wi-Fi")
            } else {
                Text(n.ssid, style = MaterialTheme.typography.titleLarge)
                Text("Señal: ${n.rssi} dBm · Velocidad de enlace: ${n.linkSpeedMbps} Mbps")
                Text("Banda: ${n.band} · Canal ${n.channel} (${n.frequencyMhz} MHz)")
                Text("IP: ${n.ipAddress}/${n.prefixLength} · Router: ${n.gateway ?: "?"}")
            }
        }
    }
}

@Composable
private fun DeviceRow(d: Device, gateway: String?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            val tag = if (d.ip == gateway) "  (router)" else ""
            Text("${d.ip}$tag", style = MaterialTheme.typography.titleMedium)
            d.hostName?.let { Text(it) }
            Text(
                "Latencia ~${d.latencyMs} ms · Puertos abiertos: " +
                    if (d.openPorts.isEmpty()) "ninguno" else d.openPorts.joinToString()
            )
        }
    }
}
