package com.devenlucaz.doscom.systems

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.devenlucaz.doscom.data.SettingsRepository
import com.devenlucaz.doscom.data.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar

enum class BirthdayPhase { MIDNIGHT_UNLOCK, MORNING, AFTERNOON, EVENING }

object BirthdaySystem {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var cachedMonth: Int = -1
    @Volatile private var cachedDay: Int = -1
    @Volatile private var cachedInstallDate: LocalDate? = null
    @Volatile private var observerStarted = false

    fun warmup(context: Context) {
        val appContext = context.applicationContext
        if (observerStarted) return
        synchronized(this) {
            if (observerStarted) return
            observerStarted = true
            scope.launch {
                appContext.dataStore.data.collect { prefs ->
                    cachedMonth = prefs[SettingsRepository.BIRTHDAY_MONTH] ?: -1
                    cachedDay = prefs[SettingsRepository.BIRTHDAY_DAY] ?: -1
                    val dateStr = prefs[SettingsRepository.INSTALL_DATE]
                    if (dateStr != null) {
                        cachedInstallDate = runCatching {
                            LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE)
                        }.getOrNull()
                    } else if (cachedInstallDate == null) {
                        val now = LocalDate.now()
                        cachedInstallDate = now
                        appContext.dataStore.edit {
                            if (it[SettingsRepository.INSTALL_DATE] == null) {
                                it[SettingsRepository.INSTALL_DATE] = now.format(DateTimeFormatter.ISO_LOCAL_DATE)
                            }
                        }
                    }
                }
            }
        }
    }

    fun getUserBirthday(context: Context): Pair<Int, Int>? {
        val appContext = context.applicationContext
        if (!observerStarted) {
            warmup(appContext)
            val prefs = runBlocking(Dispatchers.IO) { appContext.dataStore.data.first() }
            cachedMonth = prefs[SettingsRepository.BIRTHDAY_MONTH] ?: -1
            cachedDay = prefs[SettingsRepository.BIRTHDAY_DAY] ?: -1
        }
        val month = cachedMonth
        val day = cachedDay
        if (month !in 1..12 || day !in 1..31) return null
        return Pair(month, day)
    }

    fun getInstallDate(context: Context): LocalDate {
        cachedInstallDate?.let { return it }
        val appContext = context.applicationContext
        warmup(appContext)
        val dateStr = runBlocking(Dispatchers.IO) {
            appContext.dataStore.data.first()[SettingsRepository.INSTALL_DATE]
        }
        if (dateStr == null) {
            val now = LocalDate.now()
            cachedInstallDate = now
            scope.launch {
                appContext.dataStore.edit {
                    if (it[SettingsRepository.INSTALL_DATE] == null) {
                        it[SettingsRepository.INSTALL_DATE] = now.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    }
                }
            }
            return now
        }
        return runCatching {
            LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE)
        }.getOrElse { LocalDate.now() }.also { cachedInstallDate = it }
    }

    fun isUserBirthday(context: Context): Boolean {
        val bday = getUserBirthday(context) ?: return false
        val cal = Calendar.getInstance()
        return cal.get(Calendar.MONTH) + 1 == bday.first && cal.get(Calendar.DAY_OF_MONTH) == bday.second
    }

    fun isDosComBirthday(context: Context): Boolean {
        val installDate = getInstallDate(context)
        val now = LocalDate.now()
        // Same month and day, but not the exact same date (needs to be > 0 years)
        return installDate.monthValue == now.monthValue &&
            installDate.dayOfMonth == now.dayOfMonth &&
            installDate.year < now.year
    }

    fun isDosCombBirthday(context: Context): Boolean = isDosComBirthday(context)

    fun getBirthdayDayPhase(): BirthdayPhase {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            hour == 0 -> BirthdayPhase.MIDNIGHT_UNLOCK
            hour in 1..9 -> BirthdayPhase.MORNING
            hour in 10..17 -> BirthdayPhase.AFTERNOON
            else -> BirthdayPhase.EVENING
        }
    }
}
