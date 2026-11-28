package com.inspirepanel.ble

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inspirepanel.ble.ui.ControlScreen
import com.inspirepanel.ble.ui.DeviceListSheet
import com.inspirepanel.ble.ui.ScanScreen
import com.inspirepanel.ble.viewmodel.PanelViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: PanelViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    val permissions = rememberRequiredPermissions()
                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions(),
                    ) { result ->
                        viewModel.onPermissionsResult(result.values.all { it })
                    }

                    LaunchedEffect(Unit) {
                        val missing = permissions.filter {
                            ContextCompat.checkSelfPermission(this@MainActivity, it) !=
                                PackageManager.PERMISSION_GRANTED
                        }
                        if (missing.isEmpty()) {
                            viewModel.onPermissionsResult(true)
                        } else {
                            permissionLauncher.launch(missing.toTypedArray())
                        }
                    }

                    LaunchedEffect(Unit) {
                        viewModel.refreshBluetoothState()
                    }

                    when {
                        !state.permissionsGranted -> {
                            Text(
                                text = "Se necesitan permisos de Bluetooth para controlar el panel.",
                                modifier = Modifier.padding(24.dp),
                            )
                        }

                        state.needsOnboarding || state.forceScan -> {
                            ScanScreen(
                                scanning = state.scanning,
                                bluetoothEnabled = state.bluetoothEnabled,
                                results = state.scanResults,
                                canCancel = state.forceScan && state.devices.isNotEmpty(),
                                onRetryScan = viewModel::startScan,
                                onSelect = viewModel::associateScanned,
                                onCancel = viewModel::cancelAddDevice,
                            )
                        }

                        else -> {
                            ControlScreen(
                                state = state,
                                onPower = viewModel::setPower,
                                onBrightness = viewModel::setBrightness,
                                onHsChange = viewModel::setHueSaturation,
                                onWhite = viewModel::applyWhitePreset,
                                onOpenDevices = viewModel::openDeviceSheet,
                                onRetry = viewModel::retryConnect,
                            )
                        }
                    }

                    if (state.showDeviceSheet) {
                        DeviceListSheet(
                            devices = state.devices,
                            selectedAddress = state.selectedAddress,
                            onSelect = viewModel::selectDevice,
                            onRename = viewModel::beginRename,
                            onAddNew = viewModel::startAddDevice,
                            onDismiss = viewModel::closeDeviceSheet,
                        )
                    }

                    state.renameTarget?.let { target ->
                        RenameDialog(
                            initialName = target.name,
                            onDismiss = viewModel::cancelRename,
                            onConfirm = viewModel::confirmRename,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nombre del panel") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Nombre") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
private fun rememberRequiredPermissions(): List<String> = remember {
    buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.BLUETOOTH)
            add(Manifest.permission.BLUETOOTH_ADMIN)
        }
    }
}
