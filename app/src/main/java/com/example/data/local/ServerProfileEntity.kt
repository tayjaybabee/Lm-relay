package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BackendType(
    val displayName: String,
    val defaultPort: Int,
    val defaultPath: String,
    val hintText: String
) {
    LM_STUDIO(
        displayName = "LM Studio",
        defaultPort = 1234,
        defaultPath = "/v1",
        hintText = "Enable 'Serve on Local Network' in LM Studio Developer tab (port 1234)."
    ),
    BIONIC(
        displayName = "BionicGPT",
        defaultPort = 7903,
        defaultPath = "/v1",
        hintText = "Enter your BionicGPT OpenAI-compatible API endpoint and Bearer API key."
    ),
    CUSTOM(
        displayName = "Custom OpenAI",
        defaultPort = 8080,
        defaultPath = "/v1",
        hintText = "Compatible with llama.cpp server, Ollama (/v1), vLLM, or LocalAI."
    )
}

@Entity(tableName = "server_profiles")
data class ServerProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val backendType: String = BackendType.LM_STUDIO.name,
    val baseUrl: String,
    val apiKey: String = "",
    val defaultModel: String = "",
    val isStreamingEnabled: Boolean = true,
    val timeoutSeconds: Int = 120,
    val isActive: Boolean = false,
    val lastLatencyMs: Long? = null,
    val lastStatusOk: Boolean? = null,
    val lastStatusMessage: String = "",
    val cachedModelsCsv: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    val parsedBackendType: BackendType
        get() = runCatching { BackendType.valueOf(backendType) }.getOrDefault(BackendType.CUSTOM)

    val cachedModels: List<String>
        get() = cachedModelsCsv
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
