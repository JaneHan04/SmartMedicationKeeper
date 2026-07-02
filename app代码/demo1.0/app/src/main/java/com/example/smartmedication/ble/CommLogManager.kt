package com.example.smartmedication.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class CommLogEntry(
    val time: String,
    val direction: String,  // "发送" "接收" "系统"
    val data: String,
    val hex: String = ""
)

object CommLogManager {
    private val _logs = MutableStateFlow<List<CommLogEntry>>(emptyList())
    val logs: StateFlow<List<CommLogEntry>> = _logs

    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    private const val MAX_LOGS = 500

    fun logSend(data: String, hex: String = "") = addLog(CommLogEntry(LocalDateTime.now().format(timeFormat), "发送", data, hex))
    fun logReceive(data: String, hex: String = "") = addLog(CommLogEntry(LocalDateTime.now().format(timeFormat), "接收", data, hex))
    fun logSystem(msg: String) = addLog(CommLogEntry(LocalDateTime.now().format(timeFormat), "系统", msg))

    fun clear() { _logs.value = emptyList() }

    private fun addLog(entry: CommLogEntry) {
        val list = _logs.value.toMutableList()
        list.add(entry)
        if (list.size > MAX_LOGS) list.removeAt(0)
        _logs.value = list
    }
}
