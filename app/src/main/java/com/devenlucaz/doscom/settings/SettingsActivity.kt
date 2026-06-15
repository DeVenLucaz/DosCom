package com.devenlucaz.doscom.settings

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.devenlucaz.doscom.BuildConfig
import com.devenlucaz.doscom.R
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.utils.ConfigManager
import com.devenlucaz.doscom.brain.BrainManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.devenlucaz.doscom.data.dataStore
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import com.devenlucaz.doscom.data.SettingsRepository
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class SettingsActivity : AppCompatActivity() {

    private lateinit var cardAlive: LinearLayout
    private lateinit var cardAwake: LinearLayout
    private lateinit var cardAware: LinearLayout
    @Inject lateinit var settingsRepo: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // Ensure BrainManager is initialized in case we started from launcher
        BrainManager.init(this)

        // Mode Section
        cardAlive = findViewById(R.id.cardAlive)
        cardAwake = findViewById(R.id.cardAwake)
        cardAware = findViewById(R.id.cardAware)

        val renderAlive = findViewById<View>(R.id.render_cardAlive)
        val renderAwake = findViewById<View>(R.id.render_cardAwake)
        val renderAware = findViewById<View>(R.id.render_cardAware)

        updateModeUI(ModeManager.getMode(this))

        val clickAlive = View.OnClickListener {
            ModeManager.setMode(this@SettingsActivity, CompanionMode.ALIVE)
            updateModeUI(CompanionMode.ALIVE)
            Toast.makeText(this, "Mode: ALIVE", Toast.LENGTH_SHORT).show()
        }
        val clickAwake = View.OnClickListener {
            ModeManager.setMode(this@SettingsActivity, CompanionMode.AWAKE)
            updateModeUI(CompanionMode.AWAKE)
            Toast.makeText(this, "Mode: AWAKE", Toast.LENGTH_SHORT).show()
        }
        val clickAware = View.OnClickListener {
            ModeManager.setMode(this@SettingsActivity, CompanionMode.AWARE)
            updateModeUI(CompanionMode.AWARE)
            Toast.makeText(this, "Mode: AWARE", Toast.LENGTH_SHORT).show()
        }

        cardAlive.setOnClickListener(clickAlive)
        renderAlive?.setOnClickListener(clickAlive)
        cardAwake.setOnClickListener(clickAwake)
        renderAwake?.setOnClickListener(clickAwake)
        cardAware.setOnClickListener(clickAware)
        renderAware?.setOnClickListener(clickAware)

        // Appearance Section
        val seekMascotSize = findViewById<SeekBar>(R.id.seekMascotSize)
        val seekAnimSpeed = findViewById<SeekBar>(R.id.seekAnimSpeed)

        lifecycleScope.launch {
            seekMascotSize.progress = settingsRepo.mascotScale.first()
            seekAnimSpeed.progress = settingsRepo.animSpeed.first()
        }

        seekMascotSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) lifecycleScope.launch { settingsRepo.setMascotScale(progress) }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        seekAnimSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) lifecycleScope.launch { settingsRepo.setAnimSpeed(progress) }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Behavior Section
        val spinnerSleepTimer = findViewById<Spinner>(R.id.spinnerSleepTimer)
        val spinnerGhostMode = findViewById<Spinner>(R.id.spinnerGhostMode)

        val sleepAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, arrayOf("1min", "5min", "10min", "Never"))
        sleepAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerSleepTimer.adapter = sleepAdapter



        val ghostAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, arrayOf("Interactive", "Semi-Ghost", "Full Ghost"))
        ghostAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerGhostMode.adapter = ghostAdapter

        spinnerSleepTimer.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                lifecycleScope.launch { settingsRepo.setSleepTimer(position) }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }



        spinnerGhostMode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                lifecycleScope.launch { settingsRepo.setGhostMode(position) }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        lifecycleScope.launch {
            spinnerSleepTimer.setSelection(settingsRepo.sleepTimer.first())
            spinnerGhostMode.setSelection(settingsRepo.ghostMode.first())
        }

        // Personality Section
        val spinnerMonth = findViewById<Spinner>(R.id.spinnerBirthMonth)
        val spinnerDay = findViewById<Spinner>(R.id.spinnerBirthDay)
        val btnResetBrain = findViewById<Button>(R.id.btnResetBrain)
        val tvInstallDate = findViewById<TextView>(R.id.tvInstallDate)

        val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val monthAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, months)
        monthAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerMonth.adapter = monthAdapter

        val days = (1..31).map { it.toString() }.toTypedArray()
        val dayAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, days)
        dayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerDay.adapter = dayAdapter

        val itemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val m = spinnerMonth.selectedItemPosition
                val d = spinnerDay.selectedItemPosition
                lifecycleScope.launch {
                    this@SettingsActivity.dataStore.edit {
                        it[SettingsRepository.BIRTHDAY_MONTH] = m
                        it[SettingsRepository.BIRTHDAY_DAY] = d
                    }
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        spinnerMonth.onItemSelectedListener = itemSelectedListener
        spinnerDay.onItemSelectedListener = itemSelectedListener

        lifecycleScope.launch {
            val savedMonth = this@SettingsActivity.dataStore.data.first()[SettingsRepository.BIRTHDAY_MONTH] ?: 0
            val savedDay = this@SettingsActivity.dataStore.data.first()[SettingsRepository.BIRTHDAY_DAY] ?: 0
            spinnerMonth.setSelection(savedMonth)
            spinnerDay.setSelection(savedDay)

            val installDateStr = this@SettingsActivity.dataStore.data.first()[SettingsRepository.INSTALL_DATE]
            if (installDateStr == null) {
                val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
                this@SettingsActivity.dataStore.edit { it[SettingsRepository.INSTALL_DATE] = dateStr }
                tvInstallDate.text = "DosCom has been with you since $dateStr"
            } else {
                tvInstallDate.text = "DosCom has been with you since $installDateStr"
            }
        }

        btnResetBrain.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset Brain?")
                .setMessage("This will erase all of DosCom's memories and learned behaviors. Are you sure?")
                .setPositiveButton("Reset") { _, _ ->
                    BrainManager.brain.reset(this)
                    Toast.makeText(this, "Brain Reset Successfully!", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // About Section
        val tvVersion = findViewById<TextView>(R.id.tvVersion)
        val btnResetAll = findViewById<Button>(R.id.btnResetAll)

        tvVersion.text = "Version 2.0.0"

        btnResetAll.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset All Settings?")
                .setMessage("Are you sure you want to revert to default settings?")
                .setPositiveButton("Reset") { _, _ -> Toast.makeText(this, "Settings Reset!", Toast.LENGTH_SHORT).show() }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun updateModeUI(mode: CompanionMode) {
        val unselectedBg = createBorderDrawable(Color.TRANSPARENT)
        cardAlive.background = unselectedBg
        cardAwake.background = unselectedBg
        cardAware.background = unselectedBg

        when (mode) {
            CompanionMode.ALIVE -> cardAlive.background = createBorderDrawable(Color.WHITE)
            CompanionMode.AWAKE -> cardAwake.background = createBorderDrawable(Color.parseColor("#00B4FF"))
            CompanionMode.AWARE -> cardAware.background = createBorderDrawable(Color.parseColor("#00FF88"))
        }
    }

    private fun createBorderDrawable(borderColor: Int): GradientDrawable {
        val drawable = GradientDrawable()
        drawable.shape = GradientDrawable.RECTANGLE
        drawable.cornerRadius = 16f
        drawable.setColor(Color.parseColor("#2A2A3E"))
        if (borderColor != Color.TRANSPARENT) {
            drawable.setStroke(4, borderColor)
        }
        return drawable
    }
}
