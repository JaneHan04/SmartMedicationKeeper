package com.example.smartmedication.ui.plan

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.smartmedication.data.model.MedicationPlan
import com.example.smartmedication.databinding.ItemPlanBinding
import java.time.LocalDate

class PlanAdapter(
    private val onItemClick: (MedicationPlan) -> Unit,
    private val onEdit: (MedicationPlan) -> Unit,
    private val onToggle: (MedicationPlan) -> Unit,
    private val onDelete: (MedicationPlan) -> Unit,
    private val onCopy: (MedicationPlan) -> Unit
) : RecyclerView.Adapter<PlanAdapter.VH>() {

    private var items = listOf<MedicationPlan>()

    class VH(val b: ItemPlanBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(ItemPlanBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: VH, pos: Int) {
        val plan = items[pos]
        val b = holder.b

        b.textPlanName.text = plan.name.ifEmpty { "未命名计划" }

        // 药品摘要
        b.textDrugSummary.text = if (plan.drugs.isNotEmpty())
            plan.drugs.joinToString(" + ") { it.name } + "  ·  ${plan.drugs.size}种药"
        else "暂无药品"

        // 日期范围
        val start = try { LocalDate.parse(plan.startDate) }
            catch (_: Exception) { null }
        val end = try { LocalDate.parse(plan.endDate) }
            catch (_: Exception) { null }
        b.textDateRange.text = if (start != null && end != null)
            "${start.year}年${start.monthValue}月${start.dayOfMonth}日 → ${end.year}年${end.monthValue}月${end.dayOfMonth}日"
        else "${plan.startDate} → ${plan.endDate}"

        b.textNote.text = if (plan.note.isNotEmpty()) "备注：${plan.note}" else ""
        b.textNote.visibility = if (plan.note.isNotEmpty()) android.view.View.VISIBLE else android.view.View.GONE

        // 开关
        b.switchEnabled.isChecked = plan.enabled
        b.switchEnabled.setOnCheckedChangeListener(null)
        b.switchEnabled.setOnCheckedChangeListener { _, _ -> onToggle(plan) }

        // 点击卡片 → 进入计划详情
        b.root.setOnClickListener { onItemClick(plan) }

        // 编辑按钮
        b.btnEdit.setOnClickListener { onEdit(plan) }

        // 删除按钮
        b.btnDelete.setOnClickListener { onDelete(plan) }

        // 仍然保留长按（包含复制）
        b.root.setOnLongClickListener {
            val opts = arrayOf("复制计划")
            androidx.appcompat.app.AlertDialog.Builder(b.root.context)
                .setTitle(plan.name)
                .setItems(opts) { _, w ->
                    when (w) { 0 -> onCopy(plan) }
                }.show()
            true
        }
    }

    override fun getItemCount() = items.size
    fun updateData(list: List<MedicationPlan>) { items = list; notifyDataSetChanged() }
}
