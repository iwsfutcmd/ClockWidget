package dev.iwsfutcmd.clockwidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.PreferencesGlanceStateDefinition

class GlanceClockWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            ClockContent(appWidgetId)
        }
    }

    @Composable
    private fun ClockContent(appWidgetId: Int) {
        val context = LocalContext.current
        val size = LocalSize.current

        // Read Glance state — the tick key changes on each service update,
        // forcing recomposition
        val state = currentState<Preferences>()
        @Suppress("UNUSED_VARIABLE")
        val tick = state[TICK_KEY] ?: 0L

        val settings = ClockPrefs(context, appWidgetId).load()
        val density = context.resources.displayMetrics.density
        val face = settings.render(
            context, System.currentTimeMillis(),
            (size.width.value * density).toInt(), (size.height.value * density).toInt()
        )

        Image(
            provider = ImageProvider(face.image),
            contentDescription = face.description,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )
    }

    companion object {
        private val TICK_KEY = longPreferencesKey("tick")

        suspend fun tick(context: Context, widgetId: Int) {
            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply { this[TICK_KEY] = System.currentTimeMillis() }
            }
            GlanceClockWidget().update(context, glanceId)
        }
    }
}
