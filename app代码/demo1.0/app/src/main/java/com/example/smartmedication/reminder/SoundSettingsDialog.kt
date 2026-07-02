package com.example.smartmedication.reminder

import android.content.Context
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.smartmedication.R

object SoundSettingsDialog {

    private var previewPlayer: MediaPlayer? = null
    private var currentDialog: android.app.Dialog? = null

    fun show(context: Context) {
        currentDialog?.setOnDismissListener(null)  // 刷新时不触发stopPreview，避免杀掉试听
        currentDialog?.dismiss(); currentDialog = null
        if (context !is android.app.Activity || context.isFinishing) return
        val currentType = SoundPrefs.getSoundType(context)

        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 12, 16, 8) }

        fun item(title: String, sub: String, type: String) = LinearLayout(context).apply {
            val sel = (currentType == type)
            orientation = LinearLayout.VERTICAL; setPadding(16, 12, 16, 12); isClickable = true; isFocusable = true
            setBackgroundColor(if (sel) 0xFFE3F2FD.toInt() else 0xFFFFFFFF.toInt())
            addView(TextView(context).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(if (sel) 0xFF1565C0.toInt() else 0xFF333333.toInt()) })
            addView(TextView(context).apply { text = sub; textSize = 12f; setTextColor(0xFF999999.toInt()); setPadding(0, 2, 0, 0) })
            setOnClickListener {
                stopPreview()
                SoundPrefs.setSoundType(context, type)
                when (type) {
                    "alarm" -> playRingtone(context, "alarm")
                    "tts" -> MediaPlayer.create(context, R.raw.chiyaole)?.start()
                    else -> playRingtone(context, "dingdong")
                }
                refreshDialog(context)
            }
        }

        list.addView(TextView(context).apply { text = "系统铃声"; textSize = 13f; setTextColor(0xFF999999.toInt()); setPadding(0, 4, 0, 4) })
        list.addView(item("🔔  叮咚铃声", "系统通知提示音", "dingdong"))
        list.addView(item("⏰  闹钟铃声", "默认闹钟", "alarm"))
        list.addView(item("🎙  语音播报", "大朗该吃药了", "tts"))

        val header = LinearLayout(context).apply {
            gravity = Gravity.CENTER; setBackgroundColor(0xFF2196F3.toInt()); setPadding(20, 16, 20, 16)
            addView(TextView(context).apply {
                text = "提示音设置"; textSize = 17f; setTextColor(0xFFFFFFFF.toInt())
                setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            })
        }
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(header); addView(list) }

        currentDialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
            .setView(root)
            .setOnDismissListener { stopPreview() }
            .create()

        currentDialog?.show()
        currentDialog?.window?.apply {
            setBackgroundDrawableResource(R.drawable.bg_dialog_rounded)
            val lp = attributes; lp.width = (context.resources.displayMetrics.widthPixels * 0.85).toInt(); attributes = lp
        }
    }

    private fun refreshDialog(context: Context) { show(context) }

    private fun playRingtone(ctx: Context, type: String) {
        stopPreview()
        val uri = if (type == "alarm") RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        previewPlayer = MediaPlayer().apply { setDataSource(ctx, uri); setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()); setOnPreparedListener { start() }; setOnCompletionListener { stopPreview() }; prepareAsync() }
    }

    private fun stopPreview() { previewPlayer?.apply { if (isPlaying) stop(); release() }; previewPlayer = null }
}
