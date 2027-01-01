package com.example.neuplayer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/** Виджет без текста: только логотип приложения, нажатие открывает приложение. */
open class LogoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_logo)
            views.setOnClickPendingIntent(R.id.widget_root, open)
            manager.updateAppWidget(id, views)
        }
    }
}

class LogoWidget1x1 : LogoWidget()
class LogoWidget2x2 : LogoWidget()
class LogoWidget4x1 : LogoWidget()
class LogoWidget4x2 : LogoWidget()
class LogoWidget4x4 : LogoWidget()
