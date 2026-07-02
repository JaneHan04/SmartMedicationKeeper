package com.example.smartmedication.ui.plan

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.smartmedication.data.model.MedicationPlan
import com.example.smartmedication.data.repository.PlanRepository
import com.example.smartmedication.databinding.ActivityPlanEditBinding
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class PlanEditActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPlanEditBinding
    private var editingPlan: MedicationPlan? = null
    private val displayDateFormat = DateTimeFormatter.ofPattern("yyyy年MM月dd日")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlanEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.toolbarLayout.setPadding(0, systemBars.top, 0, 0)
            insets
        }

        binding.btnBack.setOnClickListener { finish() }

        val planId = intent.getStringExtra("plan_id")
        if (planId != null) {
            editingPlan = PlanRepository.getById(planId)
            binding.textTitle.text = "编辑计划"
        } else {
            binding.textTitle.text = "新建服药计划"
        }

        // 默认日期
        val today = LocalDate.now()
        updateDateDisplay(today, today.plusMonths(1))
        binding.editStartDate.setText(today.toString())
        binding.editEndDate.setText(today.plusMonths(1).toString())

        // 日期修改按钮
        binding.btnChangeStartDate.setOnClickListener { showDatePicker(true) }
        binding.btnChangeEndDate.setOnClickListener { showDatePicker(false) }
        // 卡片点击也可修改
        binding.textStartDateDisplay.setOnClickListener { showDatePicker(true) }
        binding.textEndDateDisplay.setOnClickListener { showDatePicker(false) }

        binding.btnSave.setOnClickListener { savePlan() }
        binding.btnCancel.setOnClickListener { finish() }

        if (editingPlan != null) loadPlanData()
    }

    // ==================== 日期轮盘 ====================

    private fun showDatePicker(isStart: Boolean) {
        val editText = if (isStart) binding.editStartDate else binding.editEndDate
        val date = try { LocalDate.parse(editText.text.toString()) }
            catch (_: Exception) { LocalDate.now() }

        DatePickerDialog(this, { _, y, m, d ->
            val selected = LocalDate.of(y, m + 1, d)
            editText.setText(selected.toString())
            // 更新卡片显示
            val start = try { LocalDate.parse(binding.editStartDate.text.toString()) }
                catch (_: Exception) { LocalDate.now() }
            val end = try { LocalDate.parse(binding.editEndDate.text.toString()) }
                catch (_: Exception) { LocalDate.now() }
            updateDateDisplay(start, end)
        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }

    private fun updateDateDisplay(start: LocalDate, end: LocalDate) {
        binding.textStartDateDisplay.text = start.format(displayDateFormat)
        binding.textEndDateDisplay.text = end.format(displayDateFormat)

        // 计算周期天数
        val days = ChronoUnit.DAYS.between(start, end) + 1
        if (days > 0) {
            binding.cardPeriodSummary.visibility = View.VISIBLE
            binding.textPeriodSummary.text = "服药周期共 ${days} 天（${start.format(displayDateFormat)} → ${end.format(displayDateFormat)}）"
        }
    }

    // ==================== 加载已有数据 ====================

    private fun loadPlanData() {
        val plan = editingPlan ?: return
        binding.editPlanName.setText(plan.name)
        binding.editNote.setText(plan.note)

        val start = try { LocalDate.parse(plan.startDate) }
            catch (_: Exception) { LocalDate.now() }
        val end = try { LocalDate.parse(plan.endDate) }
            catch (_: Exception) { LocalDate.now() }
        binding.editStartDate.setText(start.toString())
        binding.editEndDate.setText(end.toString())
        updateDateDisplay(start, end)
    }

    // ==================== 保存 ====================

    private fun savePlan() {
        val name = binding.editPlanName.text.toString().trim()
        if (name.isEmpty()) { Toast.makeText(this, "请输入计划名称", Toast.LENGTH_SHORT).show(); return }

        val startDate = binding.editStartDate.text.toString().trim()
        val endDate = binding.editEndDate.text.toString().trim()
        val note = binding.editNote.text.toString().trim()

        if (startDate.isEmpty() || endDate.isEmpty()) {
            Toast.makeText(this, "请选择日期范围", Toast.LENGTH_SHORT).show(); return
        }

        val plan = MedicationPlan(
            id = editingPlan?.id ?: java.util.UUID.randomUUID().toString(),
            name = name,
            drugs = editingPlan?.drugs ?: emptyList(),
            startDate = startDate, endDate = endDate, note = note,
            enabled = editingPlan?.enabled ?: true,
            createdAt = editingPlan?.createdAt ?: Instant.now().toString()
        )

        lifecycleScope.launch {
            if (editingPlan != null) PlanRepository.update(plan) else PlanRepository.add(plan)
            Toast.makeText(this@PlanEditActivity, "保存成功", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

}
