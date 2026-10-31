package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.example.R

class DinoSquareStreakWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
        val ids = appWidgetManager.getAppWidgetIds(
            ComponentName(context, DinoSquareStreakWidgetProvider::class.java)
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
                    ComponentName(context, DinoSquareStreakWidgetProvider::class.java)
                )
            if (ids.isNotEmpty()) {
                onUpdate(context, appWidgetManager, ids)
            }
        }
    }

    companion object {
        fun buildRemoteViews(context: Context): RemoteViews {
            val widgetData = WidgetHelper.getWidgetData(context)
            val views = RemoteViews(context.packageName, R.layout.widget_dino_square_layout)

            views.setTextViewText(
                R.id.tv_widget_streak_square,
                "${widgetData.streak} Days"
            )
            views.setTextViewText(
                R.id.tv_widget_subtitle_square,
                widgetData.subtitleSquare
            )

            views.setImageViewResource(
                R.id.iv_widget_dino_square,
                R.drawable.ic_widget_dino_fossil
            )

            val clickPendingIntent = WidgetHelper.getAppOpenPendingIntent(context, "widgets")
            views.setOnClickPendingIntent(R.id.widget_square_root, clickPendingIntent)
            return views
        }
    }
}
