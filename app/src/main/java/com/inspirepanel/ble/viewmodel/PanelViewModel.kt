package com.inspirepanel.ble.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.inspirepanel.ble.ble.BleConnectionState
import com.inspirepanel.ble.ble.BlePanelClient
import com.inspirepanel.ble.ble.GdanskProtocol
import com.inspirepanel.ble.ble.ScannedPanel
import com.inspirepanel.ble.data.DeviceStore
import com.inspirepanel.ble.data.PanelDevice
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PanelUiState(
    val devices: List<PanelDevice> = emptyList(),
    val lastUsedAddress: String? = null,
    val selectedAddress: String? = null,
    val connection: BleConnectionState = BleConnectionState.Idle,
    val scanning: Boolean = false,
    val scanResults: List<ScannedPanel> = emptyList(),
    val permissionsGranted: Boolean = false,
    val bluetoothEnabled: Boolean = true,
    val isOn: Boolean = true,
    val brightness: Float = 80f,
    val hue: Float = 30f,
    val saturation: Float = 0.8f,
    val showDeviceSheet: Boolean = false,
    val forceScan: Boolean = false,
    val renameTarget: PanelDevice? = null,
    val statusMessage: String? = null,
) {
    val selectedDevice: PanelDevice?
        get() = devices.firstOrNull { it.address.equals(selectedAddress, ignoreCase = true) }

    val needsOnboarding: Boolean
        get() = devices.isEmpty()
}

class PanelViewModel(application: Application) : AndroidViewModel(application) {
    private val store = DeviceStore(application)
    private val ble = BlePanelClient(application)

    private val _ui = MutableStateFlow(PanelUiState())
    val uiState: StateFlow<PanelUiState> = _ui.asStateFlow()

    private var scanJob: Job? = null
    private var brightnessJob: Job? = null
    private var colorJob: Job? = null
    private var bootstrapped = false

    init {
        viewModelScope.launch {
            combine(store.devices, store.lastUsedAddress, ble.connectionState) { devices, lastUsed, connection ->
                Triple(devices, lastUsed, connection)
            }.collect { (devices, lastUsed, connection) ->
                _ui.update {
                    it.copy(
                        devices = devices.sortedByDescending { d -> d.lastUsedAt },
                        lastUsedAddress = lastUsed?.ifBlank { null },
                        connection = connection,
                    )
                }
                if (!bootstrapped && _ui.value.permissionsGranted) {
                    bootstrapped = true
                    bootstrapConnection(devices, lastUsed)
                }
            }
        }
    }

    fun onPermissionsResult(granted: Boolean) {
        _ui.update { it.copy(permissionsGranted = granted) }
        if (granted) {
            _ui.update { it.copy(bluetoothEnabled = ble.isBluetoothEnabled()) }
            if (!bootstrapped) {
                bootstrapped = true
                val state = _ui.value
                bootstrapConnection(state.devices, state.lastUsedAddress)
            }
        }
    }

    fun refreshBluetoothState() {
        _ui.update { it.copy(bluetoothEnabled = ble.isBluetoothEnabled()) }
    }

    fun startScan() {
        if (!_ui.value.permissionsGranted || !ble.isBluetoothEnabled()) return
        scanJob?.cancel()
        _ui.update { it.copy(scanning = true, scanResults = emptyList(), statusMessage = null) }
        scanJob = viewModelScope.launch {
            try {
                ble.scanPanels().collect { results ->
                    _ui.update { it.copy(scanResults = results) }
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        scanning = false,
                        statusMessage = e.message ?: "Scan failed",
                    )
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _ui.update { it.copy(scanning = false) }
    }

    fun associateScanned(panel: ScannedPanel) {
        viewModelScope.launch {
            stopScan()
            val defaultName = panel.name?.takeIf { it.isNotBlank() }
                ?: "Panel ${panel.address.takeLast(5)}"
            val device = PanelDevice(
                address = panel.address,
                name = defaultName,
                lastUsedAt = System.currentTimeMillis(),
            )
            store.upsertDevice(device)
            _ui.update { it.copy(forceScan = false) }
            selectAndConnect(panel.address)
        }
    }

    fun startAddDevice() {
        _ui.update { it.copy(showDeviceSheet = false, forceScan = true) }
        startScan()
    }

    fun cancelAddDevice() {
        stopScan()
        _ui.update { it.copy(forceScan = false) }
    }

    fun selectDevice(address: String) {
        viewModelScope.launch {
            _ui.update { it.copy(showDeviceSheet = false) }
            store.markLastUsed(address)
            selectAndConnect(address)
        }
    }

    fun retryConnect() {
        val address = _ui.value.selectedAddress ?: _ui.value.lastUsedAddress ?: return
        selectAndConnect(address)
    }

    fun setPower(on: Boolean) {
        _ui.update { it.copy(isOn = on) }
        viewModelScope.launch {
            ensureWrite(GdanskProtocol.power(on))
        }
    }

    fun setBrightness(percent: Float) {
        _ui.update { it.copy(brightness = percent.coerceIn(1f, 100f)) }
        brightnessJob?.cancel()
        brightnessJob = viewModelScope.launch {
            delay(180)
            val state = _ui.value
            if (!state.isOn) {
                _ui.update { it.copy(isOn = true) }
                ensureWrite(GdanskProtocol.power(true))
            }
            ensureWrite(GdanskProtocol.brightness(state.brightness.toInt()))
        }
    }

    fun setHueSaturation(hue: Float, saturation: Float) {
        _ui.update { it.copy(hue = hue, saturation = saturation) }
        colorJob?.cancel()
        colorJob = viewModelScope.launch {
            delay(180)
            val state = _ui.value
            if (!state.isOn) {
                _ui.update { it.copy(isOn = true) }
                ensureWrite(GdanskProtocol.power(true))
            }
            ensureWrite(GdanskProtocol.hsColor(state.hue, state.saturation))
        }
    }

    fun applyWhitePreset(kelvin: Int) {
        viewModelScope.launch {
            val state = _ui.value
            if (!state.isOn) {
                _ui.update { it.copy(isOn = true) }
                ensureWrite(GdanskProtocol.power(true))
            }
            ensureWrite(GdanskProtocol.colorTemperature(kelvin))
        }
    }

    fun openDeviceSheet() {
        _ui.update { it.copy(showDeviceSheet = true) }
    }

    fun closeDeviceSheet() {
        _ui.update { it.copy(showDeviceSheet = false) }
    }

    fun beginRename(device: PanelDevice) {
        _ui.update { it.copy(renameTarget = device, showDeviceSheet = false) }
    }

    fun cancelRename() {
        _ui.update { it.copy(renameTarget = null) }
    }

    fun confirmRename(name: String) {
        val target = _ui.value.renameTarget ?: return
        viewModelScope.launch {
            store.renameDevice(target.address, name)
            _ui.update { it.copy(renameTarget = null) }
        }
    }

    fun clearStatus() {
        _ui.update { it.copy(statusMessage = null) }
    }

    private fun bootstrapConnection(devices: List<PanelDevice>, lastUsed: String?) {
        if (devices.isEmpty()) {
            startScan()
            return
        }
        val address = lastUsed
            ?.takeIf { addr -> devices.any { it.address.equals(addr, ignoreCase = true) } }
            ?: devices.maxByOrNull { it.lastUsedAt }?.address
        if (address != null) {
            selectAndConnect(address)
        }
    }

    private fun selectAndConnect(address: String) {
        _ui.update { it.copy(selectedAddress = address, statusMessage = null) }
        ble.connect(address)
        viewModelScope.launch { store.markLastUsed(address) }
    }

    private suspend fun ensureWrite(payload: ByteArray) {
        val ok = ble.writeCommand(payload)
        if (!ok) {
            _ui.update { it.copy(statusMessage = "Not connected") }
        }
    }

    override fun onCleared() {
        stopScan()
        ble.disconnect()
        super.onCleared()
    }
}
