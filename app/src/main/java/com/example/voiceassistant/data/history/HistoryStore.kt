package com.example.voiceassistant.data.history

import android.content.Context

object HistoryStore {
    @Volatile
    private var repository: HistoryRepository? = null

    fun get(context: Context): HistoryRepository {
        return repository ?: synchronized(this) {
            repository ?: HistoryRepository(context.applicationContext).also { repository = it }
        }
    }
}
