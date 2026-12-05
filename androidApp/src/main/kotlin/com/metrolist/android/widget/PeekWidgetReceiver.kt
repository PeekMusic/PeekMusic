/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.metrolist.android.App
import com.metrolist.android.utils.launchAsync
import kotlinx.coroutines.CancellationException
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber

class PeekWidgetReceiver :
    AppWidgetProvider(),
    KoinComponent {
    private val peekWidgetManager: PeekWidgetManager by inject()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        requestWidgetRefresh(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        requestWidgetRefresh(context, intArrayOf(appWidgetId))
    }

    override fun onDeleted(
        context: Context,
        appWidgetIds: IntArray,
    ) {
        super.onDeleted(context, appWidgetIds)
        PeekWidgetConfigStore.remove(appWidgetIds)
        launchAsync {
            runCatching {
                (context.applicationContext as App).startup.await()
                peekWidgetManager.refreshWidgetPresence()
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        launchAsync {
            try {
                (context.applicationContext as App).startup.await()
                peekWidgetManager.onAllWidgetsRemoved()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Failed to clean up Peek widget state")
            }
        }
    }

    private fun requestWidgetRefresh(
        context: Context,
        appWidgetIds: IntArray,
    ) = refreshPlayerWidgets(context, "peek", { peekWidgetManager.refreshWidgetPresence() }) {
        peekWidgetManager.updateIdleWidgets(appWidgetIds)
    }
}
