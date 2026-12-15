package com.music.kinaavi.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class ProfileSnapshot(
    val firstInstallEpochMs: Long = 0,
    val likedVideoIds: List<String> = emptyList(),
    val historyVideoIds: List<String> = emptyList(),
    val serverJsons: List<String> = emptyList(),
    val pluginUrls: List<String> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val exportedEpochMs: Long = 0,
)

object UninstallProofBackup {

    const val SNAPSHOT_DIRECTORY = "Documents/Kinaavi"
    const val SNAPSHOT_FILE_NAME = ".kinaavi_profile_state.json"

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun earliestInstall(a: Long, b: Long): Long = when {
        a <= 0L -> b
        b <= 0L -> a
        else -> minOf(a, b)
    }

    fun merge(local: ProfileSnapshot, restored: ProfileSnapshot?): ProfileSnapshot {
        if (restored == null) return local
        fun union(restoredList: List<String>, localList: List<String>): List<String> =
            (restoredList + localList).distinct()
        return local.copy(
            firstInstallEpochMs = earliestInstall(local.firstInstallEpochMs, restored.firstInstallEpochMs),
            likedVideoIds = union(restored.likedVideoIds, local.likedVideoIds),
            historyVideoIds = union(restored.historyVideoIds, local.historyVideoIds),
            serverJsons = union(restored.serverJsons, local.serverJsons),
            pluginUrls = union(restored.pluginUrls, local.pluginUrls),
            settings = restored.settings + local.settings,
            exportedEpochMs = maxOf(local.exportedEpochMs, restored.exportedEpochMs),
        )
    }

    fun encode(snapshot: ProfileSnapshot): String = json.encodeToString(snapshot)

    fun decode(text: String): ProfileSnapshot? =
        runCatching { json.decodeFromString<ProfileSnapshot>(text) }.getOrNull()

    fun writeTo(file: File, snapshot: ProfileSnapshot) {
        file.parentFile?.mkdirs()
        file.writeText(encode(snapshot))
    }

    fun readFrom(file: File): ProfileSnapshot? =
        if (file.exists()) runCatching { decode(file.readText()) }.getOrNull() else null
}
