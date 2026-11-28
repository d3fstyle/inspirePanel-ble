package com.inspirepanel.ble.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inspirepanel.ble.ble.ScannedPanel

@Composable
fun ScanScreen(
    scanning: Boolean,
    bluetoothEnabled: Boolean,
    results: List<ScannedPanel>,
    canCancel: Boolean = false,
    onRetryScan: () -> Unit,
    onSelect: (ScannedPanel) -> Unit,
    onCancel: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Buscar panel Inspire",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Acerca el teléfono al panel GDANSK y selecciónalo cuando aparezca.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!bluetoothEnabled) {
            Text(
                text = "Activa el Bluetooth para continuar.",
                color = MaterialTheme.colorScheme.error,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (scanning) {
                CircularProgressIndicator()
                Text("Escaneando…")
            } else {
                Button(onClick = onRetryScan) { Text("Volver a escanear") }
            }
            if (canCancel) {
                Button(onClick = onCancel) { Text("Cancelar") }
            }
        }

        if (results.isEmpty() && scanning) {
            Text(
                text = "Aún no hay resultados. El panel debe estar encendido.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(results, key = { it.address }) { panel ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(panel) }
                        .padding(vertical = 14.dp),
                ) {
                    Text(
                        text = panel.name ?: "Panel desconocido",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${panel.address}  ·  ${panel.rssi} dBm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
            }
        }
    }
}
