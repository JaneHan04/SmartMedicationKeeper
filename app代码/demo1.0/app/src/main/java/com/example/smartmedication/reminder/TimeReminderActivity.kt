package com.example.smartmedication.reminder

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import com.example.smartmedication.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.smartmedication.ble.CommLogManager
import com.example.smartmedication.ble.WifiManager
import com.example.smartmedication.data.model.MedicationRecord
import com.example.smartmedication.data.model.RecordStatus
import com.example.smartmedication.data.repository.PlanRepository
import com.example.smartmedication.data.repository.RecordRepository
import com.example.smartmedication.databinding.ActivityTimeReminderBinding
import java.time.LocalDateTime

/**
 * 到点提醒页面 — 三按钮：送药 / 延后十分钟 / 不服药
 * 通过WiFi TCP Server向小车发送指令
 */
class TimeReminderActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTimeReminderBinding
    private var planId: String = ""
    private var drugIndex: Int = 0
    private var requestCode: Int = 0
    private var snoozeCount: Int = 0
    private var countdownTimer: CountDownTimer? = null

    /** 目的地→指令码映射 (@前缀+ASCII命令) */
    private val destToGoCmd = mapOf(
        "卧室" to '1',
        "客厅" to '2',
        "厨房" to '3'
    )

    /** 目的地→返回指令码映射 */
    private val destToBackCmd = mapOf(
        "卧室" to '4',
        "客厅" to '5',
        "厨房" to '6'
    )

    // ESP8266 WiFi 热点信息
    companion object {
        const val ESP8266_SSID = "ESP8266AP_test"
        const val ESP8266_PASS = "12345678"
        const val TCP_PORT = 8080
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTimeReminderBinding.inflate(layoutInflater)
        setContentView(binding.root)

        planId = intent.getStringExtra("plan_id") ?: ""
        drugIndex = intent.getIntExtra("drug_index", 0)
        requestCode = intent.getIntExtra("request_code", 0)

        val plan = PlanRepository.plans.value.find { it.id == planId }
        if (plan == null || drugIndex >= plan.drugs.size) { finish(); return }
        val drug = plan.drugs[drugIndex]

        // 显示药品信息
        binding.textDrugName.text = drug.name
        binding.textDrugDose.text = "${drug.dose}/次 · 槽位${drug.slot}号"
        val planInfo = if (drug.note.isNotEmpty()) "${plan.name} | 备注：${drug.note}" else plan.name
        binding.textPlanName.text = planInfo

        vibrate()

        // 按钮事件
        binding.btnDispense.setOnClickListener { onDispense(plan) }
        binding.btnSnooze.setOnClickListener { onSnooze(plan) }
        binding.btnSkip.setOnClickListener { onSkip(plan) }

        // 1分钟倒计时
        startCountdown(plan)
    }

    private fun playDingdong() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        android.media.MediaPlayer().apply {
            setDataSource(this@TimeReminderActivity, uri)
            setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build())
            setOnPreparedListener { start() }
            setOnCompletionListener { release() }
            prepareAsync()
        }
    }

    private fun playAlarm() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        android.media.MediaPlayer().apply {
            setDataSource(this@TimeReminderActivity, uri)
            setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
            setOnPreparedListener { start() }
            setOnCompletionListener { release() }
            prepareAsync()
        }
    }

    private fun vibrate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            vibrator.vibrate(300)
        }
    }

    private var reminderAudioCount = 0
    private var isFirstReminder = true

    private fun startCountdown(plan: com.example.smartmedication.data.model.MedicationPlan) {
        reminderAudioCount = 0
        isFirstReminder = true
        val isVoiceMode = SoundPrefs.getSoundType(this) == "tts"
        countdownTimer = object : CountDownTimer(60_000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                binding.textCountdown.text = "${millisUntilFinished / 1000}秒后将再次提醒"
                if (isVoiceMode) {
                    val elapsed = 60_000 - millisUntilFinished
                    if (reminderAudioCount == 0 && elapsed >= 0) {
                        reminderAudioCount = 1
                        playFirstReminderAudio()
                    } else if (reminderAudioCount < 3 && elapsed >= reminderAudioCount * 20_000) {
                        reminderAudioCount++
                        playFirstReminderAudio()
                    }
                } else if (reminderAudioCount == 0) {
                    reminderAudioCount = 1
                    playFirstReminderAudio()
                }
            }
            override fun onFinish() {
                if (!isVoiceMode) playFirstReminderAudio()
                vibrate()
                binding.textCountdown.text = "请尽快处理！1分钟后自动标记为未确认"
                startMissedTimer(plan)
            }
        }.start()
    }

    private fun startMissedTimer(plan: com.example.smartmedication.data.model.MedicationPlan) {
        countdownTimer?.cancel()
        reminderAudioCount = 0
        isFirstReminder = false
        val isVoiceMode = SoundPrefs.getSoundType(this) == "tts"
        countdownTimer = object : CountDownTimer(60_000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                binding.textCountdown.text = "${millisUntilFinished / 1000}秒后自动标记为未确认"
                if (isVoiceMode) {
                    val elapsed = 60_000 - millisUntilFinished
                    if (reminderAudioCount < 3 && elapsed >= reminderAudioCount * 20_000) {
                        reminderAudioCount++
                        playSecondReminderAudio()
                    }
                }
            }
            override fun onFinish() {
                val drug = plan.drugs[drugIndex]
                RecordRepository.add(MedicationRecord(
                    time = LocalDateTime.now().toString(),
                    drugs = listOf(drug.name), doses = listOf(drug.dose),
                    planId = plan.id, status = RecordStatus.MISSED, note = "超时未确认"
                ))
                Toast.makeText(this@TimeReminderActivity, "已自动标记为未确认", Toast.LENGTH_SHORT).show()
                finish()
            }
        }.start()
    }

    private fun playFirstReminderAudio() {
        if (SoundPrefs.getSoundType(this) == "tts")
            android.media.MediaPlayer.create(this, R.raw.chiyaole)?.start()
        else if (SoundPrefs.getSoundType(this) == "alarm")
            playAlarm()
        else playDingdong()
    }

    private fun playSecondReminderAudio() {
        if (SoundPrefs.getSoundType(this) == "tts")
            android.media.MediaPlayer.create(this, R.raw.kuaichiyao)?.start()
        else if (SoundPrefs.getSoundType(this) == "alarm")
            playAlarm()
        else playDingdong()
    }

    /**
     * 送药按钮 → 选择目的地 → 发送WiFi指令 → 等待到达 → 服药确认 → 小车归位
     */
    private fun onDispense(plan: com.example.smartmedication.data.model.MedicationPlan) {
        val drug = plan.drugs[drugIndex]

        // 直接弹目的地选择，发指令时再检查连接
        showDestinationDialog(plan, drug)
    }

    private fun showDestinationDialog(
        plan: com.example.smartmedication.data.model.MedicationPlan,
        drug: com.example.smartmedication.data.model.DrugInfo
    ) {
        val destinations = arrayOf("🏠 客厅", "🛏 卧室", "🍳 厨房")
        MaterialAlertDialogBuilder(this)
            .setTitle("选择送药目的地")
            .setItems(destinations) { _, which ->
                countdownTimer?.cancel()
                val name = arrayOf("客厅", "卧室", "厨房")[which]
                val cmdChar = destToGoCmd[name] ?: '1'

                CommLogManager.logSystem("用户选择目的地：$name")
                CommLogManager.logSystem("发送指令: @$cmdChar → 小车出发 → $name")

                RecordRepository.add(MedicationRecord(
                    time = LocalDateTime.now().toString(),
                    drugs = listOf(drug.name), doses = listOf(drug.dose),
                    planId = plan.id, status = RecordStatus.DISPENSED,
                    note = "送药至$name"
                ))

                Thread {
                    val sent = WifiManager.sendCommand(cmdChar)
                    runOnUiThread {
                        if (!sent) {
                            Toast.makeText(this@TimeReminderActivity, "⚠ 小车未连接！\n请先按Key1重试", Toast.LENGTH_LONG).show()
                            return@runOnUiThread
                        }
                        showDeliveryProgress(plan, drug, name, cmdChar)
                    }
                }.start()
            }
            .setNegativeButton("返回") { _, _ -> }
            .show()
    }

    /**
     * 小车行进进度弹窗
     * 根据路线时间等待，到达后自动弹出服药确认
     */
    private fun showDeliveryProgress(
        plan: com.example.smartmedication.data.model.MedicationPlan,
        drug: com.example.smartmedication.data.model.DrugInfo,
        destination: String,
        cmdChar: Char
    ) {
        val routeTimeMs = WifiManager.getRouteTimeMs(cmdChar)
        val routeTimeSec = routeTimeMs / 1000

        // 进度弹窗布局
        val progressView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 32)
            gravity = Gravity.CENTER
            addView(TextView(this@TimeReminderActivity).apply {
                text = "🚗 小车送药中…"
                textSize = 18f; gravity = Gravity.CENTER
                setTextColor(0xFF333333.toInt())
            })
            addView(TextView(this@TimeReminderActivity).apply {
                text = "目的地：$destination"
                textSize = 14f; gravity = Gravity.CENTER
                setTextColor(0xFF666666.toInt()); setPadding(0, 12, 0, 0)
            })
            addView(TextView(this@TimeReminderActivity).apply {
                text = "药品：${drug.name} ${drug.dose}"
                textSize = 13f; gravity = Gravity.CENTER
                setTextColor(0xFF999999.toInt()); setPadding(0, 4, 0, 0)
            })
            addView(TextView(this@TimeReminderActivity).apply {
                text = "预计等待 ${routeTimeSec}秒…"
                textSize = 12f; gravity = Gravity.CENTER
                setTextColor(0xFFBBBBBB.toInt()); setPadding(0, 16, 0, 0)
            })
        }

        val progressDialog = MaterialAlertDialogBuilder(this)
            .setView(progressView)
            .setCancelable(false)
            .create()
        progressDialog.show()

        CommLogManager.logSystem("小车行进中 → $destination (预计${routeTimeSec}s)")

        // 等待路线时间后小车到达
        android.os.Handler(mainLooper).postDelayed({
            progressDialog.dismiss()
            CommLogManager.logReceive("RPT_ARRIVED", "小车已到达目的地（$destination）")

            // 播放到达提示音 + 震动
            android.media.MediaPlayer.create(this@TimeReminderActivity, R.raw.arrived)?.start()
            vibrate()

            // 弹出服药确认弹窗
            showTakeConfirm(plan, drug, destination)
        }, routeTimeMs)
    }

    /**
     * 服药确认弹窗（已到达目的地后显示）
     */
    private fun showTakeConfirm(
        plan: com.example.smartmedication.data.model.MedicationPlan,
        drug: com.example.smartmedication.data.model.DrugInfo,
        destination: String
    ) {
        fun Int.dp() = (this * resources.displayMetrics.density).toInt()
        val pad = 24.dp()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(pad, 16.dp(), pad, 16.dp())
        }

        // 上半：左信息 + 右图片
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val infoView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        infoView.addView(TextView(this).apply {
            text = drug.name; textSize = 19f; setTextColor(0xFF333333.toInt())
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        infoView.addView(TextView(this).apply {
            text = "${drug.dose}/次  ·  槽位${drug.slot}号"; textSize = 15f
            setTextColor(0xFF666666.toInt()); setPadding(0, 5.dp(), 0, 0)
        })
        if (drug.note.isNotEmpty()) infoView.addView(TextView(this).apply {
            text = "备注：${drug.note}"; textSize = 14f
            setTextColor(0xFF999999.toInt()); setPadding(0, 3.dp(), 0, 0)
        })

        val imgView = android.widget.ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(80.dp(), 80.dp())
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            if (drug.imagePath.startsWith("preset_")) {
                val resId = when (drug.imagePath) {
                    "preset_blue" -> R.drawable.ic_pill_blue
                    "preset_green" -> R.drawable.ic_pill_green
                    "preset_orange" -> R.drawable.ic_pill_orange
                    "preset_purple" -> R.drawable.ic_pill_purple
                    else -> R.drawable.ic_pill_red
                }
                setImageResource(resId)
            } else if (drug.imagePath.isNotEmpty() && java.io.File(drug.imagePath).exists()) {
                setImageURI(android.net.Uri.fromFile(java.io.File(drug.imagePath)))
            } else setImageResource(R.drawable.ic_pill_red)
        }

        topRow.addView(infoView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(imgView)
        content.addView(topRow)

        content.addView(TextView(this).apply {
            text = "小车已到达，请取药并确认已服药"
            textSize = 13f; setTextColor(0xFF2196F3.toInt())
            setPadding(0, 12.dp(), 0, 0)
        })

        MaterialAlertDialogBuilder(this)
            .setTitle("请取药确认")
            .setView(content)
            .setPositiveButton("已服药") { _, _ ->
                // 二次确认
                MaterialAlertDialogBuilder(this)
                    .setTitle("确认服药")
                    .setMessage("确定已服用 ${drug.name} ${drug.dose} 吗？\n\n确认后小车将自动返回起始地")
                    .setPositiveButton("确认") { _, _ ->
                        // 记录已服药
                        RecordRepository.add(MedicationRecord(
                            time = LocalDateTime.now().toString(),
                            drugs = listOf(drug.name), doses = listOf(drug.dose),
                            planId = plan.id, status = RecordStatus.CONFIRMED,
                            note = "用户确认已服药"
                        ))

                        CommLogManager.logSystem("用户已确认服药")

                        // 发送返回指令
                        val backCmd = destToBackCmd[destination] ?: '4'
                        val backTimeMs = WifiManager.getRouteTimeMs(backCmd)
                        val backTimeSec = backTimeMs / 1000

                        CommLogManager.logSystem("发送返回指令: @$backCmd → 小车归位中…")
                        Thread {
                            val backSent = WifiManager.sendCommand(backCmd)
                            runOnUiThread {
                                if (!backSent) {
                                    Toast.makeText(this@TimeReminderActivity, "⚠ 返回指令发送失败", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }.start()

                        // 显示归位进度
                        showReturnProgress(destination, backTimeMs)
                    }
                    .setNegativeButton("取消", null)
                    .setCancelable(false)
                    .show()
            }
            .setCancelable(false)
            .show()
    }

    /**
     * 小车归位进度弹窗
     */
    private fun showReturnProgress(destination: String, returnTimeMs: Long) {
        val returnTimeSec = returnTimeMs / 1000

        val progressView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 32)
            gravity = Gravity.CENTER
            addView(TextView(this@TimeReminderActivity).apply {
                text = "🏠 小车归位中…"
                textSize = 18f; gravity = Gravity.CENTER
                setTextColor(0xFF333333.toInt())
            })
            addView(TextView(this@TimeReminderActivity).apply {
                text = "从 $destination 返回起始地"
                textSize = 14f; gravity = Gravity.CENTER
                setTextColor(0xFF666666.toInt()); setPadding(0, 12, 0, 0)
            })
            addView(TextView(this@TimeReminderActivity).apply {
                text = "预计等待 ${returnTimeSec}秒…"
                textSize = 12f; gravity = Gravity.CENTER
                setTextColor(0xFFBBBBBB.toInt()); setPadding(0, 16, 0, 0)
            })
        }

        val progressDialog = MaterialAlertDialogBuilder(this)
            .setView(progressView)
            .setCancelable(false)
            .create()
        progressDialog.show()

        CommLogManager.logSystem("小车归位中 ← $destination (预计${returnTimeSec}s)")

        // 等待归位完成
        android.os.Handler(mainLooper).postDelayed({
            progressDialog.dismiss()
            CommLogManager.logReceive("RPT_ARRIVED", "小车已归位")
            CommLogManager.logReceive("RPT_ARM_STATUS", "药盒已归位")
            CommLogManager.logSystem("流程结束——送药完成")
            Toast.makeText(this, "小车已归位，流程完成", Toast.LENGTH_SHORT).show()
            finish()
        }, returnTimeMs)
    }

    private fun onSnooze(plan: com.example.smartmedication.data.model.MedicationPlan) {
        snoozeCount++
        if (snoozeCount >= 3) {
            binding.btnSnooze.visibility = View.GONE
            Toast.makeText(this, "已延后3次，无法继续延后", Toast.LENGTH_SHORT).show()
            return
        }

        val drug = plan.drugs[drugIndex]
        MaterialAlertDialogBuilder(this)
            .setTitle("延后十分钟")
            .setMessage("确定延后 10 分钟吗？（剩余${3 - snoozeCount}次）")
            .setPositiveButton("确认") { _, _ ->
                val timeStr = if (drugIndex < drug.times.size) drug.times.getOrElse(drugIndex) { drug.times.firstOrNull() ?: "08:00" } else drug.times.firstOrNull() ?: "08:00"
                ReminderScheduler.scheduleSnooze(this, plan, drugIndex, timeStr)
                val record = MedicationRecord(
                    time = LocalDateTime.now().toString(),
                    drugs = listOf(drug.name),
                    doses = listOf(drug.dose),
                    planId = plan.id,
                    status = RecordStatus.SNOOZE,
                    note = "延后10分钟（第${snoozeCount}次）"
                )
                RecordRepository.add(record)
                countdownTimer?.cancel()
                showSnoozeNotification(plan, drug)
                finish()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun onSkip(plan: com.example.smartmedication.data.model.MedicationPlan) {
        val drug = plan.drugs[drugIndex]
        val input = EditText(this).apply { hint = "请填写不服药原因"; setPadding(48, 24, 48, 24) }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0); addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("不服药")
            .setMessage("确定跳过本次服药吗？")
            .setView(container)
            .setPositiveButton("确认") { _, _ ->
                val reason = input.text.toString().trim().ifEmpty { "未填写原因" }
                val record = MedicationRecord(
                    time = LocalDateTime.now().toString(),
                    drugs = listOf(drug.name),
                    doses = listOf(drug.dose),
                    planId = plan.id,
                    status = RecordStatus.SKIPPED,
                    note = reason
                )
                RecordRepository.add(record)
                countdownTimer?.cancel()
                Toast.makeText(this, "已跳过本次服药", Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showSnoozeNotification(plan: com.example.smartmedication.data.model.MedicationPlan, drug: com.example.smartmedication.data.model.DrugInfo) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val channelId = "snooze_timer"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = android.app.NotificationChannel(channelId, "延后倒计时", android.app.NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }

        val remainingSeconds = intArrayOf(600)
        val builder = android.app.Notification.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_pill_default)
            .setContentTitle("智能服药管家")
            .setContentText("延后提醒 · ${drug.name} ${drug.dose} · 剩余 ${formatTime(remainingSeconds[0])}")
            .setOngoing(true)
            .setAutoCancel(false)

        nm.notify(200, builder.build())

        val timer = object : CountDownTimer(600_000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                remainingSeconds[0] = (millisUntilFinished / 1000).toInt()
                builder.setContentText("延后提醒 · ${drug.name} ${drug.dose} · 剩余 ${formatTime(remainingSeconds[0])}")
                nm.notify(200, builder.build())
            }
            override fun onFinish() { nm.cancel(200) }
        }.start()
    }

    private fun formatTime(totalSeconds: Int): String {
        val m = totalSeconds / 60; val s = totalSeconds % 60
        return String.format("%d:%02d", m, s)
    }

    override fun onDestroy() {
        countdownTimer?.cancel()
        super.onDestroy()
    }
}
