package com.inspirepanel.ble.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.panelDataStore: DataStore<Preferences> by preferencesDataStore(name = "panels")

class DeviceStore(private val context: Context) {
    private val devicesKey = stringPreferencesKey("devices_json")
    private val lastUsedKey = stringPreferencesKey("last_used_address")

    val devices: Flow<List<PanelDevice>> = context.panelDataStore.data.map { prefs ->
        decodeDevices(prefs[devicesKey].orEmpty())
    }

    val lastUsedAddress: Flow<String?> = context.panelDataStore.data.map { prefs ->
        prefs[lastUsedKey]
    }

    suspend fun upsertDevice(device: PanelDevice) {
        context.panelDataStore.edit { prefs ->
            val current = decodeDevices(prefs[devicesKey].orEmpty()).toMutableList()
            val index = current.indexOfFirst { it.address.equals(device.address, ignoreCase = true) }
            if (index >= 0) {
                current[index] = device
            } else {
                current.add(device)
            }
            prefs[devicesKey] = encodeDevices(current)
            prefs[lastUsedKey] = device.address
        }
    }

    suspend fun renameDevice(address: String, name: String) {
        context.panelDataStore.edit { prefs ->
            val current = decodeDevices(prefs[devicesKey].orEmpty()).toMutableList()
            val index = current.indexOfFirst { it.address.equals(address, ignoreCase = true) }
            if (index >= 0) {
                current[index] = current[index].copy(name = name.trim().ifEmpty { current[index].name })
                prefs[devicesKey] = encodeDevices(current)
            }
        }
    }

    suspend fun markLastUsed(address: String) {
        context.panelDataStore.edit { prefs ->
            val current = decodeDevices(prefs[devicesKey].orEmpty()).toMutableList()
            val index = current.indexOfFirst { it.address.equals(address, ignoreCase = true) }
            if (index >= 0) {
                current[index] = current[index].copy(lastUsedAt = System.currentTimeMillis())
                prefs[devicesKey] = encodeDevices(current)
            }
            prefs[lastUsedKey] = address
        }
    }

    suspend fun removeDevice(address: String) {
        context.panelDataStore.edit { prefs ->
            val current = decodeDevices(prefs[devicesKey].orEmpty())
                .filterNot { it.address.equals(address, ignoreCase = true) }
            prefs[devicesKey] = encodeDevices(current)
            if (prefs[lastUsedKey].equals(address, ignoreCase = true)) {
                prefs[lastUsedKey] = current.maxByOrNull { it.lastUsedAt }?.address.orEmpty()
            }
        }
    }

    private fun decodeDevices(raw: String): List<PanelDevice> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        PanelDevice(
                            address = obj.getString("address"),
                            name = obj.getString("name"),
                            lastUsedAt = obj.optLong("lastUsedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeDevices(devices: List<PanelDevice>): String {
        val array = JSONArray()
        devices.forEach { device ->
            array.put(
                JSONObject()
                    .put("address", device.address)
                    .put("name", device.name)
                    .put("lastUsedAt", device.lastUsedAt),
            )
        }
        return array.toString()
    }
}
