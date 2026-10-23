package ch.mcfx.urs.data.local

import kotlinx.serialization.Serializable

/**
 * A reminder memo recorded on the watch that could not be uploaded yet
 * (mcfx-urs/urs-android#122). The audio is the local voice note file at
 * [filePath]; [timeZone] is the phone's zone at recording time.
 */
@Serializable
data class OutboxVoiceMemoPayload(
    val filePath: String,
    val recordedAtMillis: Long,
    val timeZone: String,
)
