package dev.iwsfutcmd.clockwidget

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Widget-independent v1 library. A file is fully staged before any edits are made. */
class PresetStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "clock_widget_presets", Context.MODE_PRIVATE
    )

    fun names(): List<String> = prefs.all.keys.sorted()

    fun save(name: String, settings: ClockSettings) =
        prefs.edit().putString(name, JSONObject(settings.fields()).toString()).apply()

    fun load(name: String, base: ClockSettings): ClockSettings {
        val json = JSONObject(requireNotNull(prefs.getString(name, null)))
        return base.withFields(json.keys().asSequence().associateWith { json.get(it) }).checkedFormat()
    }

    fun delete(name: String) = prefs.edit().remove(name).apply()

    fun exportAll(): JSONObject {
        val library = JSONObject()
        for ((name, value) in prefs.all) library.put(name, JSONObject(value as String))
        return JSONObject().put("type", EXPORT_TYPE).put("version", 1).put("presets", library)
    }

    fun importAll(batch: PresetBatch, overwrite: Boolean): Boolean {
        if (!overwrite && batch.entries.keys.any(prefs::contains)) return false
        val editor = prefs.edit()
        for ((name, value) in batch.entries) editor.putString(name, value)
        editor.apply()
        return true
    }

    companion object {
        const val EXPORT_TYPE = "dev.iwsfutcmd.clockwidget.presets"
    }
}

class PresetBatch private constructor(val entries: Map<String, String>) {
    companion object {
        const val MAX_BYTES = 2 * 1024 * 1024

        fun read(input: InputStream, base: ClockSettings): PresetBatch {
            val text = readBounded(input)
            // Accept only three object levels and scalar settings. Avoid recursive
            // parsing of arbitrary documents selected through the file picker.
            val root = JsonReader(text.reader()).use { reader ->
                val result = readObject(reader, 0)
                require(reader.peek() == JsonToken.END_DOCUMENT)
                result
            }
            return validate(root, base) { it.checkedFormat() }
        }

        internal fun readBounded(input: InputStream): String {
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(bytes.size() + count <= MAX_BYTES)
                bytes.write(buffer, 0, count)
            }
            return bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
        }

        private fun readObject(reader: JsonReader, depth: Int): JSONObject {
            val result = JSONObject()
            reader.beginObject()
            while (reader.hasNext()) {
                val key = reader.nextName()
                require(!result.has(key))
                when (val token = reader.peek()) {
                    JsonToken.BEGIN_OBJECT -> {
                        require(depth < 2)
                        result.put(key, readObject(reader, depth + 1))
                    }
                    JsonToken.NUMBER -> result.put(key, reader.nextDouble())
                    JsonToken.BOOLEAN -> result.put(key, reader.nextBoolean())
                    JsonToken.STRING -> result.put(key, reader.nextString())
                    else -> error("Unsupported preset value: $token")
                }
            }
            reader.endObject()
            return result
        }

        internal fun validate(
            root: JSONObject,
            base: ClockSettings,
            checkFormat: (ClockSettings) -> Unit
        ): PresetBatch {
            require(root.get("type") == PresetStore.EXPORT_TYPE)
            require((root.get("version") as? Number)?.toDouble() == 1.0)
            val library = root.getJSONObject("presets")
            require(library.length() > 0)
            val known = base.fields().keys
            val entries = mutableMapOf<String, String>()
            for (name in library.keys()) {
                require(name.isNotBlank() && name == name.trim())
                val obj = library.getJSONObject(name)
                val fields = obj.keys().asSequence().associateWith { obj.get(it) }
                require(fields.isNotEmpty() && known.containsAll(fields.keys))
                checkFormat(base.withFields(fields))
                // Keep v1 partial presets partial, even when moved between widgets.
                entries[name] = obj.toString()
            }
            return PresetBatch(entries)
        }
    }
}
