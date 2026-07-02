package com.example.smartmedication.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket

object WifiManager {

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _statusText = MutableStateFlow("未连接")
    val statusText: StateFlow<String> = _statusText

    private var serverSocket: ServerSocket? = null
    private var socket: Socket? = null
    private var outputStream: OutputStream? = null
    private var receiveThread: Thread? = null
    private var running = false

    fun startServer(onResult: (Boolean) -> Unit = {}) {
        if (running && socket?.isClosed == false) {
            CommLogManager.logSystem("已在运行")
            onResult(true)
            return
        }
        stop()
        running = true
        CommLogManager.logSystem("启动TCP Server …")
        _statusText.value = "启动中…"
        Thread {
            try {
                serverSocket = ServerSocket(8080)
                CommLogManager.logSystem("监听 :8080，等待ESP8266连接…")
                _statusText.value = "等待ESP8266…"
                socket = serverSocket!!.accept()
                outputStream = socket!!.getOutputStream()
                _isConnected.value = true
                _statusText.value = "已连接"
                CommLogManager.logSystem("ESP8266已连接 ✓")
                receiveThread = Thread { receiveData() }
                receiveThread?.start()
                onResult(true)
            } catch (e: Exception) {
                if (!running) return@Thread
                _isConnected.value = false
                running = false
                CommLogManager.logSystem("启动失败[${e.javaClass.simpleName}]: ${e.message}")
                _statusText.value = "启动失败"
                onResult(false)
            }
        }.start()
    }

    private fun receiveData() {
        try {
            val input = socket?.getInputStream() ?: return
            val buf = ByteArray(256)
            var len = input.read(buf)
            while (len != -1) {
                val s = String(buf, 0, len, Charsets.UTF_8)
                CommLogManager.logReceive(s, buf.copyOf(len).joinToString(" ") { "%02X".format(it) })
                len = input.read(buf)
            }
        } catch (_: Exception) {}
    }

    fun sendCommand(cmdChar: Char): Boolean {
        val name = when (cmdChar) {
            'F' -> "前进"; 'B' -> "后退"; 'L' -> "左转"; 'R' -> "右转"
            'l' -> "左平移"; 'r' -> "右平移"; 'S' -> "停止"
            '1' -> "送药-卧室"; '2' -> "送药-客厅"; '3' -> "送药-厨房"
            '4' -> "返回-卧室"; '5' -> "返回-客厅"; '6' -> "返回-厨房"
            else -> "指令"
        }
        CommLogManager.logSend("@$cmdChar  $name", "40 ${"%02X".format(cmdChar.code)}")
        for (attempt in 1..2) {
            val os = outputStream
            val s = socket
            if (os != null && s != null && !s.isClosed) {
                try {
                    os.write('@'.code)
                    os.write(cmdChar.code)
                    os.flush()
                    CommLogManager.logSystem("✅ 已发送 (第${attempt}次)")
                    return true
                } catch (_: Exception) {}
            }
            if (attempt == 1) {
                CommLogManager.logSystem("⏳ 等待连接…")
                try { Thread.sleep(2000) } catch (_: Exception) {}
            }
        }
        CommLogManager.logSystem("❌ 未连接,发送失败")
        return false
    }

    fun sendRaw(bytes: ByteArray): Boolean {
        val os = outputStream
        val s = socket
        if (os == null || s == null || s.isClosed) {
            CommLogManager.logSystem("❌ 未连接 (os=${os != null} s=${s != null} closed=${s?.isClosed})")
            return false
        }
        try {
            os.write(bytes)
            os.flush()
            return true
        } catch (e: Exception) {
            CommLogManager.logSystem("❌ 发送异常: ${e.javaClass.simpleName}: ${e.message}")
            return false
        }
    }

    fun getRouteTimeMs(cmdChar: Char): Long = when (cmdChar) {
        '1', '2' -> 5500L; '3' -> 9000L
        '4', '5' -> 5500L; '6' -> 9000L
        else -> 3000L
    }

    private fun stop() {
        running = false
        receiveThread?.interrupt()
        try { socket?.close() } catch (_: Exception) {}
        try { serverSocket?.close() } catch (_: Exception) {}
        socket = null; serverSocket = null; outputStream = null
        _isConnected.value = false
        _statusText.value = "未连接"
    }

    fun disconnect() { stop(); CommLogManager.logSystem("已断开") }

    fun simulateReceive(data: String) {
        CommLogManager.logReceive(data, data.toByteArray().joinToString(" ") { "%02X".format(it) })
    }

    fun startDemoMode() {
        CommLogManager.logSystem("=== WiFi调试控制台 ===")
        CommLogManager.logSystem("手机TCP Server :8080 ← ESP8266")
        CommLogManager.logSystem("协议: @+字符")
    }
}
