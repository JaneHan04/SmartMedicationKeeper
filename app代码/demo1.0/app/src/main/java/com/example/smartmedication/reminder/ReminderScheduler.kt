package com.example.smartmedication.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.smartmedication.data.model.MedicationPlan
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/**
 * 提醒调度器 — 管理服药 Alarm
 */
object ReminderScheduler {

    private const val REQUEST_BASE = 10000
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

    /** 为一个计划的所有药品调度提醒 */
    fun schedulePlan(context: Context, plan: MedicationPlan) {
        if (!plan.enabled) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // 每个药品独立调度
        plan.drugs.forEachIndexed { drugIndex, drug ->
            drug.times.forEach { timeStr ->
                val requestCode = generateRequestCode(plan.id, drugIndex, timeStr)
                cancelAlarm(context, requestCode) // 先取消旧的

                val triggerTime = calculateNextTrigger(timeStr, drug.repeatDays)
                if (triggerTime != null && triggerTime > System.currentTimeMillis()) {
                    val intent = buildIntent(context, plan, drugIndex, requestCode)
                    val pending = PendingIntent.getBroadcast(
                        context, requestCode, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    try {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, triggerTime, pending
                        )
                    } catch (e: SecurityException) {
                        // 没有精确闹钟权限，降级为普通闹钟
                        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pending)
                    }
                }
            }
        }
    }

    /** 取消一个计划的所有提醒 */
    fun cancelPlan(context: Context, plan: MedicationPlan) {
        plan.drugs.forEachIndexed { drugIndex, drug ->
            drug.times.forEach { timeStr ->
                cancelAlarm(context, generateRequestCode(plan.id, drugIndex, timeStr))
            }
        }
    }

    /** 延后提醒（10分钟后） */
    fun scheduleSnooze(context: Context, plan: MedicationPlan, drugIndex: Int, timeStr: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val requestCode = generateRequestCode(plan.id, drugIndex, timeStr)
        val triggerTime = System.currentTimeMillis() + 10 * 60 * 1000 // 10分钟后

        val intent = buildIntent(context, plan, drugIndex, requestCode)
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pending)
        } catch (e: SecurityException) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pending)
        }
    }

    private fun cancelAlarm(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pending?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    private fun buildIntent(context: Context, plan: MedicationPlan, drugIndex: Int, requestCode: Int): Intent {
        return Intent(context, ReminderReceiver::class.java).apply {
            putExtra("plan_id", plan.id)
            putExtra("drug_index", drugIndex)
            putExtra("request_code", requestCode)
        }
    }

    private fun generateRequestCode(planId: String, drugIndex: Int, timeStr: String): Int {
        return REQUEST_BASE + (planId.hashCode() and 0xFFFF) + drugIndex * 100 + timeStr.hashCode() and 0xFF
    }

    /** 计算下一次触发时间 */
    private fun calculateNextTrigger(timeStr: String, repeatDays: List<Int>): Long? {
        val time = try { LocalTime.parse(timeStr, timeFormat) } catch (_: Exception) { return null }
        val now = LocalDateTime.now()
        var next = LocalDateTime.of(now.toLocalDate(), time)

        // 检查最多7天
        for (dayOffset in 0..7) {
            val candidate = next.plusDays(dayOffset.toLong())
            val dayOfWeek = candidate.dayOfWeek.value // 1=Mon..7=Sun
            if (repeatDays.contains(dayOfWeek) && candidate > now) {
                return candidate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }
}
