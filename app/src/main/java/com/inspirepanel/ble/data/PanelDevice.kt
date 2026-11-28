package com.inspirepanel.ble.data

data class PanelDevice(
    val address: String,
    val name: String,
    val lastUsedAt: Long,
)
