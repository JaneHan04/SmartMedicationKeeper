package com.example.smartmedication.ble

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.SupplicantState
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.smartmedication.R

/**
 * WiFi连接启动弹窗
 * 用户必须在进入App前同意连接ESP8266小车WiFi
 */
object WifiConnectDialog {

    private const val ESP8266_SSID = "ESP8266AP_test"
    const val ESP8266_PASS = "12345678"
    private const val TCP_PORT = 8080

    private var currentDialog: android.app.Dialog? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var wifiReceiver: BroadcastReceiver? = null

    fun show(activity: Activity, onConnected: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) return
        val ctx = activity

        // ===== 头部：蓝色置顶 + 白字居中 =====
        val header = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF2196F3.toInt())
            setPadding(20, 18, 20, 18)
            addView(TextView(ctx).apply {
                text = "WiFi连接"
                textSize = 17f
                setTextColor(0xFFFFFFFF.toInt())
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
        }

        // ===== 内容区 =====
        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 20)
            addView(TextView(ctx).apply {
                text = "使用App需要连接小车WiFi"
                textSize = 15f
                setTextColor(0xFF333333.toInt())
                gravity = Gravity.CENTER
            })
            addView(TextView(ctx).apply {
                text = ESP8266_SSID
                textSize = 20f
                setTextColor(0xFF1565C0.toInt())
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, 16, 0, 6)
            })
            addView(TextView(ctx).apply {
                text = "密码：$ESP8266_PASS"
                textSize = 13f
                setTextColor(0xFF757575.toInt())
                gravity = Gravity.CENTER
            })
            addView(TextView(ctx).apply {
                text = "连接后小车将通过TCP与手机通信"
                textSize = 12f
                setTextColor(0xFF9E9E9E.toInt())
                gravity = Gravity.CENTER
                setPadding(0, 12, 0, 0)
            })
        }

        // ===== 按钮区 =====
        val buttons = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(28, 0, 28, 20)

            addView(Button(ctx).apply {
                text = "不同意"
                setTextColor(0xFF9E9E9E.toInt())
                textSize = 15f
                setBackgroundColor(0x00000000.toInt())
                setOnClickListener {
                    currentDialog?.dismiss()
                    activity.finishAffinity()
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            addView(Button(ctx).apply {
                text = "同意"
                setTextColor(0xFF2196F3.toInt())
                setTypeface(null, Typeface.BOLD)
                textSize = 15f
                setBackgroundColor(0x00000000.toInt())
                setOnClickListener {
                    currentDialog?.dismiss()
                    // 在主线程执行WiFi连接
                    doConnect(activity, onConnected)
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(body)
            addView(buttons)
        }

        currentDialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
            .setView(root)
            .setCancelable(false)
            .create()

        currentDialog?.show()
        currentDialog?.window?.apply {
            setBackgroundDrawableResource(R.drawable.bg_dialog_rounded)
            val lp = attributes
            lp.width = (ctx.resources.displayMetrics.widthPixels * 0.87).toInt()
            attributes = lp
        }
    }

    /** 静默连接WiFi并启动TCP服务器（第二次进入App时使用，不弹窗） */
    fun startWifiAndServer(activity: Activity) {
        Thread {
            doConnect(activity) { }
        }.start()
    }

    private fun doConnect(activity: Activity, onConnected: () -> Unit) {
        val wifiManager = activity.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager

        // 已连小车WiFi → 直接进入
        val curSsid = wifiManager.connectionInfo?.ssid?.replace("\"", "") ?: ""
        if (curSsid == ESP8266_SSID) {
            CommLogManager.logSystem("已连接 $ESP8266_SSID，跳过")
            startTcpThenGo(activity, onConnected)
            return
        }

        // 开启WiFi
        if (!wifiManager.isWifiEnabled) {
            CommLogManager.logSystem("WiFi关闭，正在开启…")
            wifiManager.isWifiEnabled = true
        }

        // 断开当前WiFi
        if (curSsid.isNotEmpty() && curSsid != "<unknown ssid>") {
            CommLogManager.logSystem("断开当前WiFi: $curSsid")
            wifiManager.disconnect()
        }

        // 清除之前保存的ESP8266配置（避免残留错误密码）
        removeExistingConfig(wifiManager)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ : WifiNetworkSpecifier（弹出系统连接对话框）
            connectViaSpecifier(activity, wifiManager) { success ->
                if (success) startTcpThenGo(activity, onConnected)
                else fallbackToSettings(activity, onConnected)
            }
        } else {
            // Android 9- : 传统WifiManager API
            connectViaConfig(activity, wifiManager) { success ->
                if (success) startTcpThenGo(activity, onConnected)
                else fallbackToSettings(activity, onConnected)
            }
        }
    }

    /** 清除旧的ESP8266 WiFi配置 */
    private fun removeExistingConfig(wifiManager: android.net.wifi.WifiManager) {
        try {
            val list = wifiManager.configuredNetworks
            list?.forEach { config ->
                if (config.SSID?.contains(ESP8266_SSID) == true) {
                    wifiManager.removeNetwork(config.networkId)
                    CommLogManager.logSystem("清除旧WiFi配置: ${config.SSID}")
                }
            }
            wifiManager.saveConfiguration()
        } catch (_: Exception) {}
    }

    /** Android 10+ 连接 */
    private fun connectViaSpecifier(ctx: Context, wifiManager: android.net.wifi.WifiManager, onResult: (Boolean) -> Unit) {
        CommLogManager.logSystem("使用WifiNetworkSpecifier连接 $ESP8266_SSID…")
        try {
            val specifier = WifiNetworkSpecifier.Builder()
                .setSsid(ESP8266_SSID)
                .setWpa2Passphrase(ESP8266_PASS)
                .setIsHiddenSsid(false)
                .build()
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .setNetworkSpecifier(specifier)
                .build()

            val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

            // 取消之前的callback
            networkCallback?.let { try { cm.unregisterNetworkCallback(it) } catch (_: Exception) {} }

            var done = false
            networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (done) return; done = true
                    CommLogManager.logSystem("✅ WiFi已连接: $ESP8266_SSID")
                    cm.bindProcessToNetwork(network)
                    onResult(true)
                }
                override fun onUnavailable() {
                    if (done) return; done = true
                    CommLogManager.logSystem("❌ WifiNetworkSpecifier连接失败")
                    onResult(false)
                }
                override fun onLost(network: Network) {
                    CommLogManager.logSystem("WiFi连接丢失")
                }
            }
            cm.requestNetwork(request, networkCallback!!)

            // 10秒超时
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (!done) {
                    done = true
                    val ssid = wifiManager.connectionInfo?.ssid?.replace("\"", "") ?: ""
                    if (ssid == ESP8266_SSID) {
                        CommLogManager.logSystem("✅ WiFi已连接(超时检查)")
                        onResult(true)
                    } else {
                        CommLogManager.logSystem("⏰ WiFi连接超时, 当前: $ssid")
                        onResult(false)
                    }
                }
            }, 10000)
        } catch (e: Exception) {
            CommLogManager.logSystem("异常: ${e.message}")
            onResult(false)
        }
    }

    /** Android 9以下连接 */
    private fun connectViaConfig(ctx: Context, wifiManager: android.net.wifi.WifiManager, onResult: (Boolean) -> Unit) {
        CommLogManager.logSystem("使用传统API连接 $ESP8266_SSID…")
        Thread {
            try {
                val config = WifiConfiguration().apply {
                    SSID = "\"$ESP8266_SSID\""
                    preSharedKey = "\"$ESP8266_PASS\""
                    allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                }
                val netId = wifiManager.addNetwork(config)
                if (netId == -1) {
                    CommLogManager.logSystem("添加网络配置失败")
                    onResult(false); return@Thread
                }
                wifiManager.disconnect()
                Thread.sleep(300)
                wifiManager.enableNetwork(netId, true)
                wifiManager.reconnect()
                CommLogManager.logSystem("已发送连接请求")

                // 等待连接
                var tries = 0
                while (tries < 20) {
                    Thread.sleep(500)
                    val ssid = wifiManager.connectionInfo?.ssid?.replace("\"", "") ?: ""
                    val state = wifiManager.connectionInfo?.supplicantState
                    if (ssid == ESP8266_SSID && state == SupplicantState.COMPLETED) {
                        CommLogManager.logSystem("✅ WiFi连接成功")
                        onResult(true); return@Thread
                    }
                    tries++
                }
                CommLogManager.logSystem("连接超时")
                onResult(false)
            } catch (e: Exception) {
                CommLogManager.logSystem("异常: ${e.message}")
                onResult(false)
            }
        }.start()
    }

    /** 启动TCP服务器然后进入App */
    private fun startTcpThenGo(activity: Activity, onConnected: () -> Unit) {
        CommLogManager.logSystem("启动TCP Server…")
        WifiManager.startServer { _ -> }
        activity.runOnUiThread { onConnected() }
    }

    /** 兜底：打开WiFi设置页面让用户手动连接 */
    private fun fallbackToSettings(activity: Activity, onConnected: () -> Unit) {
        CommLogManager.logSystem("自动连接失败，打开WiFi设置…")
        activity.runOnUiThread {
            Toast.makeText(activity, "请手动连接 $ESP8266_SSID\n密码: $ESP8266_PASS", Toast.LENGTH_LONG).show()
            try {
                activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            } catch (_: Exception) {}
            // 不管怎样都进入App
            onConnected()
        }
    }
}
