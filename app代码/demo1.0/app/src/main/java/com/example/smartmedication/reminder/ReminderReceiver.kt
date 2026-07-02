package com.example.smartmedication.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.smartmedication.R

/**
 * 提醒广播接收器 — Alarm 触发后启动提醒页面
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val planId = intent.getStringExtra("plan_id") ?: return
        val drugIndex = intent.getIntExtra("drug_index", 0)
        val requestCode = intent.getIntExtra("request_code", 0)

        createNotificationChannel(context)

        val activityIntent = Intent(context, TimeReminderActivity::class.java).apply {
            putExtra("plan_id", planId)
            putExtra("drug_index", drugIndex)
            putExtra("request_code", requestCode)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val pending = PendingIntent.getActivity(
            context, requestCode, activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 始终使用全屏通知，确保刷抖音等场景也能弹出
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pill_default)
            .setContentTitle("服药时间到了")
            .setContentText("请点击查看并确认服药")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pending, true)
            .setAutoCancel(true)
            .setOngoing(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(requestCode, notification)

        // 同时也尝试直接启动 Activity
        try {
            context.startActivity(activityIntent)
        } catch (_: Exception) {}
    }

    companion object {
        const val CHANNEL_ID = "medication_reminder"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID, "服药提醒", NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "到点服药提醒通知" }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }
    }
}
