package app.seerah.settings

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val MAX_FEEDBACK_CODE_POINTS = 2_000

/** Persisted feedback draft surviving failures and process death under `noBackupFilesDir`. */
@Serializable
data class FeedbackDraft(
    @SerialName("version") val version: Int = 1,
    @SerialName("category") val category: FeedbackCategory? = null,
    @SerialName("message") val message: String = "",
    @SerialName("submission_id") val submissionId: String? = null,
)

/** Persistence abstraction for the local feedback draft and pending idempotency UUID. */
interface FeedbackDraftStore {
    suspend fun read(): FeedbackDraft
    suspend fun save(draft: FeedbackDraft)
    suspend fun clear()
}

internal object FeedbackDraftSerializer : Serializer<FeedbackDraft> {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    override val defaultValue: FeedbackDraft = FeedbackDraft()

    override suspend fun readFrom(input: InputStream): FeedbackDraft {
        val raw = input.readBytes()
        if (raw.isEmpty()) return defaultValue
        return try {
            val decoded = json.decodeFromString<FeedbackDraft>(
                raw.decodeToString(throwOnInvalidSequence = true),
            )
            if (decoded.version != 1) defaultValue else decoded
        } catch (exception: SerializationException) {
            throw CorruptionException("Corrupt feedback draft file.", exception)
        } catch (exception: CharacterCodingException) {
            throw CorruptionException("Corrupt UTF-8 in feedback draft file.", exception)
        }
    }

    override suspend fun writeTo(t: FeedbackDraft, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}

internal fun createFeedbackDraftDataStore(file: File, context: CoroutineContext): DataStore<FeedbackDraft> =
    DataStore.Builder(
        storage = FileStorage(serializer = FeedbackDraftSerializer, produceFile = { file }),
        context = context,
    ).setCorruptionHandler(
        ReplaceFileCorruptionHandler { FeedbackDraft() },
    ).build()

internal class DataStoreFeedbackDraftStore(private val dataStore: DataStore<FeedbackDraft>) : FeedbackDraftStore {
    override suspend fun read(): FeedbackDraft = dataStore.data.first()

    override suspend fun save(draft: FeedbackDraft) {
        dataStore.updateData { draft }
    }

    override suspend fun clear() {
        dataStore.updateData { FeedbackDraft() }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal object FeedbackDraftModule {
    @Provides
    @Singleton
    fun provideFeedbackDraftStore(@ApplicationContext context: Context): FeedbackDraftStore =
        DataStoreFeedbackDraftStore(
            createFeedbackDraftDataStore(
                file = File(context.noBackupFilesDir, "feedback/draft.json"),
                context = SupervisorJob() + Dispatchers.IO,
            ),
        )
}
