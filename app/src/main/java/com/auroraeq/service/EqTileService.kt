package com.auroraeq.app.service

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.auroraeq.app.EqApplication
import com.auroraeq.app.R
import com.auroraeq.app.widget.EqWidgetProvider
import com.auroraeq.app.widget.eqStateLabel
import com.auroraeq.app.widget.toggledEqEnabled

/**
 * Quick Settings tile toggling the 31-band EQ stage
 * ([com.auroraeq.app.domain.model.EqState.enabled]) through the same
 * [com.auroraeq.app.data.repository.EqRepository] funnel every slider uses, so the engine apply +
 * persistence path is identical to toggling EQ inside the app. Other stages (preamp, shelves,
 * limiter, spatial) are untouched — this is an EQ bypass, not a chain kill switch. Runs in the app
 * process, so the repository singleton on [EqApplication] is the live one.
 */
class EqTileService : TileService() {

    private val repository
        get() = (application as EqApplication).eqRepository

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val next = toggledEqEnabled(repository.uiState.value.chain.eq.enabled)
        repository.setEqEnabled(next)
        refreshTile()
        EqWidgetProvider.updateAll(this)
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val enabled = repository.uiState.value.chain.eq.enabled
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_eq_label)
        tile.subtitle = eqStateLabel(enabled)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_eq_tile)
        tile.updateTile()
    }
}
