package com.devenlucaz.doscom.service

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.devenlucaz.doscom.data.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Quick Settings tile allowing single-tap cycling across
 * Interactive -> Semi-Ghost -> Full Ghost from anywhere on Android.
 */
@AndroidEntryPoint
class DosComTileService : TileService() {

    @Inject lateinit var settingsRepo: SettingsRepository
    private val tileScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onStartListening() {
        super.onStartListening()
        tileScope.launch {
            val mode = settingsRepo.ghostMode.first().coerceIn(
                GhostModePolicy.MODE_INTERACTIVE,
                GhostModePolicy.MODE_FULL_GHOST
            )
            withContext(Dispatchers.Main) {
                applyTileUi(mode)
            }
        }
    }

    override fun onClick() {
        super.onClick()
        tileScope.launch {
            val current = settingsRepo.ghostMode.first()
            val next = GhostModePolicy.nextCycledMode(current)
            settingsRepo.setGhostMode(next)
            withContext(Dispatchers.Main) {
                applyTileUi(next)
                runCatching {
                    val intent = Intent(this@DosComTileService, CompanionOverlayService::class.java).apply {
                        action = CompanionOverlayService.ACTION_REFRESH_GHOST_STATE
                    }
                    startService(intent)
                }
            }
        }
    }

    private fun applyTileUi(mode: Int) {
        val tile = qsTile ?: return
        tile.label = "DosCom: ${GhostModePolicy.modeLabel(mode)}"
        tile.state = if (mode == GhostModePolicy.MODE_INTERACTIVE) {
            Tile.STATE_INACTIVE
        } else {
            Tile.STATE_ACTIVE
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
