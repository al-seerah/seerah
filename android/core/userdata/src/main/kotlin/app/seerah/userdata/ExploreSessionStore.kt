package app.seerah.userdata

import androidx.datastore.core.DataStore
import java.io.File
import kotlin.coroutines.CoroutineContext

internal fun createExploreSessionStore(file: File, context: CoroutineContext): DataStore<ExploreSession> =
    createJsonDataStore(file, context, ExploreSessionSerializer)

internal fun createDisplaySettingsStore(file: File, context: CoroutineContext): DataStore<DisplaySettings> =
    createJsonDataStore(file, context, DisplaySettingsSerializer)

internal fun createReadingProgressStore(file: File, context: CoroutineContext): DataStore<ReadingProgress> =
    createJsonDataStore(file, context, ReadingProgressSerializer)
