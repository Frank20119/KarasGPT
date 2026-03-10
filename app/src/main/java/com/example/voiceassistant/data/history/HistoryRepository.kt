package com.example.voiceassistant.data.history

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.voiceassistant.data.preferences.settingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(
    val timestamp: Long,
    val command: String,
    val reply: String
)

data class DialogueTurn(val user: String, val assistant: String)

class HistoryRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private val dataStore = context.settingsDataStore

    init {
        scope.launch {
            dataStore.data.collectLatest { prefs ->
                val raw = prefs[HISTORY_JSON].orEmpty()
                _history.value = decode(raw)
            }
        }
    }

    suspend fun add(command: String, reply: String) {
        val entry = HistoryEntry(System.currentTimeMillis(), command, reply)
        val updated = (_history.value + entry).takeLast(100)
        _history.value = updated
        dataStore.edit { prefs -> prefs[HISTORY_JSON] = encode(updated) }
    }

    fun lastDialogues(limit: Int = 10): List<DialogueTurn> {
        return _history.value.takeLast(limit).map { DialogueTurn(it.command, it.reply) }
    }

    private fun encode(list: List<HistoryEntry>): String {
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("t", entry.timestamp)
                    put("c", entry.command)
                    put("r", entry.reply)
                }
            )
        }
        return arr.toString()
    }

    private fun decode(raw: String): List<HistoryEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        HistoryEntry(
                            timestamp = obj.optLong("t"),
                            command = obj.optString("c"),
                            reply = obj.optString("r")
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    companion object {
        private val HISTORY_JSON = stringPreferencesKey("history_json")
    }
}
