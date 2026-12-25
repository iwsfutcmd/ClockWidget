package dev.iwsfutcmd.clockwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class WidgetTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val base = ClockSettings("HH:mm", "en-US")

    @Test fun launcherCanInflateTheClockBeforeGlanceStarts() {
        val receiver = ComponentName(context, GlanceClockWidgetReceiver::class.java)
        val provider = AppWidgetManager.getInstance(context).installedProviders.first { it.provider == receiver }
        var view: android.view.View? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            view = RemoteViews(context.packageName, provider.initialLayout).apply(context, FrameLayout(context))
        }
        assertTrue(view is TextClock)
    }

    @Test fun restoreSnapshotsOverlappingWidgetIds() {
        val first = ClockPrefs(context, -11)
        val second = ClockPrefs(context, -12)
        val other = base.copy(clockType = "analog", handLength = 0.5f)
        try {
            first.save(base)
            second.save(other)
            ClockPrefs.restore(context, intArrayOf(-11, -12), intArrayOf(-12, -11))
            assertEquals(other, first.load())
            assertEquals(base, second.load())
        } finally {
            first.clear()
            second.clear()
        }
    }

    @Test fun importRequiresConsentBeforeOverwritingAnyName() {
        val store = PresetStore(context)
        val name = "ClockTest-${System.nanoTime()}"
        try {
            store.save(name, base)
            val file = """{"type":"dev.iwsfutcmd.clockwidget.presets","version":1,"presets":{"$name":{"pattern":"yyyy"}}}"""
            val batch = PresetBatch.read(file.byteInputStream(), base)
            assertFalse(store.importAll(batch, false))
            assertEquals(base, store.load(name, base))
            assertTrue(store.importAll(batch, true))
            assertEquals(base.copy(pattern = "yyyy"), store.load(name, base))
        } finally {
            store.delete(name)
        }
    }

    @Test fun rendererFitsInkAndProvidesADescription() {
        val transparent = base.copy(backgroundColor = 0)
        fun inkCount(settings: ClockSettings): Int {
            val face = settings.render(context, 0, 300, 120)
            assertTrue(face.description.isNotBlank())
            val pixels = IntArray(300 * 120)
            face.image.getPixels(pixels, 0, 300, 0, 0, 300, 120)
            assertTrue(pixels.take(300).all { it == 0 })
            return pixels.count { it != 0 }
        }
        val large = inkCount(transparent)
        val small = inkCount(transparent.copy(padding = 0.25f))
        assertTrue(small in 1 until large)
        assertTrue(inkCount(transparent.copy(pattern = "MMMM", textDirection = "rtl")) > 0)
        assertTrue(inkCount(transparent.copy(pattern = "HH", textDirection = "vertical")) > 0)
        assertTrue(base.copy(clockType = "analog").render(context, 0, 150, 150).description.isNotBlank())
    }
}
