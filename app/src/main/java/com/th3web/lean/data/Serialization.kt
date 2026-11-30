package com.th3web.lean.data

import kotlinx.serialization.json.Json

object Serialization {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }
}
