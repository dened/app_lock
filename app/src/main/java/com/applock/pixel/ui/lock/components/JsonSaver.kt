package com.applock.pixel.ui.lock.components

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@PublishedApi
internal val defaultJsonSaverConfig: Json = Json {
    ignoreUnknownKeys = true
}

inline fun <reified T : Any> jsonSaver(
    defaultValue: T? = null,
    json: Json = defaultJsonSaverConfig
): Saver<T, String> = Saver(
    save = { value -> json.encodeToString(value) },
    restore = { encoded ->
        runCatching {
            json.decodeFromString<T>(encoded)
        }.getOrElse { defaultValue }
    }
)
