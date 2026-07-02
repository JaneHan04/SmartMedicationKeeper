package com.example.smartmedication.ui.serial

import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.method.ScrollingMovementMethod
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.smartmedication.R
import com.example.smartmedication.ble.CommLogEntry
import com.example.smartmedication.ble.CommLogManager
import com.example.smartmedication.ble.WifiManager
import com.example.smartmedication.databinding.FragmentSerialBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SerialFragment : Fragment() {

    private var _binding: FragmentSerialBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSerialBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 底部发送区域避开导航栏
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            val d6 = (6 * resources.displayMetrics.density).toInt()
            binding.layoutSend.setPadding(d6, d6, d6, nav + d6)
            insets
        }

        // 强制按钮白色底（Material主题默认蓝色会覆盖XML设置）
        binding.btnConnect.backgroundTintList = android.content.res.ColorStateList.valueOf(0xFFFFFFFF.toInt())

        binding.textSerialLog.movementMethod = ScrollingMovementMethod()

        // 实时更新日志
        viewLifecycleOwner.lifecycleScope.launch {
            CommLogManager.logs.collectLatest { logs -> displayLogs(logs) }
        }

        // 实时更新WiFi状态
        viewLifecycleOwner.lifecycleScope.launch {
            WifiManager.statusText.collectLatest { status ->
                binding.textWifiStatus.text = status
                val c = WifiManager.isConnected.value
                binding.textWifiStatus.setTextColor(ContextCompat.getColor(requireContext(),
                    if (c) R.color.status_confirmed else R.color.status_missed))
                binding.btnConnect.text = if (c) "断开" else "启动服务"
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            WifiManager.isConnected.collectLatest { c ->
                binding.textWifiStatus.setTextColor(ContextCompat.getColor(requireContext(),
                    if (c) R.color.status_confirmed else R.color.status_missed))
                binding.btnConnect.text = if (c) "断开" else "启动服务"
            }
        }

        // 连接/断开按钮
        binding.btnConnect.setOnClickListener {
            if (WifiManager.isConnected.value) {
                WifiManager.disconnect()
            } else {
                WifiManager.startServer { success ->
                    activity?.runOnUiThread {
                        if (success) CommLogManager.logSystem("TCP Server已启动")
                        else CommLogManager.logSystem("启动失败，请确认已连ESP8266AP_test")
                    }
                }
            }
        }

        // 发送按钮
        binding.btnSend.setOnClickListener {
            val input = binding.editInput.text.toString().trim()
            if (input.isEmpty()) return@setOnClickListener

            val mode = when {
                binding.radioHex.isChecked -> "HEX"
                binding.radioUtf8.isChecked -> "UTF-8"
                else -> "ASCII"
            }

            val bytes = when (mode) {
                "HEX" -> parseHex(input)
                "UTF-8" -> input.toByteArray(Charsets.UTF_8)
                else -> input.toByteArray(Charsets.UTF_8)
            }
            if (bytes == null) {
                Toast.makeText(requireContext(), "HEX格式错误，请用空格分隔如: 40 31", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val hexStr = bytes.joinToString(" ") { "%02X".format(it) }
            CommLogManager.logSend(input, hexStr)
            binding.editInput.text.clear()
            Thread {
                val ok = WifiManager.sendRaw(bytes)
                if (!ok) {
                    activity?.runOnUiThread {
                        CommLogManager.logSystem("❌ 发送失败")
                    }
                }
            }.start()
        }

        // 快捷目的地按钮: 客厅=2 卧室=1 厨房=3 / 回=5,4,6
        binding.btnGo1.setOnClickListener { Thread { WifiManager.sendCommand('2') }.start() }
        binding.btnGo2.setOnClickListener { Thread { WifiManager.sendCommand('1') }.start() }
        binding.btnGo3.setOnClickListener { Thread { WifiManager.sendCommand('3') }.start() }
        binding.btnBack1.setOnClickListener { Thread { WifiManager.sendCommand('5') }.start() }
        binding.btnBack2.setOnClickListener { Thread { WifiManager.sendCommand('4') }.start() }
        binding.btnBack3.setOnClickListener { Thread { WifiManager.sendCommand('6') }.start() }

        // 清空按钮
        binding.btnClear.setOnClickListener { CommLogManager.clear() }

        CommLogManager.logSystem("=== WiFi调试控制台 ===")
        CommLogManager.logSystem("1. 手机连 ESP8266AP_test")
        CommLogManager.logSystem("2. 点「启动服务」→ 等待ESP8266连接")
        CommLogManager.logSystem("3. 输入框发指令（支持ASCII/HEX/UTF-8）")
    }

    private fun parseHex(input: String): ByteArray? {
        return try {
            input.split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .map { it.toInt(16).toByte() }
                .toByteArray()
        } catch (_: Exception) { null }
    }

    private fun displayLogs(logs: List<CommLogEntry>) {
        val sb = StringBuilder()
        logs.forEach { sb.append(formatEntry(it)).append("\n") }
        binding.textSerialLog.text = buildColoredText(sb.toString())
    }

    private fun formatEntry(entry: CommLogEntry): String {
        val prefix = when (entry.direction) {
            "发送" -> "[${entry.time}] >> "
            "接收" -> "[${entry.time}] << "
            else -> "[${entry.time}] ** "
        }
        val hex = if (entry.hex.isNotEmpty()) "  [$entry.hex]" else ""
        return "$prefix${entry.data}$hex"
    }

    private fun buildColoredText(text: String): SpannableString {
        val ss = SpannableString(text)
        val ctx = requireContext()
        var pos = 0
        text.split("\n").forEach { line ->
            if (line.isBlank()) { pos += 1; return@forEach }
            val color = when {
                line.contains(">> ") -> R.color.primary_blue
                line.contains("<< ") -> R.color.status_confirmed
                else -> R.color.text_secondary
            }
            ss.setSpan(ForegroundColorSpan(ContextCompat.getColor(ctx, color)),
                pos, pos + line.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            pos += line.length + 1
        }
        return ss
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
