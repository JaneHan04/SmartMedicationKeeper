package com.example.smartmedication.ui.plan

import android.app.TimePickerDialog
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.smartmedication.R
import com.example.smartmedication.data.model.DrugInfo
import com.example.smartmedication.data.repository.PlanRepository
import com.example.smartmedication.databinding.ActivityDrugEditBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalTime

class DrugEditActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDrugEditBinding
    private var planId: String = ""
    private var editingDrug: DrugInfo? = null
    private var selectedImageUri: Uri? = null
    private var savedImagePath: String = ""

    private val daysOfWeek = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val selectedDays = mutableSetOf<Int>()

    // 预设图标
    private var selectedPreset: String = "preset_red"  // 当前选中的预设标识
    private val presetMap = mapOf(
        "preset_red" to R.drawable.ic_pill_red,
        "preset_blue" to R.drawable.ic_pill_blue,
        "preset_green" to R.drawable.ic_pill_green,
        "preset_orange" to R.drawable.ic_pill_orange,
        "preset_purple" to R.drawable.ic_pill_purple
    )
    private var customImageSelected = false  // 用户是否上传了自定义图片

    private val imagePicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            customImageSelected = true
            binding.imagePreview.setImageURI(uri)
            clearPresetSelection()
        }
    }

    private fun setupPresets() {
        val presets = listOf(
            "preset_red" to binding.presetRed,
            "preset_blue" to binding.presetBlue,
            "preset_green" to binding.presetGreen,
            "preset_orange" to binding.presetOrange,
            "preset_purple" to binding.presetPurple
        )
        presets.forEach { (key, view) ->
            view.setOnClickListener {
                selectedPreset = key
                customImageSelected = false
                selectedImageUri = null
                binding.imagePreview.setImageResource(presetMap[key]!!)
                // 更新选中边框
                presets.forEach { (k, v) ->
                    v.background = if (k == key)
                        resources.getDrawable(R.drawable.bg_preset_selected, null)
                    else
                        resources.getDrawable(R.drawable.bg_preset_unselected, null)
                }
            }
        }
    }

    private fun selectPresetUI(key: String) {
        val allPresets = listOf(
            "preset_red" to binding.presetRed,
            "preset_blue" to binding.presetBlue,
            "preset_green" to binding.presetGreen,
            "preset_orange" to binding.presetOrange,
            "preset_purple" to binding.presetPurple
        )
        allPresets.forEach { (k, v) ->
            v.background = if (k == key)
                resources.getDrawable(R.drawable.bg_preset_selected, null)
            else
                resources.getDrawable(R.drawable.bg_preset_unselected, null)
        }
    }

    private fun clearPresetSelection() {
        val allPresets = listOf(binding.presetRed, binding.presetBlue, binding.presetGreen, binding.presetOrange, binding.presetPurple)
        allPresets.forEach { it.background = resources.getDrawable(R.drawable.bg_preset_unselected, null) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDrugEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.toolbarLayout.setPadding(0, systemBars.top, 0, 0)
            insets
        }

        binding.btnBack.setOnClickListener { finish() }

        planId = intent.getStringExtra("plan_id") ?: ""
        if (planId.isEmpty()) { finish(); return }

        val drugId = intent.getStringExtra("drug_id")
        if (drugId != null) {
            val plan = PlanRepository.plans.value.find { it.id == planId }
            editingDrug = plan?.drugs?.find { it.id == drugId }
            binding.textTitle.text = "编辑药品"
        } else {
            binding.textTitle.text = "添加药品"
            daysOfWeek.indices.forEach { selectedDays.add(it) }
        }

        // 初始化控件
        setupRepeatDays()
        setupTimesPerDay()
        setupPresets()
        binding.btnUploadImage.setOnClickListener { imagePicker.launch("image/*") }
        binding.btnSave.setOnClickListener { saveDrug() }
        binding.btnCancel.setOnClickListener { finish() }

        if (editingDrug != null) loadDrugData()
    }

    // ==================== 时间轮盘 ====================

    private fun setupTimePicker(editTime: EditText) {
        editTime.setOnClickListener {
            val time = try { LocalTime.parse(editTime.text.toString()) }
                catch (_: Exception) { LocalTime.of(8, 0) }
            TimePickerDialog(this, { _, h, m ->
                editTime.setText(String.format("%02d:%02d", h, m))
            }, time.hour, time.minute, true).show()
        }
    }

    // ==================== 加载已有数据 ====================

    private fun loadDrugData() {
        val d = editingDrug ?: return
        binding.editDrugName.setText(d.name)
        binding.editDose.setText(d.dose)
        binding.editSlot.setText(d.slot.toString())
        binding.editNote.setText(d.note)
        savedImagePath = d.imagePath
        if (d.imagePath.isNotEmpty()) {
            if (d.imagePath.startsWith("preset_")) {
                // 预设图标
                selectedPreset = d.imagePath
                customImageSelected = false
                presetMap[d.imagePath]?.let { binding.imagePreview.setImageResource(it) }
                selectPresetUI(d.imagePath)
            } else if (File(d.imagePath).exists()) {
                // 自定义上传图片
                customImageSelected = true
                binding.imagePreview.setImageURI(Uri.fromFile(File(d.imagePath)))
            }
        }
        selectedDays.clear(); selectedDays.addAll(d.repeatDays.map { it - 1 }); updateRepeatDaysChips()
        // 保存时间数据，设置spinner触发generateTimeFields，延迟后填入时间
        val savedTimes = d.times
        binding.spinnerTimesPerDay.setSelection((d.timesPerDay - 1).coerceIn(0, 3))
        // Handler延迟确保generateTimeFields创建的View已完成inflate
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            loadTimes(savedTimes)
        }, 400)
    }

    // ==================== 控件初始化 ====================

    private fun setupRepeatDays() { updateRepeatDaysChips() }
    private fun updateRepeatDaysChips() {
        binding.chipGroupDays.removeAllViews()
        daysOfWeek.forEachIndexed { i, day ->
            val chip = com.google.android.material.chip.Chip(this).apply {
                text = day
                isCheckable = true
                isChecked = selectedDays.contains(i)
                chipBackgroundColor = null  // 让自定义背景生效
                setChipBackgroundColorResource(android.R.color.transparent)
                // 手动设置选中/未选颜色
                updateChipStyle(this, isChecked)
                setOnCheckedChangeListener { _, b ->
                    if (b) selectedDays.add(i) else selectedDays.remove(i)
                    updateChipStyle(this, b)
                }
            }
            binding.chipGroupDays.addView(chip)
        }
    }

    private fun updateChipStyle(chip: com.google.android.material.chip.Chip, checked: Boolean) {
        if (checked) {
            chip.chipBackgroundColor = resources.getColorStateList(R.color.primary_blue, null)
            chip.setTextColor(resources.getColorStateList(android.R.color.white, null))
        } else {
            chip.chipBackgroundColor = resources.getColorStateList(android.R.color.white, null)
            chip.setTextColor(resources.getColorStateList(R.color.text_primary, null))
        }
    }

    private fun setupTimesPerDay() {
        binding.spinnerTimesPerDay.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            (1..4).map { "${it} 次/天" })
        binding.spinnerTimesPerDay.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p0: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                generateTimeFields(pos + 1)
            }
            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
    }

    private fun generateTimeFields(count: Int) {
        binding.layoutTimes.removeAllViews()
        for (i in 1..count) {
            val tv = layoutInflater.inflate(R.layout.item_time_picker, binding.layoutTimes, false)
            tv.findViewById<android.widget.TextView>(R.id.text_time_label)?.text = "时间 $i"
            setupTimePicker(tv.findViewById(R.id.edit_time))
            binding.layoutTimes.addView(tv)
        }
    }

    private fun loadTimes(times: List<String>) {
        val c = binding.layoutTimes
        for (i in 0 until c.childCount)
            if (i < times.size) c.getChildAt(i).findViewById<EditText>(R.id.edit_time)?.setText(times[i])
    }

    private fun collectTimes(): List<String> {
        val list = mutableListOf<String>()
        val c = binding.layoutTimes
        for (i in 0 until c.childCount)
            c.getChildAt(i).findViewById<EditText>(R.id.edit_time)?.text?.toString()?.trim()?.let {
                if (it.isNotEmpty()) list.add(it)
            }
        return list.sorted()
    }

    // ==================== 保存 ====================

    private fun saveDrug() {
        val name = binding.editDrugName.text.toString().trim()
        if (name.isEmpty()) { Toast.makeText(this, "请输入药品名称", Toast.LENGTH_SHORT).show(); return }
        var dose = binding.editDose.text.toString().trim()
        if (dose.isEmpty()) { Toast.makeText(this, "请输入单次剂量", Toast.LENGTH_SHORT).show(); return }
        // 自动补充单位
        if (!dose.contains(Regex("[片粒颗包袋支瓶毫升mgml]"))) {
            dose += "粒"
        }
        val slot = binding.editSlot.text.toString().toIntOrNull() ?: 1
        val note = binding.editNote.text.toString().trim()
        val times = collectTimes()
        if (times.isEmpty()) { Toast.makeText(this, "请设置服药时间", Toast.LENGTH_SHORT).show(); return }
        if (selectedDays.isEmpty()) { Toast.makeText(this, "请选择服药日", Toast.LENGTH_SHORT).show(); return }

        val plan = PlanRepository.plans.value.find { it.id == planId } ?: run { finish(); return }

        lifecycleScope.launch {
            // 图片：自定义上传 → 保存文件；预设 → 存预设标识；编辑保留原数据
            val imagePath = when {
                customImageSelected && selectedImageUri != null -> saveImageToLocal(name)
                !customImageSelected -> selectedPreset
                else -> savedImagePath
            }
            val drug = DrugInfo(
                id = editingDrug?.id ?: java.util.UUID.randomUUID().toString(),
                name = name, dose = dose, slot = slot, note = note,
                imagePath = imagePath,
                repeatDays = selectedDays.map { it + 1 }.sorted(),
                timesPerDay = times.size, times = times
            )
            val newDrugs = if (editingDrug != null)
                plan.drugs.map { if (it.id == drug.id) drug else it }
            else plan.drugs + drug

            PlanRepository.update(plan.copy(drugs = newDrugs))
            Toast.makeText(this@DrugEditActivity, "保存成功", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private suspend fun saveImageToLocal(name: String): String = withContext(Dispatchers.IO) {
        try {
            val uri = selectedImageUri ?: return@withContext ""
            val dir = File(filesDir, "drug_images").also { it.mkdirs() }
            val dest = File(dir, "${System.currentTimeMillis()}_$name.jpg")
            contentResolver.openInputStream(uri)?.use { i -> FileOutputStream(dest).use { o -> i.copyTo(o) } }
            dest.absolutePath
        } catch (e: Exception) { e.printStackTrace(); "" }
    }
}
