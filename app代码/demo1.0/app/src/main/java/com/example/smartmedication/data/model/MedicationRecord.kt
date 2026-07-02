package com.example.smartmedication.data.model

import java.util.UUID

/**
 * 服药记录状态枚举
 * 存储用英文, 界面展示用中文
 */
enum class RecordStatus(val label: String) {
    CONFIRMED("已确认服药"),   // 用户点击「已服药」
    SNOOZE("延后服药"),        // 用户点击「延后10分钟」
    SKIPPED("不服药"),         // 用户点击「不服药」
    MISSED("未确认"),          // 超时未操作
    DISPENSED("已送药"),       // 用户点击「送药」
    RETRIEVED("已回收");       // 药盒回收完成

    companion object {
        fun fromString(value: String): RecordStatus {
            return entries.find { it.name.equals(value, ignoreCase = true) } ?: CONFIRMED
        }
    }
}

/**
 * 服药记录
 */
data class MedicationRecord(
    val id: String = UUID.randomUUID().toString(),
    val time: String,                   // 时间 ISO格式 yyyy-MM-ddTHH:mm:ss
    val drugs: List<String>,            // 药品名称列表
    val doses: List<String>,            // 对应剂量列表
    val planId: String,                 // 关联计划ID
    val status: RecordStatus = RecordStatus.CONFIRMED,
    val note: String = ""               // 备注（不服药时记录原因）
)
