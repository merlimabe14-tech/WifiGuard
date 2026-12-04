package com.example.wifiguard.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.wifiguard.scanner.Device
import com.example.wifiguard.scanner.ScanEvent
import com.example.wifiguard.scanner.SubnetScanner
import com.example.wifiguard.scanner.ipToLong
import com.example.wifiguard.wifi.NetworkInfo
import com.example.wifiguard.wifi.WifiInfoProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val network: NetworkInfo? = null,
    val devices: List<Device> = emptyList(),
    val scanning: Boolean = false,
    val progress: Float = 0f,
    val message: String? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val wifi = WifiInfoProvider(app)
    private val scanner = SubnetScanner()
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var job: Job? = null

    fun refreshNetwork() {
        _state.update { it.copy(network = wifi.current()) }
    }

    fun startScan() {
        val net = wifi.current()
        if (net == null) {
            _state.update { it.copy(network = null, message = "Conéctate a una red Wi-Fi para escanear") }
            return
        }
        job?.cancel()
        _state.update {
            it.copy(network = net, devices = emptyList(), scanning = true, progress = 0f, message = null)
        }
        job = viewModelScope.launch {
            scanner.scan(net.ipAddress, net.prefixLength).collect { event ->
                when (event) {
                    is ScanEvent.Progress ->
                        _state.update { it.copy(progress = event.done.toFloat() / event.total) }
                    is ScanEvent.Found ->
                        _state.update {
                            it.copy(devices = (it.devices + event.device).sortedBy { d -> ipToLong(d.ip) })
                        }
                }
            }
            _state.update { it.copy(scanning = false, progress = 1f) }
        }
    }

    fun stopScan() {
        job?.cancel()
        _state.update { it.copy(scanning = false) }
    }
}
