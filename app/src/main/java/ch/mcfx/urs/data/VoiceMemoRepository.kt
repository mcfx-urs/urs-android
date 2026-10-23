package ch.mcfx.urs.data

import ch.mcfx.urs.data.local.OutboxDao
import ch.mcfx.urs.data.local.OutboxMutationEntity
import ch.mcfx.urs.data.local.OutboxVoiceMemoPayload
import ch.mcfx.urs.data.remote.UrsApi
import ch.mcfx.urs.data.remote.VoiceMemoErrorDto
import ch.mcfx.urs.data.sync.SyncManager
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException

/** What became of a reminder memo — the answer the relay gives the watch. */
sealed interface VoiceMemoResult {
    /** The backend created the note; [remindAtEpochSeconds] is the reminder time as a UTC instant. */
    data class Created(val remindAt: String, val remindAtEpochSeconds: Long, val text: String) : VoiceMemoResult

    /** No reminder could be made of the memo: `no_time`, `no_content`, `time_in_past` or `error`. */
    data class Failed(val reason: String) : VoiceMemoResult

    /** The backend could not be reached; the upload is queued and retried by the sync. */
    data object Queued : VoiceMemoResult
}

/**
 * Reminder memos recorded on the watch (mcfx-urs/urs-android#122): the Ogg
 * audio the relay already stored goes to the backend, which transcribes it
 * and creates a note with the spoken reminder time. A memo that cannot be
 * uploaded because the backend is unreachable is queued in the outbox and
 * retried by the sync like every other write.
 */
class VoiceMemoRepository(
    private val api: UrsApi,
    private val noteRepository: NoteRepository,
    private val outboxDao: OutboxDao,
    private val syncManager: SyncManager,
    private val applicationScope: CoroutineScope,
    private val json: Json,
) {
    /** Uploads [file] right away; an unreachable backend queues it instead. */
    suspend fun submit(file: File, recordedAtMillis: Long): VoiceMemoResult {
        val timeZone = ZoneId.systemDefault().id
        return try {
            upload(file, recordedAtMillis, timeZone)
        } catch (e: IOException) {
            queue(file, recordedAtMillis, timeZone)
        } catch (e: HttpException) {
            when {
                e.code() == 422 -> VoiceMemoResult.Failed(errorCode(e))
                e.code() >= 500 && e.code() != 503 -> queue(file, recordedAtMillis, timeZone)
                else -> VoiceMemoResult.Failed("error")
            }
        }
    }

    /** Outbox replay of a queued memo; a memo the backend rejects for good is dropped. */
    suspend fun uploadQueued(payload: OutboxVoiceMemoPayload) {
        val file = File(payload.filePath)
        if (!file.exists()) return
        try {
            upload(file, payload.recordedAtMillis, payload.timeZone)
        } catch (e: HttpException) {
            if (e.code() !in 400..499) throw e
        }
    }

    private suspend fun upload(file: File, recordedAtMillis: Long, timeZone: String): VoiceMemoResult.Created {
        val zone = ZoneId.of(timeZone)
        val recordedAt = Instant.ofEpochMilli(recordedAtMillis).atZone(zone).toOffsetDateTime()
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val response = api.postVoiceMemo(
            audio = MultipartBody.Part.createFormData("audio", file.name, file.asRequestBody("audio/ogg".toMediaType())),
            recordedAt = recordedAt.toRequestBody("text/plain".toMediaType()),
            timeZone = timeZone.toRequestBody("text/plain".toMediaType()),
        )
        noteRepository.adoptServerNote(response.note)
        val remindAt = response.reminderAt
        val epochSeconds = LocalDateTime.parse(remindAt, STORE_FORMAT).atZone(zone).toEpochSecond()
        return VoiceMemoResult.Created(remindAt = remindAt, remindAtEpochSeconds = epochSeconds, text = response.text)
    }

    private suspend fun queue(file: File, recordedAtMillis: Long, timeZone: String): VoiceMemoResult {
        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_UPLOAD_VOICE_MEMO,
                payloadJson = json.encodeToString(OutboxVoiceMemoPayload(file.absolutePath, recordedAtMillis, timeZone)),
                createdAt = System.currentTimeMillis(),
            ),
        )
        applicationScope.launch { syncManager.syncNow() }
        return VoiceMemoResult.Queued
    }

    private fun errorCode(e: HttpException): String {
        val body = e.response()?.errorBody()?.string().orEmpty()
        return runCatching { json.decodeFromString<VoiceMemoErrorDto>(body).error }.getOrNull()
            ?.takeIf { it.isNotEmpty() } ?: "error"
    }

    private companion object {
        val STORE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}
