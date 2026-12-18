package com.devenlucaz.doscom.brain

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object BrainManager {
    val brain = DosCombrain()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            if (!brain.load(context.applicationContext)) {
                brain.reset(context.applicationContext)
            }
            isInitialized = true
        }
    }

    fun initAsync(context: Context) {
        if (isInitialized) return
        val appContext = context.applicationContext
        scope.launch {
            init(appContext)
        }
    }
}
