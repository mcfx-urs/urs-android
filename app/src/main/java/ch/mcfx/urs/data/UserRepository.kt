package ch.mcfx.urs.data

import ch.mcfx.urs.data.remote.HouseholdUserDto
import ch.mcfx.urs.data.remote.LogLevelDto
import ch.mcfx.urs.data.remote.UrsApi
import ch.mcfx.urs.data.remote.UserDefaultVehiclePayload
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerializationException

class UserRepository(
    private val api: UrsApi,
    private val defaultVehicleStore: DefaultVehicleStore,
) {

    /** Last-known server-stored default vehicle id; null when none is set. Observed by the fuel/home surfaces. */
    val defaultVehicleId: StateFlow<String?> = defaultVehicleStore.defaultVehicleId

    /** Pulls the server's current default vehicle into the local cache. Lets network errors propagate; callers guard. */
    suspend fun refreshDefaultVehicleId() {
        val serverValue = try {
            api.getUser().defaultVehicleId
        } catch (_: SerializationException) {
            return
        }
        defaultVehicleStore.set(serverValue)
    }

    /** Updates the cache immediately (optimistic) then persists server-side. Pass null/"" to clear. */
    suspend fun setDefaultVehicleId(vehicleId: String?) {
        defaultVehicleStore.set(vehicleId)
        api.updateUserDefaultVehicle(UserDefaultVehiclePayload(defaultVehicleId = vehicleId.orEmpty()))
    }

    // Household member picker for UrsShareSheet — every other user
    // this account could share an inventory/list with. Same
    // empty-list-as-null backend quirk as everywhere else in this app.
    suspend fun getAllUsers(): List<HouseholdUserDto> =
        try {
            api.getHouseholdUsers()
        } catch (_: SerializationException) {
            emptyList()
        }

    // Super-user only — the backend itself rejects this with
    // 403 for anyone else, this is just the call site.
    suspend fun restartServer() = api.restartServer()

    // Throws if unreachable, returns normally once the backend responds —
    // used to poll for the server coming back up after restartServer().
    suspend fun ping() = api.ping()

    // Super-user only — reads/retunes the backend's runtime log level.
    suspend fun getLogLevel() = api.getLogLevel().level

    suspend fun setLogLevel(level: String) = api.setLogLevel(LogLevelDto(level))
}
