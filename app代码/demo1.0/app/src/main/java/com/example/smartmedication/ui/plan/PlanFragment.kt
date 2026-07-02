package com.example.smartmedication.ui.plan

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.smartmedication.data.model.MedicationPlan
import com.example.smartmedication.data.repository.PlanRepository
import com.example.smartmedication.databinding.FragmentPlanBinding
import com.example.smartmedication.util.ConfirmDialog
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class PlanFragment : Fragment() {

    private var _binding: FragmentPlanBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: PlanAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = PlanAdapter(
            onItemClick = { plan -> openPlanDetail(plan) },
            onEdit = { plan -> openPlanEditor(plan) },
            onToggle = { plan -> togglePlan(plan) },
            onDelete = { plan -> confirmDelete(plan) },
            onCopy = { plan -> confirmCopy(plan) }
        )
        binding.recyclerPlans.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerPlans.adapter = adapter

        // 自动适配系统栏（FAB 避开导航栏）
        ViewCompat.setOnApplyWindowInsetsListener(binding.fabAdd) { v, insets ->
            val navBar = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val params = v.layoutParams as? ViewGroup.MarginLayoutParams
            params?.bottomMargin = navBar.bottom + (16 * resources.displayMetrics.density).toInt()
            v.layoutParams = params
            insets
        }

        // FAB → 新建计划
        binding.fabAdd.setOnClickListener {
            startActivity(Intent(requireContext(), PlanEditActivity::class.java))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            PlanRepository.plans.collectLatest { plans ->
                adapter.updateData(plans)
                updateEmptyState(plans.isEmpty())
            }
        }
    }

    /** 编辑按钮 → 编辑计划页 */
    private fun openPlanEditor(plan: MedicationPlan) {
        val intent = Intent(requireContext(), PlanEditActivity::class.java)
        intent.putExtra("plan_id", plan.id)
        startActivity(intent)
    }

    /** 点击计划 → 计划详情页 */
    private fun openPlanDetail(plan: MedicationPlan) {
        val intent = Intent(requireContext(), PlanDetailActivity::class.java)
        intent.putExtra("plan_id", plan.id)
        startActivity(intent)
    }

    private fun togglePlan(plan: MedicationPlan) {
        viewLifecycleOwner.lifecycleScope.launch {
            PlanRepository.update(plan.copy(enabled = !plan.enabled))
        }
    }

    private fun confirmDelete(plan: MedicationPlan) {
        ConfirmDialog.show(requireContext(), "删除计划",
            "确定要删除「${plan.name}」吗？此操作不可恢复"
        ) {
            viewLifecycleOwner.lifecycleScope.launch { PlanRepository.delete(plan.id) }
        }
    }

    private fun confirmCopy(plan: MedicationPlan) {
        ConfirmDialog.show(requireContext(), "复制计划",
            "确定要复制「${plan.name}」吗？"
        ) {
            viewLifecycleOwner.lifecycleScope.launch { PlanRepository.copy(plan) }
        }
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        binding.textEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.recyclerPlans.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch { PlanRepository.refresh() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
