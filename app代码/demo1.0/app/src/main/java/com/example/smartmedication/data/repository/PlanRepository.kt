package com.example.smartmedication.data.repository

import android.content.Context
import com.example.smartmedication.data.model.MedicationPlan
import com.example.smartmedication.reminder.ReminderScheduler
import com.example.smartmedication.storage.StorageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object PlanRepository {
    private var storageManager: StorageManager? = null
    private var appContext: Context? = null
    private val _plans = MutableStateFlow<List<MedicationPlan>>(emptyList())
    val plans: StateFlow<List<MedicationPlan>> = _plans

    fun init(storage: StorageManager, context: Context? = null) {
        storageManager = storage
        appContext = context
    }

    suspend fun refresh() {
        storageManager?.let { _plans.value = it.loadPlans() }
    }

    fun getById(id: String): MedicationPlan? = _plans.value.find { it.id == id }

    suspend fun add(plan: MedicationPlan) {
        val list = _plans.value.toMutableList(); list.add(0, plan)
        _plans.value = list; storageManager?.savePlans(list)
        schedulePlan(plan)
    }

    suspend fun update(plan: MedicationPlan) {
        val list = _plans.value.toMutableList()
        val i = list.indexOfFirst { it.id == plan.id }
        if (i != -1) { list[i] = plan; _plans.value = list; storageManager?.savePlans(list) }
        schedulePlan(plan)
    }

    suspend fun delete(id: String) {
        val plan = _plans.value.find { it.id == id }
        val list = _plans.value.filter { it.id != id }
        _plans.value = list; storageManager?.savePlans(list)
        plan?.let { ReminderScheduler.cancelPlan(appContext!!, it) }
    }

    suspend fun copy(plan: MedicationPlan) {
        add(plan.copy(
            id = java.util.UUID.randomUUID().toString(),
            name = plan.name + "（副本）",
            enabled = true,
            createdAt = java.time.Instant.now().toString()
        ))
    }

    /** 为所有已启用计划注册提醒 */
    fun scheduleAllPlans(context: Context) {
        appContext = context
        _plans.value.forEach { schedulePlan(it) }
    }

    private fun schedulePlan(plan: MedicationPlan) {
        val ctx = appContext ?: return
        ReminderScheduler.cancelPlan(ctx, plan)
        if (plan.enabled) ReminderScheduler.schedulePlan(ctx, plan)
    }
}
