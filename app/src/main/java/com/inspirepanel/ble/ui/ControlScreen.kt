package com.inspirepanel.ble.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inspirepanel.ble.ble.BleConnectionState
import com.inspirepanel.ble.viewmodel.PanelUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(
    state: PanelUiState,
    onPower: (Boolean) -> Unit,
    onBrightness: (Float) -> Unit,
    onHsChange: (Float, Float) -> Unit,
    onWhite: (Int) -> Unit,
    onOpenDevices: () -> Unit,
    onRetry: () -> Unit,
) {
    val title = state.selectedDevice?.name ?: "Panel"
    val connectionLabel = when (val c = state.connection) {
        is BleConnectionState.Connected -> "Conectado"
        BleConnectionState.Connecting -> "Conectando…"
        is BleConnectionState.Failed -> "Error: ${c.message}"
        BleConnectionState.Disconnected -> "Desconectado"
        BleConnectionState.Idle -> "Sin conexión"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, fontWeight = FontWeight.SemiBold)
                        Text(
                            connectionLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onPower(!state.isOn) }) {
                        Icon(
                            Icons.Outlined.PowerSettingsNew,
                            contentDescription = if (state.isOn) "Apagar" else "Encender",
                            tint = if (state.isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onOpenDevices) {
                        Icon(Icons.Outlined.Devices, contentDescription = "Dispositivos")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (state.connection !is BleConnectionState.Connected) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "No hay conexión activa con el panel.",
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = onRetry) { Text("Reintentar") }
                }
            }

            HsvColorWheel(
                hue = state.hue,
                saturation = state.saturation,
                onHsChange = onHsChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Color HSV", style = MaterialTheme.typography.titleMedium)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.hsv(state.hue, state.saturation, 1f)),
                )
            }

            Text("Blancos", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WhiteChip("2200K", onClick = { onWhite(2200) }, modifier = Modifier.weight(1f))
                WhiteChip("4000K", onClick = { onWhite(4000) }, modifier = Modifier.weight(1f))
                WhiteChip("6500K", onClick = { onWhite(6500) }, modifier = Modifier.weight(1f))
            }

            Text(
                text = "Brillo ${state.brightness.roundToInt()}%",
                style = MaterialTheme.typography.titleMedium,
            )
            Slider(
                value = state.brightness,
                onValueChange = onBrightness,
                valueRange = 1f..100f,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun WhiteChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        modifier = modifier,
    )
}
