package dev.iwsfutcmd.clockwidget

import android.content.Context
import org.json.JSONObject

/**
 * Named clock-setting presets, stored in their own SharedPreferences file
 * (one entry per preset, name -> settings JSON).
 *
 * Unlike per-widget prefs ([ClockPrefs]) this file is NOT keyed to a widget id,
 * so presets survive removing and re-adding a widget. It is also covered by
 * Android Auto Backup (android:allowBackup="true"), so on a reinstall the
 * library is restored with the app and can be re-applied to a fresh widget.
 * Export/import to a user-chosen file is the fallback when no backup is present.
 */
class PresetStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun names(): List<String> = prefs.all.keys.sorted()

    fun save(name: String, settings: JSONObject) =
        prefs.edit().putString(name, settings.toString()).apply()

    fun load(name: String): JSONObject? =
        prefs.getString(name, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun delete(name: String) = prefs.edit().remove(name).apply()

    /** Wraps the whole library in a self-describing envelope for file export. */
    fun exportAll(): JSONObject {
        val presets = JSONObject()
        for (name in names()) load(name)?.let { presets.put(name, it) }
        return JSONObject()
            .put("type", EXPORT_TYPE)
            .put("version", 1)
            .put("presets", presets)
    }

    /**
     * Merges presets from an exported envelope, overwriting entries with the
     * same name. Returns the number of presets imported, or -1 if the file was
     * not a recognized export.
     */
    fun importAll(root: JSONObject): Int {
        val presets = root.optJSONObject("presets") ?: return -1
        val editor = prefs.edit()
        var count = 0
        for (name in presets.keys()) {
            val obj = presets.optJSONObject(name) ?: continue
            editor.putString(name, obj.toString())
            count++
        }
        editor.apply()
        return count
    }

    companion object {
        private const val FILE = "clock_widget_presets"
        const val EXPORT_TYPE = "dev.iwsfutcmd.clockwidget.presets"
    }
}
