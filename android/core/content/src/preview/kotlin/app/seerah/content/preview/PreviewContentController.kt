package app.seerah.content.preview

import kotlinx.coroutines.flow.StateFlow

/** Controls the local author's preview. Available only in the preview build type. */
interface PreviewContentController {
    /** Outcome of the latest import, independent of the last usable content. */
    val status: StateFlow<PreviewLoadStatus>

    /** Reads the writer's current batch once at process start. */
    fun start()

    /** Requests a fresh import of the current batch. Repeated taps during an import are ignored. */
    fun reload()
}

/** Feedback for the writer's most recent import attempt. */
enum class PreviewLoadStatus {
    Idle,
    Loading,
    Loaded,
    Failed,
}
