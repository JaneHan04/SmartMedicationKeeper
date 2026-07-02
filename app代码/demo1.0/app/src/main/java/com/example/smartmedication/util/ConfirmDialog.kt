package com.example.smartmedication.util

import android.app.AlertDialog
import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout

/**
 * 通用二次确认对话框
 */
object ConfirmDialog {

    /** 简单确认对话框（确认/取消） */
    fun show(
        context: Context,
        title: String = "确认操作",
        message: String,
        confirmText: String = "确认",
        cancelText: String = "取消",
        onConfirm: () -> Unit
    ) {
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(confirmText) { _, _ -> onConfirm() }
            .setNegativeButton(cancelText, null)
            .show()
    }

    /** 带输入框的确认对话框（用于不服药原因输入等） */
    fun showWithInput(
        context: Context,
        title: String = "请填写原因",
        hint: String = "请输入原因",
        confirmText: String = "确认",
        cancelText: String = "取消",
        onConfirm: (String) -> Unit
    ) {
        val input = EditText(context).apply {
            setHint(hint)
            setPadding(48, 24, 48, 24)
        }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
            addView(input)
        }
        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(container)
            .setPositiveButton(confirmText) { _, _ -> onConfirm(input.text.toString().trim()) }
            .setNegativeButton(cancelText, null)
            .show()
    }
}
