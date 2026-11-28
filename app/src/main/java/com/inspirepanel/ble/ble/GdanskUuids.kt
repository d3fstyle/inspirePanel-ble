package com.inspirepanel.ble.ble

import java.util.UUID

object GdanskUuids {
    val SERVICE: UUID = UUID.fromString("0000a100-0000-1000-8000-00805f9b34fb")
    val COMMAND: UUID = UUID.fromString("0000A101-1115-1000-0001-617573746F6D")
    val NOTIFY: UUID = UUID.fromString("0000A102-1115-1000-0001-617573746F6D")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}
