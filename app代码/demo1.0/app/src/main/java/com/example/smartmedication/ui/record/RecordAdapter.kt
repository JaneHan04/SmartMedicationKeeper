package com.example.smartmedication.ui.record

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.smartmedication.R
import com.example.smartmedication.data.model.MedicationRecord
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 服药记录适配器 — 按日期分组，每天一张卡片
 * 实现多 ViewType：日期标题 + 记录条目
 */
class RecordAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_DATE_HEADER = 0
        private const val TYPE_RECORD_ITEM = 1
    }

    // 扁平化数据：[日期标题, 记录1, 记录2, ..., 日期标题, 记录1, ...]
    private var items = listOf<Any>()

    fun updateData(grouped: List<Pair<String, List<MedicationRecord>>>) {
        val flat = mutableListOf<Any>()
        for ((date, records) in grouped) {
            flat.add(date) // 日期标题
            flat.addAll(records)
        }
        items = flat
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return if (items[position] is String) TYPE_DATE_HEADER else TYPE_RECORD_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_DATE_HEADER) {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_record_header, parent, false)
            DateHeaderHolder(view)
        } else {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_record, parent, false)
            RecordItemHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is DateHeaderHolder -> {
                val dateStr = items[position] as String
                holder.bind(dateStr)
            }
            is RecordItemHolder -> {
                val record = items[position] as MedicationRecord
                holder.bind(record)
            }
        }
    }

    override fun getItemCount(): Int = items.size

    /** 日期标题 ViewHolder */
    class DateHeaderHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val textDate: TextView = itemView.findViewById(R.id.text_date_header)

        fun bind(dateStr: String) {
            try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val outputFormat = SimpleDateFormat("yyyy年MM月dd日 EEEE", Locale.CHINESE)
                val date = inputFormat.parse(dateStr)
                textDate.text = if (date != null) outputFormat.format(date) else dateStr
            } catch (e: Exception) {
                textDate.text = dateStr
            }
        }
    }

    /** 记录条目 ViewHolder */
    class RecordItemHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val textTime: TextView = itemView.findViewById(R.id.text_record_time)
        private val textDrugs: TextView = itemView.findViewById(R.id.text_record_drugs)
        private val dotStatus: View = itemView.findViewById(R.id.dot_status)
        private val textStatus: TextView = itemView.findViewById(R.id.text_record_status)

        fun bind(record: MedicationRecord) {
            // 时间（如 08:00）
            try {
                textTime.text = record.time.substring(11, 16)
            } catch (e: Exception) {
                textTime.text = record.time
            }

            // 药品 + 剂量（如「布洛芬 1片 + 维生素D 2粒」）
            textDrugs.text = record.drugs.zip(record.doses)
                .joinToString(" + ") { (name, dose) -> "$name $dose" }

            // 状态颜色和文字
            val statusColor = when (record.status) {
                com.example.smartmedication.data.model.RecordStatus.CONFIRMED,
                com.example.smartmedication.data.model.RecordStatus.RETRIEVED -> R.color.status_confirmed
                com.example.smartmedication.data.model.RecordStatus.SNOOZE -> R.color.status_snooze
                com.example.smartmedication.data.model.RecordStatus.SKIPPED -> R.color.status_skipped
                com.example.smartmedication.data.model.RecordStatus.MISSED -> R.color.status_missed
                com.example.smartmedication.data.model.RecordStatus.DISPENSED -> R.color.status_dispensed
            }
            val colorInt = ContextCompat.getColor(itemView.context, statusColor)
            dotStatus.background = dotStatus.background.mutate().apply { setTint(colorInt) }
            textStatus.setTextColor(colorInt)
            val statusText = if (record.status == com.example.smartmedication.data.model.RecordStatus.SKIPPED && record.note.isNotEmpty())
                "${record.status.label}（${record.note}）"
            else record.status.label
            textStatus.text = statusText
        }
    }
}
