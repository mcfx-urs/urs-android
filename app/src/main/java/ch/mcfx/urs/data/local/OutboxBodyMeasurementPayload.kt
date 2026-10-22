package ch.mcfx.urs.data.local

import kotlinx.serialization.Serializable

@Serializable
data class OutboxBodyMeasurementPayload(
    val measuredAt: String,
    val weightKg: Double? = null,
    val fatPercent: Double? = null,
    val musclePercent: Double? = null,
    val waterPercent: Double? = null,
    val boneKg: Double? = null,
    val bmi: Double? = null,
    val pulseBpm: Int? = null,
)

/** Identifies its target by the row's stable local id, resolved to a serverId at replay time. */
@Serializable
data class OutboxBodyMeasurementUpdatePayload(
    val localMeasurementId: Long,
    val measuredAt: String,
    val weightKg: Double? = null,
    val fatPercent: Double? = null,
    val musclePercent: Double? = null,
    val waterPercent: Double? = null,
    val boneKg: Double? = null,
    val bmi: Double? = null,
    val pulseBpm: Int? = null,
)

@Serializable
data class OutboxBodyMeasurementDeletePayload(val serverId: String)
