package com.example.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback

class RefreshWidgetAction : ActionCallback {

  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val kind = WidgetKind.fromKey(parameters[KEY_WIDGET_KIND])
    WidgetSnapshotStore.setRefreshing(context, true)
    WidgetSyncScheduler.updateSingleWidget(context, kind, glanceId)
    WidgetSyncScheduler.schedulePeriodicSync(context)
    WidgetSyncScheduler.enqueueImmediateSync(context, forceRefresh = true)
  }

  companion object {
    val KEY_WIDGET_KIND = ActionParameters.Key<String>("widget_kind")
  }
}
