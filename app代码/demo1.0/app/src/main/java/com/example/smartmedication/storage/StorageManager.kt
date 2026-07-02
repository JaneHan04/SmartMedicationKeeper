package com.example.smartmedication.storage

import android.content.Context
import com.example.smartmedication.data.model.MedicationPlan
import com.example.smartmedication.data.model.MedicationRecord
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class StorageManager(private val context: Context) {

    private val gson = Gson()
    private val writeExecutor = Executors.newSingleThreadExecutor()
    private val configDir get() = File(context.filesDir, "config").also { it.mkdirs() }
    private val recordsDir get() = File(context.filesDir, "records").also { it.mkdirs() }

    // ========== 计划 ==========

    suspend fun loadPlans(): List<MedicationPlan> = withContext(Dispatchers.IO) {
        val file = File(configDir, "plans.json")
        if (!file.exists()) return@withContext emptyList()
        try {
            val json = file.readText()
            val type = object : TypeToken<List<MedicationPlan>>() {}.type
            gson.fromJson<List<MedicationPlan>>(json, type) ?: emptyList()
        } catch (e: Exception) { e.printStackTrace(); emptyList() }
    }

    suspend fun savePlans(plans: List<MedicationPlan>) = withContext(Dispatchers.IO) {
        try { File(configDir, "plans.json").writeText(gson.toJson(plans)) }
        catch (e: Exception) { e.printStackTrace() }
    }

    // ========== 记录 ==========

    suspend fun loadRecords(): List<MedicationRecord> = withContext(Dispatchers.IO) {
        val result = mutableListOf<MedicationRecord>()
        recordsDir.listFiles()?.filter { it.extension == "jsonl" }?.forEach { file ->
            try {
                file.readLines().forEach { line ->
                    if (line.isNotBlank())
                        gson.fromJson(line, MedicationRecord::class.java)?.let { result.add(it) }
                }
            } catch (e: Exception) { e.printStackTrace() }
        }
        result.sortedByDescending { it.time }
    }

    fun appendRecord(record: MedicationRecord) {
        writeExecutor.execute {
            try {
                val month = record.time.substring(0, 7)
                File(recordsDir, "medication_$month.jsonl").appendText(gson.toJson(record) + "\n")
            } catch (e: Exception) { e.printStackTrace() }
        }
    }
}
