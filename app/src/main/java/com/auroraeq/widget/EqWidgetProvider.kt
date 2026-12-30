package com.auroraeq.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.auroraeq.app.EqApplication
import com.auroraeq.app.MainActivity
import com.auroraeq.app.R

/** Next EQ enabled state after a tile/widget tap. Pure so it is unit-testable. */
fun toggledEqEnabled(current: Boolean): Boolean = !current

/** Human label for the EQ stage state, shared by the QS tile subtitle and the widget. */
fun eqStateLabel(enabled: Boolean): String = if (enabled) "EQ On" else "EQ Off"

/**
 * Home-screen widget: shows the EQ stage state, toggles it, and opens the app. There is no
 * tracked "active preset" in the domain model (applying a preset overwrites the live chain), so
 * the widget deliberately shows EQ on/off instead of inventing a preset name. Toggling goes
 * through [com.auroraeq.app.data.repository.EqRepository.setEqEnabled], the same funnel as the
 * in-app switch.
 */
class EqWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_EQ) {
            val repository = (context.applicationContext as EqApplication).eqRepository
            repository.setEqEnabled(toggledEqEnabled(repository.uiState.value.chain.eq.enabled))
            updateAll(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_EQ = "com.auroraeq.app.action.TOGGLE_EQ"

        /** Refreshes every placed widget; called after tile/widget toggles. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids =
                manager.getAppWidgetIds(ComponentName(context, EqWidgetProvider::class.java))
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val repository = (context.applicationContext as EqApplication).eqRepository
            val enabled = repository.uiState.value.chain.eq.enabled

            val views = RemoteViews(context.packageName, R.layout.widget_eq)
            views.setTextViewText(R.id.widget_eq_status, eqStateLabel(enabled))
            views.setTextViewText(
                R.id.widget_eq_toggle,
                if (enabled) "Turn off" else "Turn on",
            )

            val toggleIntent =
                Intent(context, EqWidgetProvider::class.java).setAction(ACTION_TOGGLE_EQ)
            val togglePendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    widgetId,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            views.setOnClickPendingIntent(R.id.widget_eq_toggle, togglePendingIntent)

            val openIntent =
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val openPendingIntent =
                PendingIntent.getActivity(
                    context,
                    widgetId,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            views.setOnClickPendingIntent(R.id.widget_eq_open, openPendingIntent)

            manager.updateAppWidget(widgetId, views)
        }
    }
}
