package com.devenlucaz.doscom.settings

import android.Manifest
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.lifecycle.lifecycleScope
import com.devenlucaz.doscom.BuildConfig
import com.devenlucaz.doscom.R
import com.devenlucaz.doscom.ai.MeaningPackManager
import com.devenlucaz.doscom.brain.AppPreferenceMemory
import com.devenlucaz.doscom.brain.BrainAutonomy
import com.devenlucaz.doscom.brain.BrainManager
import com.devenlucaz.doscom.brain.CompanionPacePreset
import com.devenlucaz.doscom.brain.LifeLoopEngine
import com.devenlucaz.doscom.brain.PersonalityGrowth
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.mode.CompanionMode
import com.devenlucaz.doscom.mode.ModeManager
import com.devenlucaz.doscom.personality.EmotionalMemory
import com.devenlucaz.doscom.service.ServiceManager
import com.devenlucaz.doscom.audio.SoundChirpEngine
import com.devenlucaz.doscom.data.DosComBackupManager
import com.devenlucaz.doscom.systems.BirthdaySystem
import com.devenlucaz.doscom.systems.DiscoverySystem
import com.devenlucaz.doscom.systems.HomeCornerSystem
import com.devenlucaz.doscom.systems.ToddlerGrowthStage
import com.devenlucaz.doscom.utils.BiometricGuard
import com.devenlucaz.doscom.utils.HapticFeedbackHelper
import com.devenlucaz.doscom.vernux.DosComIntentCatalog
import com.devenlucaz.doscom.vernux.VernuxStore
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import com.devenlucaz.doscom.utils.PermissionHelper
import com.devenlucaz.doscom.utils.ScreenshotHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class SettingsActivity : AppCompatActivity() {

    private lateinit var cardAlive: LinearLayout
    private lateinit var cardAwake: LinearLayout
    private lateinit var cardAware: LinearLayout
    private var heroOrb: View? = null
    private var tvSettingsHeroStatus: TextView? = null
    private var tvMascotSizeVal: TextView? = null
    private var tvAnimSpeedVal: TextView? = null
    private var tvPermissionSummary: TextView? = null
    private var tvBrainStatus: TextView? = null
    private var tvMeaningPackStatus: TextView? = null
    private var btnMeaningPackAction: Button? = null
    private var btnVerifyMeaningPack: Button? = null
    private var btnGrantUsageAccess: Button? = null
    private var seekMascotSizeRef: SeekBar? = null
    private var spinnerGhostModeRef: Spinner? = null
    private var spinnerSleepTimerRef: Spinner? = null
    private var spinnersReady = false
    @Volatile private var biometricLockEnabled = false
    @Volatile private var isDownloadingMeaningPack = false
    private var btnGrantScreenCapture: Button? = null
    private var btnOpenAccessibility: Button? = null
    private var btnGrantNotificationAccess: Button? = null
    private var btnGrantMic: Button? = null
    private var btnGrantPostNotifs: Button? = null
    private var btnBatteryOptimization: Button? = null
    private var btnOpenAppInfo: Button? = null
    @Inject lateinit var settingsRepo: SettingsRepository

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Toast.makeText(
            this,
            if (granted) "Voice Microphone enabled ✓" else "Mic permission denied — check App Info",
            Toast.LENGTH_SHORT
        ).show()
        refreshPermissionSection()
    }

    private val postNotifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Toast.makeText(
            this,
            if (granted) "Notifications enabled ✓" else "Notification permission denied — check App Notifications",
            Toast.LENGTH_SHORT
        ).show()
        refreshPermissionSection()
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenshotHelper.onPermissionResult(result.resultCode, result.data)
            try {
                ServiceManager.refreshOverlayNotification(this)
            } catch (_: Exception) {
            }
            Toast.makeText(this, "Screen Vision enabled!", Toast.LENGTH_SHORT).show()
        }
        refreshPermissionSection()
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val res = DosComBackupManager.exportToUri(this@SettingsActivity, uri)
            res.onSuccess { bytes ->
                Toast.makeText(this@SettingsActivity, "Backup saved (${bytes / 1024} KB) ✓", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(this@SettingsActivity, "Backup failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val res = DosComBackupManager.importFromUri(this@SettingsActivity, uri)
            res.onSuccess { summary ->
                refreshBrainStatus()
                Toast.makeText(this@SettingsActivity, "Imported: $summary ✓", Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(this@SettingsActivity, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // Ensure BrainManager & persistent mind stores are loaded without blocking UI thread
        BrainManager.initAsync(this)
        AppPreferenceMemory.warmup(this)
        HomeCornerSystem.warmup(this)
        VernuxStore.warmup(this)

        // Hero & Mode Section
        heroOrb = findViewById(R.id.heroOrb)
        tvSettingsHeroStatus = findViewById(R.id.tvSettingsHeroStatus)
        tvMascotSizeVal = findViewById(R.id.tvMascotSizeVal)
        tvAnimSpeedVal = findViewById(R.id.tvAnimSpeedVal)
        cardAlive = findViewById(R.id.cardAlive)
        cardAwake = findViewById(R.id.cardAwake)
        cardAware = findViewById(R.id.cardAware)

        val renderAlive = findViewById<View>(R.id.render_cardAlive)
        val renderAwake = findViewById<View>(R.id.render_cardAwake)
        val renderAware = findViewById<View>(R.id.render_cardAware)

        renderAlive?.background = createOrbDrawable(Color.parseColor("#00FFFF"))
        renderAwake?.background = createOrbDrawable(Color.parseColor("#00B4FF"))
        renderAware?.background = createOrbDrawable(Color.parseColor("#00FF88"))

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
        seekMascotSizeRef = seekMascotSize

        seekMascotSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvMascotSizeVal?.text = formatMascotSizePercent(progress)
                if (fromUser) lifecycleScope.launch { settingsRepo.setMascotScale(progress) }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        seekAnimSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvAnimSpeedVal?.text = formatAnimSpeedLabel(progress)
                if (fromUser) lifecycleScope.launch { settingsRepo.setAnimSpeed(progress) }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Behavior & Pace Section
        val spinnerPacePreset = findViewById<Spinner>(R.id.spinnerPacePreset)
        val spinnerSleepTimer = findViewById<Spinner>(R.id.spinnerSleepTimer)
        val spinnerGhostMode = findViewById<Spinner>(R.id.spinnerGhostMode)
        spinnerSleepTimerRef = spinnerSleepTimer
        spinnerGhostModeRef = spinnerGhostMode
        val switchPassiveObservation = findViewById<SwitchCompat>(R.id.switchPassiveObservation)
        val switchPropsEnabled = findViewById<SwitchCompat>(R.id.switchPropsEnabled)
        val switchAwareUse3D = findViewById<SwitchCompat>(R.id.switchAwareUse3D)

        val pacePresets = arrayOf(
            CompanionPacePreset.BALANCED,
            CompanionPacePreset.PLAYFUL,
            CompanionPacePreset.CALM
        )
        val paceAdapter = ArrayAdapter(this, R.layout.spinner_item_cosmic, pacePresets.map { it.displayLabel })
        paceAdapter.setDropDownViewResource(R.layout.spinner_dropdown_cosmic)
        spinnerPacePreset.adapter = paceAdapter

        val sleepAdapter = ArrayAdapter(this, R.layout.spinner_item_cosmic, arrayOf("1 min", "5 min", "10 min", "Never"))
        sleepAdapter.setDropDownViewResource(R.layout.spinner_dropdown_cosmic)
        spinnerSleepTimer.adapter = sleepAdapter

        val ghostAdapter = ArrayAdapter(
            this,
            R.layout.spinner_item_cosmic,
            arrayOf("Interactive (Compact Hit-Box)", "Semi-Ghost (Smart Auto-Yield)", "Full Ghost (Silent Pass-Through)")
        )
        ghostAdapter.setDropDownViewResource(R.layout.spinner_dropdown_cosmic)
        spinnerGhostMode.adapter = ghostAdapter

        // Personality Section
        val spinnerMonth = findViewById<Spinner>(R.id.spinnerBirthMonth)
        val spinnerDay = findViewById<Spinner>(R.id.spinnerBirthDay)
        val btnViewDiscoveries = findViewById<Button>(R.id.btnViewDiscoveries)
        val btnResetBrain = findViewById<Button>(R.id.btnResetBrain)
        val tvInstallDate = findViewById<TextView>(R.id.tvInstallDate)

        // Spark Core & Extensions Section (inside collapsible Advanced Mind, Packs & Backups drawer)
        val btnToggleAdvancedSettings = findViewById<Button>(R.id.btnToggleAdvancedSettings)
        val panelAdvancedSettings = findViewById<LinearLayout>(R.id.panelAdvancedSettings)
        btnToggleAdvancedSettings.setOnClickListener {
            val opening = panelAdvancedSettings.visibility != View.VISIBLE
            panelAdvancedSettings.visibility = if (opening) View.VISIBLE else View.GONE
            btnToggleAdvancedSettings.text = if (opening) {
                "Advanced Mind, Packs & Backups ▴"
            } else {
                "Advanced Mind, Packs & Backups ▾"
            }
        }
        tvBrainStatus = findViewById(R.id.tvBrainStatus)
        val switchSmartReply = findViewById<SwitchCompat>(R.id.switchSmartReply)
        val switchCaretaker = findViewById<SwitchCompat>(R.id.switchCaretaker)
        val switchHaptics = findViewById<SwitchCompat>(R.id.switchHaptics)
        val switchChirps = findViewById<SwitchCompat>(R.id.switchChirps)
        val switchBiometricLock = findViewById<SwitchCompat>(R.id.switchBiometricLock)
        val btnCommandCheatSheet = findViewById<Button>(R.id.btnCommandCheatSheet)
        val btnExportBackup = findViewById<Button>(R.id.btnExportBackup)
        val btnImportBackup = findViewById<Button>(R.id.btnImportBackup)
        tvMeaningPackStatus = findViewById(R.id.tvMeaningPackStatus)
        btnMeaningPackAction = findViewById(R.id.btnMeaningPackAction)
        btnVerifyMeaningPack = findViewById(R.id.btnVerifyMeaningPack)
        val switchCustomAi = findViewById<SwitchCompat>(R.id.switchCustomAi)
        val panelCustomAi = findViewById<LinearLayout>(R.id.panelCustomAi)
        val btnPresetLlamdrop = findViewById<Button>(R.id.btnPresetLlamdrop)
        val etCustomAiUrl = findViewById<EditText>(R.id.etCustomAiUrl)
        val etCustomAiModel = findViewById<EditText>(R.id.etCustomAiModel)
        val etCustomAiKey = findViewById<EditText>(R.id.etCustomAiKey)
        val btnSaveCustomAi = findViewById<Button>(R.id.btnSaveCustomAi)

        val months = arrayOf("Not Set", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val monthAdapter = ArrayAdapter(this, R.layout.spinner_item_cosmic, months)
        monthAdapter.setDropDownViewResource(R.layout.spinner_dropdown_cosmic)
        spinnerMonth.adapter = monthAdapter

        val days = (listOf("—") + (1..31).map { it.toString() }).toTypedArray()
        val dayAdapter = ArrayAdapter(this, R.layout.spinner_item_cosmic, days)
        dayAdapter.setDropDownViewResource(R.layout.spinner_dropdown_cosmic)
        spinnerDay.adapter = dayAdapter

        spinnersReady = false

        spinnerPacePreset.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!spinnersReady) return
                val preset = pacePresets.getOrElse(position) { CompanionPacePreset.BALANCED }
                lifecycleScope.launch { settingsRepo.setPacePreset(preset.name) }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spinnerSleepTimer.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!spinnersReady) return
                lifecycleScope.launch { settingsRepo.setSleepTimer(position) }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spinnerGhostMode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!spinnersReady) return
                lifecycleScope.launch { settingsRepo.setGhostMode(position) }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val birthdaySelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!spinnersReady) return
                val m = spinnerMonth.selectedItemPosition
                val d = spinnerDay.selectedItemPosition
                lifecycleScope.launch {
                    settingsRepo.setBirthday(m, d)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        spinnerMonth.onItemSelectedListener = birthdaySelectedListener
        spinnerDay.onItemSelectedListener = birthdaySelectedListener

        switchPassiveObservation.setOnCheckedChangeListener { _, isChecked ->
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch { settingsRepo.setPassiveObservation(isChecked) }
        }

        switchPropsEnabled.visibility = android.view.View.GONE
        switchPropsEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch { settingsRepo.setPropsEnabled(isChecked) }
        }

        switchAwareUse3D.setOnCheckedChangeListener { _, isChecked ->
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch { settingsRepo.setAwareUse3D(isChecked) }
        }

        switchSmartReply.setOnCheckedChangeListener { _, isChecked ->
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch { settingsRepo.setSmartReplyEnabled(isChecked) }
        }

        switchCaretaker.setOnCheckedChangeListener { _, isChecked ->
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch { settingsRepo.setCaretakerEnabled(isChecked) }
        }

        switchHaptics.setOnCheckedChangeListener { _, isChecked ->
            HapticFeedbackHelper.hapticsEnabled = isChecked
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch { settingsRepo.setHapticsEnabled(isChecked) }
        }

        switchChirps.setOnCheckedChangeListener { _, isChecked ->
            SoundChirpEngine.chirpsEnabled = isChecked
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch { settingsRepo.setChirpsEnabled(isChecked) }
            if (isChecked) SoundChirpEngine.play(this, SoundChirpEngine.Chirp.HAPPY)
        }

        btnCommandCheatSheet.setOnClickListener {
            val message = buildString {
                for (domain in com.devenlucaz.doscom.vernux.IntentDomain.values()) {
                    appendLine("▸ ${domain.name}")
                    DosComIntentCatalog.PATTERNS
                        .filter { it.domain == domain }
                        .forEach { p ->
                            appendLine("  • \"${p.example}\" — ${p.label}")
                        }
                    appendLine()
                }
                append("Tip: Tap \"Did you mean?\" bubbles so DosCom learns your slang locally!")
            }
            AlertDialog.Builder(this)
                .setTitle("What Can I Tell DosCom?")
                .setMessage(message)
                .setPositiveButton("Got it", null)
                .show()
        }

        btnExportBackup.setOnClickListener {
            BiometricGuard.authorizeIfEnabled(
                activity = this,
                lockEnabled = biometricLockEnabled,
                title = "Authorize Backup Export",
                subtitle = "Confirm device lock to export brain & mind memory"
            ) {
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                exportBackupLauncher.launch("doscom-backup-$stamp.json")
            }
        }

        btnImportBackup.setOnClickListener {
            BiometricGuard.authorizeIfEnabled(
                activity = this,
                lockEnabled = biometricLockEnabled,
                title = "Authorize Backup Import",
                subtitle = "Confirm device lock to overwrite current brain & mind data"
            ) {
                importBackupLauncher.launch(arrayOf("application/json", "*/*"))
            }
        }

        switchBiometricLock.setOnCheckedChangeListener { _, isChecked ->
            if (!spinnersReady) return@setOnCheckedChangeListener
            if (isChecked && !BiometricGuard.canAuthenticate(this)) {
                Toast.makeText(this, "Set a phone PIN/fingerprint in Android Settings first.", Toast.LENGTH_SHORT).show()
                switchBiometricLock.isChecked = false
                return@setOnCheckedChangeListener
            }
            biometricLockEnabled = isChecked
            lifecycleScope.launch { settingsRepo.setBiometricLockEnabled(isChecked) }
        }

        btnMeaningPackAction?.setOnClickListener {
            if (isDownloadingMeaningPack) return@setOnClickListener
            if (MeaningPackManager.isInstalled(this)) {
                AlertDialog.Builder(this)
                    .setTitle("Delete Smart Meaning Pack?")
                    .setMessage("Frees ~22.4 MB storage and returns DosCom to crisp <1 ms command matching only.")
                    .setPositiveButton("Delete") { _, _ ->
                        MeaningPackManager.deletePack(this)
                        refreshMeaningPackSection()
                        refreshBrainStatus()
                        Toast.makeText(this, "Smart Meaning Pack removed ✓", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            } else {
                isDownloadingMeaningPack = true
                btnMeaningPackAction?.isEnabled = false
                btnMeaningPackAction?.text = "Downloading 0%..."
                lifecycleScope.launch {
                    val res = MeaningPackManager.downloadAndInstall(this@SettingsActivity) { pct ->
                        runOnUiThread {
                            btnMeaningPackAction?.text = "Downloading $pct%..."
                        }
                    }
                    isDownloadingMeaningPack = false
                    btnMeaningPackAction?.isEnabled = true
                    res.onSuccess {
                        Toast.makeText(this@SettingsActivity, "Smart Meaning Pack installed ✓", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(this@SettingsActivity, "Pack install failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                    refreshMeaningPackSection()
                    refreshBrainStatus()
                }
            }
        }

        btnVerifyMeaningPack?.setOnClickListener {
            lifecycleScope.launch {
                val (ok, msg) = MeaningPackManager.verifyInstalledPack(this@SettingsActivity)
                Toast.makeText(this@SettingsActivity, if (ok) msg else "Pack check failed: $msg", Toast.LENGTH_LONG).show()
                refreshMeaningPackSection()
            }
        }
        refreshMeaningPackSection()

        switchCustomAi.setOnCheckedChangeListener { _, isChecked ->
            panelCustomAi.visibility = if (isChecked) View.VISIBLE else View.GONE
            if (!spinnersReady) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                settingsRepo.setCustomAiConfig(
                    enabled = isChecked,
                    url = etCustomAiUrl.text.toString(),
                    model = etCustomAiModel.text.toString(),
                    key = etCustomAiKey.text.toString()
                )
            }
        }

        btnPresetLlamdrop.setOnClickListener {
            etCustomAiUrl.setText(SettingsRepository.DEFAULT_LOCAL_AI_URL)
            etCustomAiModel.setText("")
            etCustomAiKey.setText("")
            Toast.makeText(this, "llamdrop localhost preset filled!", Toast.LENGTH_SHORT).show()
        }

        btnSaveCustomAi.setOnClickListener {
            lifecycleScope.launch {
                settingsRepo.setCustomAiConfig(
                    enabled = switchCustomAi.isChecked,
                    url = etCustomAiUrl.text.toString(),
                    model = etCustomAiModel.text.toString(),
                    key = etCustomAiKey.text.toString()
                )
                Toast.makeText(this@SettingsActivity, "AI Link saved!", Toast.LENGTH_SHORT).show()
            }
        }

        lifecycleScope.launch {
            DiscoverySystem.ensureLoaded(this@SettingsActivity)
            AppPreferenceMemory.ensureLoaded(this@SettingsActivity)
            HomeCornerSystem.ensureLoaded(this@SettingsActivity)
            val initSize = settingsRepo.mascotScale.first()
            val initSpeed = settingsRepo.animSpeed.first()
            seekMascotSize.progress = initSize
            seekAnimSpeed.progress = initSpeed
            tvMascotSizeVal?.text = formatMascotSizePercent(initSize)
            tvAnimSpeedVal?.text = formatAnimSpeedLabel(initSpeed)
            switchPassiveObservation.isChecked = settingsRepo.passiveObservation.first()
            switchPropsEnabled.isChecked = settingsRepo.propsEnabled.first()
            switchAwareUse3D.isChecked = settingsRepo.awareUse3D.first()
            switchSmartReply.isChecked = settingsRepo.smartReplyEnabled.first()
            switchCaretaker.isChecked = settingsRepo.caretakerEnabled.first()
            val hapticsOn = settingsRepo.hapticsEnabled.first()
            val chirpsOn = settingsRepo.chirpsEnabled.first()
            switchHaptics.isChecked = hapticsOn
            switchChirps.isChecked = chirpsOn
            val lockOn = settingsRepo.biometricLockEnabled.first()
            biometricLockEnabled = lockOn
            switchBiometricLock.isChecked = lockOn
            HapticFeedbackHelper.hapticsEnabled = hapticsOn
            SoundChirpEngine.chirpsEnabled = chirpsOn
            val customEnabled = settingsRepo.customAiEnabled.first()
            switchCustomAi.isChecked = customEnabled
            panelCustomAi.visibility = if (customEnabled) View.VISIBLE else View.GONE
            etCustomAiUrl.setText(settingsRepo.customAiUrl.first())
            etCustomAiModel.setText(settingsRepo.customAiModel.first())
            etCustomAiKey.setText(settingsRepo.customAiKey.first())

            val savedPaceName = settingsRepo.pacePreset.first()
            val pacePos = pacePresets.indexOfFirst { it.name == savedPaceName }.let { if (it >= 0) it else 0 }
            val sleepPos = settingsRepo.sleepTimer.first().coerceIn(0, 3)
            val ghostPos = settingsRepo.ghostMode.first().coerceIn(0, 2)
            val savedMonth = settingsRepo.birthdayMonth.first().coerceIn(0, 12)
            val savedDay = settingsRepo.birthdayDay.first().coerceIn(0, 31)

            spinnerPacePreset.setSelection(pacePos, false)
            spinnerSleepTimer.setSelection(sleepPos, false)
            spinnerGhostMode.setSelection(ghostPos, false)
            spinnerMonth.setSelection(savedMonth, false)
            spinnerDay.setSelection(savedDay, false)

            spinnerSleepTimer.post { spinnersReady = true }
            btnViewDiscoveries.text = "ToyBox Discoveries (${DiscoverySystem.getCollectionSnapshot().size})"
            refreshBrainStatus()

            val existingInstallDate = settingsRepo.installDate.first()
            val displayDate = if (existingInstallDate == null) {
                val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                settingsRepo.ensureInstallDate(dateStr)
                dateStr
            } else {
                existingInstallDate
            }
            tvInstallDate.text = "DosCom has been with you since $displayDate"
        }

        btnViewDiscoveries.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("ToyBox Discoveries")
                .setMessage(DiscoverySystem.formatCollectionSummary())
                .setPositiveButton("OK", null)
                .setNeutralButton("Clear") { _, _ ->
                    DiscoverySystem.clear(this)
                    btnViewDiscoveries.text = "ToyBox Discoveries (0)"
                    Toast.makeText(this, "Discoveries cleared", Toast.LENGTH_SHORT).show()
                }
                .show()
        }

        btnResetBrain.text = "Selective Reset..."
        btnResetBrain.setOnClickListener {
            BiometricGuard.authorizeIfEnabled(
                activity = this,
                lockEnabled = biometricLockEnabled,
                title = "Authorize Mind Reset",
                subtitle = "Confirm device lock to reset brain or learned memory"
            ) {
                val options = arrayOf(
                    "Reset SNN Brain Weights Only",
                    "Reset Learned Phrases & Style (Vernux)",
                    "Reset Habits, Corner & Autonomy",
                    "Reset ToyBox Discoveries",
                    "Reset All Brain & Mind Data"
                )
                AlertDialog.Builder(this)
                    .setTitle("Choose What to Reset")
                    .setItems(options) { _, which ->
                        lifecycleScope.launch {
                            when (which) {
                                0 -> {
                                    withContext(Dispatchers.IO) { BrainManager.brain.reset(this@SettingsActivity) }
                                    Toast.makeText(this@SettingsActivity, "SNN Brain reset ✓", Toast.LENGTH_SHORT).show()
                                }
                                1 -> {
                                    VernuxStore.reset(this@SettingsActivity)
                                    Toast.makeText(this@SettingsActivity, "Learned phrases & style cleared ✓", Toast.LENGTH_SHORT).show()
                                }
                                2 -> {
                                    AppPreferenceMemory.reset(this@SettingsActivity)
                                    HomeCornerSystem.reset(this@SettingsActivity)
                                    BrainAutonomy.reset(this@SettingsActivity)
                                    Toast.makeText(this@SettingsActivity, "Habits, corner & autonomy cleared ✓", Toast.LENGTH_SHORT).show()
                                }
                                3 -> {
                                    DiscoverySystem.clear(this@SettingsActivity)
                                    btnViewDiscoveries.text = "ToyBox Discoveries (0)"
                                    Toast.makeText(this@SettingsActivity, "Discoveries cleared ✓", Toast.LENGTH_SHORT).show()
                                }
                                4 -> {
                                    withContext(Dispatchers.IO) { BrainManager.brain.reset(this@SettingsActivity) }
                                    PersonalityGrowth.reset(this@SettingsActivity)
                                    AppPreferenceMemory.reset(this@SettingsActivity)
                                    HomeCornerSystem.reset(this@SettingsActivity)
                                    BrainAutonomy.reset(this@SettingsActivity)
                                    VernuxStore.reset(this@SettingsActivity)
                                    Toast.makeText(this@SettingsActivity, "All brain & mind data reset ✓", Toast.LENGTH_SHORT).show()
                                }
                            }
                            refreshBrainStatus()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }

        // Permissions Section
        tvPermissionSummary = findViewById(R.id.tvPermissionSummary)
        btnGrantUsageAccess = findViewById(R.id.btnGrantUsageAccess)
        btnGrantScreenCapture = findViewById(R.id.btnGrantScreenCapture)
        btnOpenAccessibility = findViewById(R.id.btnOpenAccessibility)
        btnGrantNotificationAccess = findViewById(R.id.btnGrantNotificationAccess)
        btnGrantMic = findViewById(R.id.btnGrantMic)
        btnGrantPostNotifs = findViewById(R.id.btnGrantPostNotifs)
        btnBatteryOptimization = findViewById(R.id.btnBatteryOptimization)
        btnOpenAppInfo = findViewById(R.id.btnOpenAppInfo)

        btnGrantUsageAccess?.setOnClickListener {
            PermissionHelper.openUsageAccessSettings(this)
        }
        btnGrantScreenCapture?.setOnClickListener {
            ScreenshotHelper.createScreenCaptureIntent(this)?.let { intent ->
                screenCaptureLauncher.launch(intent)
            }
        }
        btnOpenAccessibility?.setOnClickListener {
            PermissionHelper.openAccessibilitySettings(this)
        }
        btnGrantNotificationAccess?.setOnClickListener {
            PermissionHelper.openNotificationListenerSettings(this)
        }
        btnGrantMic?.setOnClickListener {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        btnGrantPostNotifs?.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PermissionHelper.openAppNotificationSettings(this)
            }
        }
        btnBatteryOptimization?.setOnClickListener {
            com.devenlucaz.doscom.utils.BatteryOptimizationHelper.requestBatteryExemption(this)
        }
        btnOpenAppInfo?.setOnClickListener {
            PermissionHelper.openAppInfoSettings(this)
        }
        refreshPermissionSection()

        // About Section
        val tvVersion = findViewById<TextView>(R.id.tvVersion)
        val btnResetAll = findViewById<Button>(R.id.btnResetAll)

        tvVersion.text = "Version ${BuildConfig.VERSION_NAME}"

        btnResetAll.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset All Settings?")
                .setMessage("Are you sure you want to revert to default settings?")
                .setPositiveButton("Reset") { _, _ ->
                    BiometricGuard.authorizeIfEnabled(
                        activity = this,
                        lockEnabled = biometricLockEnabled,
                        title = "Authorize Full Reset",
                        subtitle = "Confirm device lock to reset all DosCom data"
                    ) {
                        lifecycleScope.launch {
                            spinnersReady = false
                            settingsRepo.resetAllSettings()
                            biometricLockEnabled = false
                            EmotionalMemory.reset(this@SettingsActivity)
                            PersonalityGrowth.reset(this@SettingsActivity)
                            AppPreferenceMemory.reset(this@SettingsActivity)
                            HomeCornerSystem.reset(this@SettingsActivity)
                            BrainAutonomy.reset(this@SettingsActivity)
                            VernuxStore.reset(this@SettingsActivity)
                            DiscoverySystem.clear(this@SettingsActivity)
                            ModeManager.setMode(this@SettingsActivity, CompanionMode.ALIVE)

                            updateModeUI(CompanionMode.ALIVE)
                            seekMascotSize.progress = 7
                            seekAnimSpeed.progress = 2
                            tvMascotSizeVal?.text = formatMascotSizePercent(7)
                            tvAnimSpeedVal?.text = formatAnimSpeedLabel(2)
                            switchPassiveObservation.isChecked = true
                            switchPropsEnabled.isChecked = false
                            switchAwareUse3D.isChecked = true
                            switchSmartReply.isChecked = true
                            switchCaretaker.isChecked = true
                            switchHaptics.isChecked = true
                            switchChirps.isChecked = false
                            switchBiometricLock.isChecked = false
                            HapticFeedbackHelper.hapticsEnabled = true
                            SoundChirpEngine.chirpsEnabled = false
                            switchCustomAi.isChecked = false
                            panelCustomAi.visibility = View.GONE
                            etCustomAiUrl.setText(SettingsRepository.DEFAULT_LOCAL_AI_URL)
                            etCustomAiModel.setText("")
                            etCustomAiKey.setText("")
                            btnViewDiscoveries.text = "ToyBox Discoveries (0)"
                            spinnerPacePreset.setSelection(0, false)
                            spinnerSleepTimer.setSelection(1, false)
                            spinnerGhostMode.setSelection(0, false)
                            spinnerMonth.setSelection(0, false)
                            spinnerDay.setSelection(0, false)
                            spinnerSleepTimer.post { spinnersReady = true }
                            refreshBrainStatus()

                            Toast.makeText(this@SettingsActivity, "Settings Reset!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun formatMascotSizePercent(progress: Int): String {
        val scale = 0.45f + (progress.coerceIn(0, 14) / 14f) * 0.55f
        return "${Math.round(scale * 100f)}%"
    }

    private fun formatAnimSpeedLabel(progress: Int): String {
        val mult = 0.5f + (progress.coerceIn(0, 4) * 0.25f)
        return String.format(Locale.US, "%.2fx", mult)
    }

    private fun updateModeUI(mode: CompanionMode) {
        val unselectedBg = createBorderDrawable(Color.TRANSPARENT)
        cardAlive.background = unselectedBg
        cardAwake.background = unselectedBg
        cardAware.background = unselectedBg

        val modeColor: Int
        val modeSummary: String
        when (mode) {
            CompanionMode.ALIVE -> {
                modeColor = Color.parseColor("#00FFFF")
                modeSummary = "ALIVE · Eco 2D Companion"
                cardAlive.background = createBorderDrawable(modeColor)
            }
            CompanionMode.AWAKE -> {
                modeColor = Color.parseColor("#00B4FF")
                modeSummary = "AWAKE · Interactive Chat Pet"
                cardAwake.background = createBorderDrawable(modeColor)
            }
            CompanionMode.AWARE -> {
                modeColor = Color.parseColor("#00FF88")
                modeSummary = "AWARE · Screen Vision Companion"
                cardAware.background = createBorderDrawable(modeColor)
            }
        }
        heroOrb?.background = createOrbDrawable(modeColor)
        tvSettingsHeroStatus?.apply {
            text = modeSummary
            setTextColor(modeColor)
        }
    }

    private fun createBorderDrawable(borderColor: Int): GradientDrawable {
        val density = resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 14f * density
            if (borderColor != Color.TRANSPARENT) {
                setColor(Color.parseColor("#182A52"))
                setStroke((2f * density).toInt().coerceAtLeast(3), borderColor)
            } else {
                setColor(Color.parseColor("#121D36"))
                setStroke((1f * density).toInt().coerceAtLeast(1), Color.parseColor("#243963"))
            }
        }
    }

    private fun createOrbDrawable(fillColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(3, Color.parseColor("#88FFFFFF"))
        }
    }

    private fun styleActionButton(button: Button?, granted: Boolean, accentPrimary: Boolean = false) {
        val btn = button ?: return
        btn.backgroundTintList = null
        when {
            granted -> {
                btn.setBackgroundResource(R.drawable.btn_cosmic_granted)
                btn.setTextColor(Color.parseColor("#6EFFB8"))
            }
            accentPrimary -> {
                btn.setBackgroundResource(R.drawable.btn_cosmic_primary)
                btn.setTextColor(Color.WHITE)
            }
            else -> {
                btn.setBackgroundResource(R.drawable.btn_cosmic_secondary)
                btn.setTextColor(Color.parseColor("#F0F6FF"))
            }
        }
    }

    private fun refreshPermissionSection() {
        val hasUsage = PermissionHelper.hasUsageAccess(this)
        val hasCapture = ScreenshotHelper.hasPermission()
        val hasA11y = PermissionHelper.isAccessibilityGranted()
        val hasNotifAccess = PermissionHelper.hasNotificationAccess(this)
        val hasMic = PermissionHelper.hasRecordAudio(this)
        val hasPostNotifs = PermissionHelper.hasPostNotifications(this)
        val isBatteryExempt = com.devenlucaz.doscom.utils.BatteryOptimizationHelper.isExempt(this)

        tvPermissionSummary?.text = buildString {
            appendLine("App Awareness (Usage Access): ${if (hasUsage) "Granted ✓" else "Off"}")
            appendLine("Screen Vision (OCR Capture): ${if (hasCapture) "Active ✓" else "Off"}")
            appendLine("Accessibility Pointing: ${if (hasA11y) "Connected ✓" else "Off"}")
            appendLine("Notification Peeks: ${if (hasNotifAccess) "Enabled ✓" else "Off"}")
            appendLine("Voice Microphone: ${if (hasMic) "Enabled ✓" else "Off"}")
            appendLine("App Notifications (Ghost Mode): ${if (hasPostNotifs) "Enabled ✓" else "Off"}")
            append("Battery Keep-Alive: ${if (isBatteryExempt) "Unrestricted ✓" else "Optimized"}")
            if (!hasUsage) {
                append("\nNote: Grant Usage Access so DosCom's safety shield knows which app is open (even in AWAKE).")
            }
            if ((!hasA11y || !hasNotifAccess) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                append("\nTip: Android 13+ / ColorOS locks BOTH Accessibility and Notification Peeks on manual APKs under \"Restricted setting\". Tap either blocked setting once → App Info → ⋮ → Allow restricted settings, or install via Obtainium + Shizuku / ADB. Meanwhile Screen Vision (OCR) + 3D AWARE visuals work without Accessibility!")
            }
        }

        btnGrantUsageAccess?.apply {
            text = if (hasUsage) "App Awareness Granted ✓" else "Allow App Awareness (Usage Access)"
            isEnabled = !hasUsage
            styleActionButton(this, granted = hasUsage)
        }
        btnGrantScreenCapture?.apply {
            text = if (hasCapture) "Screen Vision Active ✓ (Tap to Refresh)" else "Enable Screen Vision (OCR)"
            isEnabled = true
            styleActionButton(this, granted = hasCapture, accentPrimary = !hasCapture)
        }
        btnOpenAccessibility?.apply {
            text = if (hasA11y) "Accessibility Connected ✓" else "Open Accessibility Settings"
            styleActionButton(this, granted = hasA11y)
        }
        btnGrantNotificationAccess?.apply {
            text = if (hasNotifAccess) "Notification Peeks Enabled ✓" else "Enable Notification Peeks"
            styleActionButton(this, granted = hasNotifAccess)
        }
        btnGrantMic?.apply {
            text = if (hasMic) "Voice Microphone Enabled ✓" else "Enable Voice Microphone"
            isEnabled = !hasMic
            styleActionButton(this, granted = hasMic)
        }
        btnGrantPostNotifs?.apply {
            text = if (hasPostNotifs) "Notifications Enabled ✓" else "Enable Notifications (Ghost Mode)"
            isEnabled = !hasPostNotifs
            styleActionButton(this, granted = hasPostNotifs)
        }
        btnBatteryOptimization?.apply {
            text = if (isBatteryExempt) "Battery Unrestricted ✓" else "Allow Background Keep-Alive"
            isEnabled = !isBatteryExempt
            styleActionButton(this, granted = isBatteryExempt)
        }
        btnOpenAppInfo?.visibility = if ((!hasA11y || !hasNotifAccess) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun refreshBrainStatus() {
        val days = runCatching {
            ChronoUnit.DAYS.between(BirthdaySystem.getInstallDate(this), LocalDate.now()).coerceAtLeast(0L)
        }.getOrDefault(0L)
        val stage = ToddlerGrowthStage.evaluateStage(
            daysSinceInstall = days,
            brainLessons = BrainManager.brain.totalLearnSteps,
            learnedPhrases = VernuxStore.phraseMemory.size()
        )
        val packStatus = MeaningPackManager.getStatus(this)
        val packSummary = if (packStatus.installed) {
            "MiniLM INT8 Installed (${String.format(Locale.US, "%.1f", packStatus.diskMb)} MB · ${packStatus.intentCount} intents)"
        } else {
            "Core Spark (<1 ms) · Pack optional"
        }
        tvBrainStatus?.text = buildString {
            appendLine("Tier: Spark Core · Stage: ${stage.displayName} (Day ${days + 1})")
            appendLine("LifeLoop Arc: ${LifeLoopEngine.currentArcSummary()} · Pace: ${BrainAutonomy.pacePreset.displayLabel}")
            appendLine("Trait: ${PersonalityGrowth.getSummary()}")
            appendLine("Brain: ${BrainManager.brain.getTelemetrySummary()}")
            appendLine("Autonomy: ${BrainAutonomy.getInspectorSummary()}")
            appendLine("Meaning Pack: $packSummary")
            appendLine("Favorite Corner: ${HomeCornerSystem.getSummary()}")
            appendLine("Quiet Apps: ${AppPreferenceMemory.getSummary()}")
            appendLine("Ghost Preferred Apps: ${AppPreferenceMemory.getGhostSummary()}")
            append("Vernux: ${VernuxStore.getStatusSummary()}")
        }
    }

    private fun refreshMeaningPackSection() {
        val status = MeaningPackManager.getStatus(this)
        if (status.installed) {
            val loadedNote = if (status.modelLoaded) "active in RAM" else "idle 0 MB RAM (auto-unloaded)"
            tvMeaningPackStatus?.text =
                "Smart Meaning Pack: Installed (${String.format(Locale.US, "%.1f", status.diskMb)} MB · SHA ${status.sha256Prefix}… · $loadedNote)"
            if (!isDownloadingMeaningPack) {
                btnMeaningPackAction?.text = "Delete Pack"
                btnMeaningPackAction?.isEnabled = true
            }
            btnVerifyMeaningPack?.visibility = View.VISIBLE
        } else {
            tvMeaningPackStatus?.text =
                "Smart Meaning Pack (~14.2 MB download · MiniLM INT8 unbundled): Not installed (0% idle CPU/RAM)"
            if (!isDownloadingMeaningPack) {
                btnMeaningPackAction?.text = "Download Pack (~14.2 MB)"
                btnMeaningPackAction?.isEnabled = true
            }
            btnVerifyMeaningPack?.visibility = View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        if (::cardAlive.isInitialized) {
            updateModeUI(ModeManager.getMode(this))
        }
        if (spinnersReady) {
            lifecycleScope.launch {
                val scale = settingsRepo.mascotScale.first()
                val ghostPos = settingsRepo.ghostMode.first().coerceIn(0, 2)
                val sleepPos = settingsRepo.sleepTimer.first().coerceIn(0, 3)
                spinnersReady = false
                seekMascotSizeRef?.let {
                    if (it.progress != scale) it.progress = scale
                    tvMascotSizeVal?.text = formatMascotSizePercent(scale)
                }
                spinnerGhostModeRef?.let {
                    if (it.selectedItemPosition != ghostPos) it.setSelection(ghostPos, false)
                }
                spinnerSleepTimerRef?.let {
                    if (it.selectedItemPosition != sleepPos) it.setSelection(sleepPos, false)
                    it.post { spinnersReady = true }
                } ?: run { spinnersReady = true }
            }
        }
        refreshPermissionSection()
        refreshMeaningPackSection()
        refreshBrainStatus()
    }
}
