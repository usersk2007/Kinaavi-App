package com.music.kinaavi.data.vault

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

enum class VaultKind {
    PODCAST_EPISODE,
    AUDIOBOOK_CHAPTER,
}

enum class VaultEntryState {
    QUEUED,
    DOWNLOADING,
    READY,
    FAILED,
}

@Serializable
data class VaultEntry(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val kind: VaultKind = VaultKind.PODCAST_EPISODE,
    val sourceUrl: String = "",
    val localFileName: String = "",
    val downloadedBytes: Long = 0,
    val totalBytes: Long = -1,
    val durationMs: Long = 0,
    val positionMs: Long = 0,
    val playbackSpeed: Float = 1f,
    val state: VaultEntryState = VaultEntryState.QUEUED,
    val updatedEpochMs: Long = 0,
) {
    val progressFraction: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    val resumeFraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

interface VaultDownloader {
    suspend fun download(entry: VaultEntry, destination: File, onProgress: (downloaded: Long, total: Long) -> Unit)
}

class HttpVaultDownloader : VaultDownloader {
    override suspend fun download(entry: VaultEntry, destination: File, onProgress: (Long, Long) -> Unit) {
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(entry.sourceUrl).get().build()
            Http.client.newCall(request).execute().use { res ->
                val body = res.body ?: error("Empty response for ${entry.sourceUrl}")
                val total = body.contentLength()
                destination.parentFile?.mkdirs()
                var downloaded = 0L
                body.byteStream().use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
        }
    }
}

class OfflineVault(
    filesDir: File,
    private val downloader: VaultDownloader = HttpVaultDownloader(),
) {

    val vaultDir: File = File(filesDir, "offline_vault")
    private val indexFile: File = File(vaultDir, "offline_index.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val _entries = MutableStateFlow<List<VaultEntry>>(emptyList())
    val entries: StateFlow<List<VaultEntry>> = _entries.asStateFlow()

    init {
        load()
    }

    @Synchronized
    fun load() {
        vaultDir.mkdirs()
        val loaded = if (indexFile.exists()) {
            runCatching { json.decodeFromString<List<VaultEntry>>(indexFile.readText()) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        _entries.value = loaded
    }

    @Synchronized
    fun persist() {
        vaultDir.mkdirs()
        runCatching { indexFile.writeText(json.encodeToString(_entries.value)) }
    }

    fun localFile(entry: VaultEntry): File = File(vaultDir, entry.localFileName.ifBlank { entry.id })

    fun entry(id: String): VaultEntry? = _entries.value.firstOrNull { it.id == id }

    fun readyEntries(): List<VaultEntry> = _entries.value.filter { it.state == VaultEntryState.READY }

    @Synchronized
    fun upsert(entry: VaultEntry) {
        val stamped = entry.copy(updatedEpochMs = if (entry.updatedEpochMs > 0) entry.updatedEpochMs else System.currentTimeMillis())
        _entries.value = (_entries.value.filterNot { it.id == stamped.id } + stamped).sortedBy { it.title.lowercase() }
        persist()
    }

    @Synchronized
    fun remove(id: String) {
        val entry = entry(id)
        _entries.value = _entries.value.filterNot { it.id == id }
        if (entry != null) runCatching { localFile(entry).delete() }
        persist()
    }

    @Synchronized
    fun updatePlayback(id: String, positionMs: Long, playbackSpeed: Float) {
        val current = entry(id) ?: return
        upsert(current.copy(positionMs = positionMs.coerceAtLeast(0), playbackSpeed = playbackSpeed.coerceIn(0.5f, 3f)))
    }

    suspend fun enqueue(entry: VaultEntry) {
        val queued = entry.copy(state = VaultEntryState.QUEUED)
        upsert(queued)
        val destination = localFile(queued)
        try {
            upsert(queued.copy(state = VaultEntryState.DOWNLOADING))
            downloader.download(queued, destination) { downloaded, total ->
                val current = this.entry(queued.id) ?: queued
                _entries.value = _entries.value.map {
                    if (it.id == queued.id) it.copy(downloadedBytes = downloaded, totalBytes = total) else it
                }
                if (downloaded == total && total > 0) persist()
            }
            val saved = entry(queued.id) ?: queued
            upsert(
                saved.copy(
                    state = VaultEntryState.READY,
                    downloadedBytes = destination.length(),
                    totalBytes = destination.length(),
                ),
            )
        } catch (t: Throwable) {
            val saved = entry(queued.id) ?: queued
            upsert(saved.copy(state = VaultEntryState.FAILED))
            runCatching { destination.delete() }
            throw t
        }
    }
}
