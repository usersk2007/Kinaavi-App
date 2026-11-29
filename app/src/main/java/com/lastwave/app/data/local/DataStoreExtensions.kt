package com.lastwave.app.data.local

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import java.io.IOException

internal fun Flow<Preferences>.recoverPreferences(tag: String = ""): Flow<Preferences> =
    catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

internal fun <T> Preferences.readSafely(key: Preferences.Key<T>): T? =
    try {
        this[key]
    } catch (_: Throwable) {
        null
    }
