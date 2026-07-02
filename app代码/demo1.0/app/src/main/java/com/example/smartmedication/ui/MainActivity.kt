package com.example.smartmedication.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.smartmedication.R
import com.example.smartmedication.ble.WifiConnectDialog
import com.example.smartmedication.data.repository.PlanRepository
import com.example.smartmedication.data.repository.RecordRepository
import com.example.smartmedication.databinding.ActivityMainBinding
import com.example.smartmedication.storage.StorageManager
import com.example.smartmedication.reminder.SoundSettingsDialog
import com.example.smartmedication.ui.plan.PlanFragment
import com.example.smartmedication.ui.record.RecordFragment
import com.example.smartmedication.ui.serial.SerialFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    val storageManager: StorageManager by lazy { StorageManager(applicationContext) }

    // Fragment 实例
    private val planFragment = PlanFragment()
    private val recordFragment = RecordFragment()
    private val serialFragment = SerialFragment()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 自动适配系统栏（状态栏+导航栏）
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, 0)
            // Toolbar 顶部留出状态栏高度
            binding.toolbar.setPadding(0, systemBars.top, 0, 0)
            // 底部导航避开虚拟按键
            binding.bottomNav.setPadding(0, 0, 0, systemBars.bottom)
            insets
        }

        // 设置 Toolbar
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        // TCP Server由串口监控页手动启动，此处不做任何操作

        // 初始化存储并显示默认页面
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                PlanRepository.init(storageManager, this@MainActivity)
                RecordRepository.init(storageManager)
            }
            // 注册所有已启用计划提醒
            PlanRepository.scheduleAllPlans(this@MainActivity)
            showFragment(planFragment)
        }

        // DEBUG: 快速跳转服药提醒页面（后续删除）
        binding.btnDebugReminder.setOnClickListener {
            val plans = com.example.smartmedication.data.repository.PlanRepository.plans.value
            val plan = plans.firstOrNull { it.enabled && it.drugs.isNotEmpty() } ?: plans.firstOrNull { it.drugs.isNotEmpty() }
            if (plan != null) {
                val intent = android.content.Intent(this, com.example.smartmedication.reminder.TimeReminderActivity::class.java)
                intent.putExtra("plan_id", plan.id)
                intent.putExtra("drug_index", 0)
                intent.putExtra("request_code", 999)
                startActivity(intent)
            } else {
                android.widget.Toast.makeText(this, "请先创建服药计划", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        // 声音设置按钮
        binding.btnSoundSettings.setOnClickListener {
            SoundSettingsDialog.show(this)
        }

        // 底栏导航切换
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_plan -> showFragment(planFragment)
                R.id.nav_record -> showFragment(recordFragment)
                R.id.nav_serial -> showFragment(serialFragment)
            }
            true
        }
    }

    private fun showFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }
}
