package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.util.Log
import com.pico.spatial.core.math.Vector3
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "PlaygroundStore"
private const val FILE_NAME = "last_playground.json"

/**
 * The last configuration of the playground — every SoundShape's position, volume step, on/off and timbre —
 * kept in one JSON file in the app's private storage, so the next launch picks up where the user
 * left off.
 *
 * Main thread only; the file is tiny, so reads and writes happen inline.
 */
class PlaygroundStore(context: Context) {
    private val file = File(context.filesDir, FILE_NAME)

    /** The saved states, or empty when nothing was saved yet (or the file is unreadable). */
    fun read(): List<SoundShapeState> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).map { stateFromJson(array.getJSONObject(it)) }
        } catch (e: Exception) {
            Log.e(TAG, "Could not read $FILE_NAME, starting from the base layout", e)
            emptyList()
        }
    }

    fun write(states: List<SoundShapeState>) {
        val array = JSONArray().apply { states.forEach { put(stateToJson(it)) } }
        file.writeText(array.toString())
    }
}

private fun stateToJson(s: SoundShapeState) =
    JSONObject()
        .put("node", s.node)
        .put("position", JSONArray(listOf(s.position.x, s.position.y, s.position.z)))
        .put("level", s.level)
        .put("isOn", s.isOn)
        .put("timbre", s.timbre)

private fun stateFromJson(o: JSONObject): SoundShapeState {
    val p = o.getJSONArray("position")
    return SoundShapeState(
        node = o.getString("node"),
        position = Vector3(p.getDouble(0).toFloat(), p.getDouble(1).toFloat(), p.getDouble(2).toFloat()),
        level = o.optInt("level", DEFAULT_LEVEL),
        isOn = o.getBoolean("isOn"),
        timbre = o.optInt("timbre", 0),
    )
}
