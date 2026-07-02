package com.example.smartmedication.data.model

import java.util.UUID

/**
 * 药品信息（属于某个服药计划）
 */
data class DrugInfo(
    val id: String = UUID.randomUUID().toString(),
    val name: String,                               // 药品名称
    val dose: String,                               // 单次剂量（如"1片"）
    val slot: Int = 1,                              // 关联槽位编号
    val note: String = "",                          // 备注（如"饭后服用"）
    val imagePath: String = "",                     // 药品图片本地路径
    val repeatDays: List<Int> = (1..7).toList(),    // 每周服药日 1=周一..7=周日
    val timesPerDay: Int = 1,                       // 每日服药次数
    val times: List<String> = listOf("08:00")       // 服药时间点
)
