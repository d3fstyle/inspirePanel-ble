package com.inspirepanel.ble.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class ScannedPanel(
    val address: String,
    val name: String?,
    val rssi: Int,
)

sealed class BleConnectionState {
    data object Idle : BleConnectionState()
    data object Connecting : BleConnectionState()
    data class Connected(val address: String) : BleConnectionState()
    data class Failed(val message: String) : BleConnectionState()
    data object Disconnected : BleConnectionState()
}

@SuppressLint("MissingPermission")
class BlePanelClient(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager.adapter

    private val _connectionState = MutableStateFlow<BleConnectionState>(BleConnectionState.Idle)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var commandCharacteristic: BluetoothGattCharacteristic? = null
    private val writeMutex = Mutex()
    private var connectedAddress: String? = null

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun scanPanels(): Flow<List<ScannedPanel>> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth LE scanner unavailable"))
            return@callbackFlow
        }

        val found = ConcurrentHashMap<String, ScannedPanel>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val address = device.address ?: return
                val name = result.scanRecord?.deviceName ?: device.name
                found[address] = ScannedPanel(address, name, result.rssi)
                trySend(found.values.sortedByDescending { it.rssi })
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("BLE scan failed: $errorCode"))
            }
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(GdanskUuids.SERVICE))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanner.startScan(listOf(filter), settings, callback)
        awaitClose {
            runCatching { scanner.stopScan(callback) }
        }
    }

    fun connect(address: String) {
        scope.launch {
            disconnectInternal()
            val device = adapter?.getRemoteDevice(address)
            if (device == null) {
                _connectionState.value = BleConnectionState.Failed("Device not found")
                return@launch
            }
            _connectionState.value = BleConnectionState.Connecting
            connectedAddress = address
            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                @Suppress("DEPRECATION")
                device.connectGatt(appContext, false, gattCallback)
            }
        }
    }

    fun disconnect() {
        scope.launch { disconnectInternal() }
    }

    suspend fun writeCommand(payload: ByteArray): Boolean = writeMutex.withLock {
        val bluetoothGatt = gatt
        val characteristic = commandCharacteristic
        if (bluetoothGatt == null || characteristic == null) return false
        return withContext(Dispatchers.Main) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                bluetoothGatt.writeCharacteristic(
                    characteristic,
                    payload,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                ) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                bluetoothGatt.writeCharacteristic(characteristic)
            }
        }.also {
            // Give the stack a beat between writes.
            delay(40)
        }
    }

    private suspend fun disconnectInternal() {
        writeMutex.withLock {
            commandCharacteristic = null
            gatt?.let { g ->
                runCatching { g.disconnect() }
                runCatching { g.close() }
            }
            gatt = null
            connectedAddress = null
            if (_connectionState.value !is BleConnectionState.Failed) {
                _connectionState.value = BleConnectionState.Disconnected
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = BleConnectionState.Failed("Connection status $status")
                scope.launch { disconnectInternal() }
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> gatt.discoverServices()
                BluetoothProfile.STATE_DISCONNECTED -> {
                    _connectionState.value = BleConnectionState.Disconnected
                    scope.launch { disconnectInternal() }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = BleConnectionState.Failed("Service discovery failed")
                return
            }
            val service = gatt.getService(GdanskUuids.SERVICE)
                ?: gatt.services.firstOrNull { svc ->
                    svc.characteristics.any { it.uuid == GdanskUuids.COMMAND }
                }
            val command = service?.getCharacteristic(GdanskUuids.COMMAND)
                ?: gatt.services.asSequence()
                    .flatMap { it.characteristics.asSequence() }
                    .firstOrNull { it.uuid == GdanskUuids.COMMAND }

            if (command == null) {
                _connectionState.value = BleConnectionState.Failed("Command characteristic missing")
                return
            }
            commandCharacteristic = command

            val notify = service?.getCharacteristic(GdanskUuids.NOTIFY)
                ?: gatt.services.asSequence()
                    .flatMap { it.characteristics.asSequence() }
                    .firstOrNull { it.uuid == GdanskUuids.NOTIFY }

            if (notify != null) {
                gatt.setCharacteristicNotification(notify, true)
                val cccd = notify.getDescriptor(GdanskUuids.CCCD)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                }
            }

            val address = connectedAddress
            if (address != null) {
                _connectionState.value = BleConnectionState.Connected(address)
            }
        }
    }
}
