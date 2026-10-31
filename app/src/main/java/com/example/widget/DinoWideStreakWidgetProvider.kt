package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.example.R

class DinoWideStreakWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
        val ids = appWidgetManager.getAppWidgetIds(
            ComponentName(context, DinoWideStreakWidgetProvider::class.java)
        )
        if (ids.isNotEmpty()) {
            onUpdate(context, appWidgetManager, ids)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            try {
                val views = buildRemoteViews(context)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (_: Exception) {}
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE ||
            intent.action == WidgetHelper.ACTION_WIDGET_CLICK
        ) {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?: appWidgetManager.getAppWidgetIds(
                    ComponentName(context, DinoWideStreakWidgetProvider::class.java)
                )
            if (ids.isNotEmpty()) {
                onUpdate(context, appWidgetManager, ids)
            }
        }
    }

    companion object {
        fun buildRemoteViews(context: Context): RemoteViews {
            val widgetData = WidgetHelper.getWidgetData(context)
            val views = RemoteViews(context.packageName, R.layout.widget_dino_wide_layout)

            views.setTextViewText(
                R.id.tv_widget_streak_wide,
                "${widgetData.streak} Days"
            )
            views.setTextViewText(
                R.id.tv_widget_subtitle_wide,
                widgetData.subtitleWide
            )
            views.setTextViewText(
                R.id.tv_widget_tag_wide,
                "🔥 ${widgetData.userGoal} • Tap to study"
            )

            val dinoRes = if (widgetData.streak <= 4) {
                R.drawable.ic_widget_dino_fossil
            } else {
                R.drawable.ic_widget_dino_astro
            }
            views.setImageViewResource(R.id.iv_widget_dino_wide, dinoRes)

            val clickPendingIntent = WidgetHelper.getAppOpenPendingIntent(context, "widgets")
            views.setOnClickPendingIntent(R.id.widget_wide_root, clickPendingIntent)
            return views
        }
    }
}
