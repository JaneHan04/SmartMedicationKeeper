package com.example.smartmedication.ui.plan

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.smartmedication.R
import com.example.smartmedication.data.model.DrugInfo
import com.example.smartmedication.data.model.MedicationPlan
import com.example.smartmedication.data.repository.PlanRepository
import com.example.smartmedication.databinding.ActivityPlanDetailBinding
import kotlinx.coroutines.launch
import java.io.File

class PlanDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPlanDetailBinding
    private lateinit var adapter: DrugAdapter
    private var plan: MedicationPlan? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlanDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, 0)
            binding.toolbarLayout.setPadding(0, systemBars.top, 0, 0)
            val fabParams = binding.fabAddDrug.layoutParams as? ViewGroup.MarginLayoutParams
            fabParams?.bottomMargin = systemBars.bottom + 16.dpToPx()
            binding.fabAddDrug.layoutParams = fabParams
            insets
        }

        binding.btnBack.setOnClickListener { finish() }

        val planId = intent.getStringExtra("plan_id") ?: run { finish(); return }
        plan = PlanRepository.getById(planId)
        if (plan == null) { finish(); return }

        binding.textTitle.text = plan!!.name

        adapter = DrugAdapter(
            onItemClick = { drug -> openDrugEditor(drug) },
            onDelete = { drug -> confirmDeleteDrug(drug) }
        )
        binding.recyclerDrugs.layoutManager = LinearLayoutManager(this)
        binding.recyclerDrugs.adapter = adapter
        binding.recyclerDrugs.setPadding(
            binding.recyclerDrugs.paddingLeft, binding.recyclerDrugs.paddingTop,
            binding.recyclerDrugs.paddingRight, 80.dpToPx()
        )
        binding.recyclerDrugs.clipToPadding = false

        binding.fabAddDrug.setOnClickListener { openDrugEditor(null) }
        refreshDrugList()
    }

    private fun Int.dpToPx(): Int = (this * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        plan = PlanRepository.plans.value.find { it.id == plan?.id }
        refreshDrugList()
    }

    private fun refreshDrugList() {
        val drugs = plan?.drugs ?: emptyList()
        adapter.updateData(drugs)
        binding.textEmpty.visibility = if (drugs.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openDrugEditor(drug: DrugInfo?) {
        val intent = Intent(this, DrugEditActivity::class.java)
        intent.putExtra("plan_id", plan?.id)
        if (drug != null) intent.putExtra("drug_id", drug.id)
        startActivity(intent)
    }

    private fun confirmDeleteDrug(drug: DrugInfo) {
        AlertDialog.Builder(this)
            .setTitle("删除药品")
            .setMessage("确定要删除「${drug.name}」吗？")
            .setPositiveButton("确认") { _, _ -> deleteDrug(drug) }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun deleteDrug(drug: DrugInfo) {
        val updatedPlan = plan?.copy(drugs = plan!!.drugs.filter { it.id != drug.id }) ?: return
        lifecycleScope.launch {
            PlanRepository.update(updatedPlan)
            plan = updatedPlan
            refreshDrugList()
        }
    }
}

// ========== 药品适配器 ==========

class DrugAdapter(
    private val onItemClick: (DrugInfo) -> Unit,
    private val onDelete: (DrugInfo) -> Unit
) : RecyclerView.Adapter<DrugAdapter.VH>() {

    private var items = listOf<DrugInfo>()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val image: ImageView = v.findViewById(R.id.image_drug)
        val name: TextView = v.findViewById(R.id.text_drug_name)
        val info: TextView = v.findViewById(R.id.text_drug_info)
        val note: TextView = v.findViewById(R.id.text_drug_note)
        val days: TextView = v.findViewById(R.id.text_drug_days)
        val times: TextView = v.findViewById(R.id.text_drug_times)
        val btnDelete: ImageButton = v.findViewById(R.id.btn_delete_drug)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_drug_in_plan, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, pos: Int) {
        val drug = items[pos]
        val dayNames = listOf("一","二","三","四","五","六","日")
        holder.name.text = drug.name
        val doseDisplay = if (drug.dose.matches(Regex(".*[片粒颗包袋支瓶毫升mgml].*"))) drug.dose else drug.dose + "粒"
        holder.info.text = "${doseDisplay}/次 · 槽位${drug.slot}号"
        // 备注（第3行）
        if (drug.note.isNotEmpty()) {
            holder.note.text = "备注：${drug.note}"
            holder.note.visibility = View.VISIBLE
        } else {
            holder.note.visibility = View.GONE
        }
        // 服药日（第4行）
        if (drug.repeatDays.isNotEmpty()) {
            holder.days.text = drug.repeatDays.joinToString(" / ") { "周${dayNames[it - 1]}" }
        } else {
            holder.days.text = ""
        }
        // 时间（第5行）
        holder.times.text = if (drug.times.isNotEmpty()) drug.times.joinToString(" / ") else ""

        // 图片
        when {
            drug.imagePath.startsWith("preset_") -> {
                val resId = when (drug.imagePath) {
                    "preset_red" -> R.drawable.ic_pill_red
                    "preset_blue" -> R.drawable.ic_pill_blue
                    "preset_green" -> R.drawable.ic_pill_green
                    "preset_orange" -> R.drawable.ic_pill_orange
                    "preset_purple" -> R.drawable.ic_pill_purple
                    else -> R.drawable.ic_pill_default
                }
                holder.image.setImageResource(resId)
            }
            drug.imagePath.isNotEmpty() && File(drug.imagePath).exists() ->
                holder.image.setImageURI(Uri.fromFile(File(drug.imagePath)))
            else -> holder.image.setImageResource(R.drawable.ic_pill_default)
        }
        holder.itemView.setOnClickListener { onItemClick(drug) }
        holder.btnDelete.setOnClickListener { onDelete(drug) }
    }

    override fun getItemCount() = items.size
    fun updateData(list: List<DrugInfo>) { items = list; notifyDataSetChanged() }
}
