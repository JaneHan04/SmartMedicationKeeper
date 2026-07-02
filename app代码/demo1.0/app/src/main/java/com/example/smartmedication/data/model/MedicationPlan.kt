package com.example.smartmedication.data.model

import java.util.UUID

/**
 * 服药计划（一个计划包含多种药品）
 */
data class MedicationPlan(
    val id: String = UUID.randomUUID().toString(),
    val name: String,                           // 计划名称
    val drugs: List<DrugInfo> = emptyList(),    // 药品列表
    val startDate: String,                      // 开始日期 yyyy-MM-dd
    val endDate: String,                        // 结束日期 yyyy-MM-dd
    val note: String = "",                      // 计划备注
    val enabled: Boolean = true,                // 是否启用
    val createdAt: String = ""                  // 创建时间 ISO格式
)
