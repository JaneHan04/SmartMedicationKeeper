package com.example.smartmedication.data.repository

import com.example.smartmedication.data.model.MedicationRecord
import com.example.smartmedication.storage.StorageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 服药记录数据仓库（单例）
 */
object RecordRepository {
    private var storageManager: StorageManager? = null
    private val _records = MutableStateFlow<List<MedicationRecord>>(emptyList())
    val records: StateFlow<List<MedicationRecord>> = _records

    /** 初始化 */
    suspend fun init(storage: StorageManager) {
        storageManager = storage
        _records.value = storage.loadRecords()
    }

    /** 刷新数据 */
    suspend fun refresh() {
        storageManager?.let {
            _records.value = it.loadRecords()
        }
    }

    /** 添加一条记录 */
    fun add(record: MedicationRecord) {
        val newList = _records.value.toMutableList()
        newList.add(0, record)
        _records.value = newList
        storageManager?.appendRecord(record)
    }

    /** 按日期分组 */
    fun getGroupedByDate(): List<Pair<String, List<MedicationRecord>>> {
        return _records.value
            .groupBy { it.time.substring(0, 10) } // yyyy-MM-dd
            .toList()
            .sortedByDescending { it.first }
    }
}
