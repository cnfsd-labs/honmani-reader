package app.honmani.reader.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Places and removes [HonmaniWidget]; the hourly refresh follows whether any widget is left. */
class HonmaniWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HonmaniWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshWorker.sync(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        // The last widget is gone: the hourly refresh stops.
        WidgetRefreshWorker.sync(context, widgetCount = 0)
    }
}
