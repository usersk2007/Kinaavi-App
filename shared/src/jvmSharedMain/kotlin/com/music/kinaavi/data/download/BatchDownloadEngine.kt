package com.music.kinaavi.data.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

enum class BatchItemState {
    QUEUED,
    RUNNING,
    DONE,
    FAILED,
}

data class BatchItem(
    val id: String,
    val title: String,
    val state: BatchItemState = BatchItemState.QUEUED,
    val detail: String = "",
)

class KinaaviBatchDownloadEngine(
    val maxConcurrent: Int = 3,
    private val worker: suspend (BatchItem) -> Unit,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val semaphore = Semaphore(maxConcurrent.coerceAtLeast(1))
    private val pending = AtomicInteger(0)
    private val lock = Any()
    private var idleSignal = kotlinx.coroutines.CompletableDeferred<Unit>().apply { complete(Unit) }

    private val _items = MutableStateFlow<List<BatchItem>>(emptyList())
    val items: StateFlow<List<BatchItem>> = _items.asStateFlow()

    fun submit(item: BatchItem) {
        _items.update { current ->
            current.filterNot { it.id == item.id } + item.copy(state = BatchItemState.QUEUED)
        }
        synchronized(lock) {
            if (pending.get() == 0) idleSignal = kotlinx.coroutines.CompletableDeferred()
            pending.incrementAndGet()
        }
        scope.launch {
            semaphore.withPermit {
                update(item.id) { it.copy(state = BatchItemState.RUNNING) }
                try {
                    worker(item)
                    update(item.id) { it.copy(state = BatchItemState.DONE, detail = "") }
                } catch (t: Throwable) {
                    update(item.id) { it.copy(state = BatchItemState.FAILED, detail = t.message ?: "Failed") }
                } finally {
                    synchronized(lock) {
                        if (pending.decrementAndGet() == 0) idleSignal.complete(Unit)
                    }
                }
            }
        }
    }

    fun submitAll(items: List<BatchItem>) {
        items.forEach(::submit)
    }

    suspend fun awaitIdle() {
        synchronized(lock) { idleSignal }.await()
    }

    suspend fun runAll(items: List<BatchItem>): List<BatchItem> = coroutineScope {
        _items.value = items.map { it.copy(state = BatchItemState.QUEUED) }
        items.map { item ->
            async {
                semaphore.withPermit {
                    update(item.id) { it.copy(state = BatchItemState.RUNNING) }
                    try {
                        worker(item)
                        update(item.id) { it.copy(state = BatchItemState.DONE, detail = "") }
                    } catch (t: Throwable) {
                        update(item.id) { it.copy(state = BatchItemState.FAILED, detail = t.message ?: "Failed") }
                    }
                }
            }
        }.awaitAll()
        _items.value
    }

    private fun update(id: String, transform: (BatchItem) -> BatchItem) {
        _items.update { current -> current.map { if (it.id == id) transform(it) else it } }
    }
}
