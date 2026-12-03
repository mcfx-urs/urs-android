package ch.mcfx.urs.data

import android.content.Context
import ch.mcfx.urs.auth.AuthTokenStore
import ch.mcfx.urs.data.remote.EmploymentConditionDto
import ch.mcfx.urs.data.remote.EmploymentConditionPayload
import ch.mcfx.urs.data.remote.UrsApi
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The employment conditions valid from [validFrom] (ISO `yyyy-MM-dd`) until
 * the next row's [validFrom] (mcfx-urs/urs-backend#28). Values are plain
 * strings like every other user-editable number in this app; blank means
 * "not set". [wageRules] already has the built-in defaults filled in for
 * unset rates (see [WageRules.withDefaults]).
 */
data class EmploymentCondition(
    val id: String,
    val validFrom: String,
    val hourlyWage: String,
    val employmentPercent: String,
    val dailyTargetHours: String,
    val wageRules: WageRules,
)

/**
 * The row valid on [date] (ISO `yyyy-MM-dd`) in a list sorted by
 * [EmploymentCondition.validFrom] ascending. A date before the first row
 * uses the first row, so entries older than the history are still counted.
 */
fun List<EmploymentCondition>.conditionOn(date: String): EmploymentCondition? =
    lastOrNull { it.validFrom <= date } ?: firstOrNull()

private fun Double?.toInput(): String = this?.let { BigDecimal(it.toString()).stripTrailingZeros().toPlainString() }.orEmpty()

/** Accepts a decimal comma as well; blank or unparsable becomes null. */
fun String?.toConditionNumber(): Double? = this?.trim()?.replace(',', '.')?.takeIf { it.isNotEmpty() }?.toDoubleOrNull()

fun EmploymentConditionDto.toDomain() = EmploymentCondition(
    id = id,
    validFrom = validFrom,
    hourlyWage = hourlyWage.toInput(),
    employmentPercent = employmentPercent.toInput(),
    dailyTargetHours = dailyTargetHours.toInput(),
    wageRules = WageRules(
        vacationPaySurchargePercent = vacationPaySurchargePercent.toInput(),
        holidaySurchargePercent = holidaySurchargePercent.toInput(),
        thirteenthMonthSurchargePercent = thirteenthMonthSurchargePercent.toInput(),
        ahvIvEoDeductionPercent = ahvIvEoDeductionPercent.toInput(),
        alvDeductionPercent = alvDeductionPercent.toInput(),
        suvaNbuDeductionPercent = suvaNbuDeductionPercent.toInput(),
        ktgDeductionPercent = ktgDeductionPercent.toInput(),
    ).withDefaults(),
)

fun EmploymentCondition.toPayload() = EmploymentConditionPayload(
    validFrom = validFrom,
    hourlyWage = hourlyWage.toConditionNumber(),
    employmentPercent = employmentPercent.toConditionNumber(),
    dailyTargetHours = dailyTargetHours.toConditionNumber(),
    vacationPaySurchargePercent = wageRules.vacationPaySurchargePercent.toConditionNumber(),
    holidaySurchargePercent = wageRules.holidaySurchargePercent.toConditionNumber(),
    thirteenthMonthSurchargePercent = wageRules.thirteenthMonthSurchargePercent.toConditionNumber(),
    ahvIvEoDeductionPercent = wageRules.ahvIvEoDeductionPercent.toConditionNumber(),
    alvDeductionPercent = wageRules.alvDeductionPercent.toConditionNumber(),
    suvaNbuDeductionPercent = wageRules.suvaNbuDeductionPercent.toConditionNumber(),
    ktgDeductionPercent = wageRules.ktgDeductionPercent.toConditionNumber(),
)

private const val PREFS_NAME = "employment_conditions_cache"
private const val KEY_ROWS = "rows"

/**
 * Last-known copy of the employment condition history, so the work time
 * summary has real numbers on a cold start and offline. The table is not
 * part of delta sync, so the whole GET list is cached as JSON.
 */
class EmploymentConditionStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(EmploymentConditionDto.serializer())

    private val _conditions = MutableStateFlow(read())
    val conditions: StateFlow<List<EmploymentCondition>> = _conditions.asStateFlow()

    private fun read(): List<EmploymentCondition> {
        val raw = prefs.getString(KEY_ROWS, null) ?: return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList()).toSortedDomain()
    }

    fun set(rows: List<EmploymentConditionDto>) {
        prefs.edit().putString(KEY_ROWS, json.encodeToString(serializer, rows)).apply()
        _conditions.value = rows.toSortedDomain()
    }

    /** Called from [ch.mcfx.urs.auth.AuthRepository.logout], like the other per-user caches. */
    fun clear() {
        prefs.edit().clear().apply()
        _conditions.value = emptyList()
    }

    private fun List<EmploymentConditionDto>.toSortedDomain() = map { it.toDomain() }.sortedBy { it.validFrom }
}

/** Online-only writes; every write is followed by a full reload of the list. */
class EmploymentConditionRepository(
    private val api: UrsApi,
    private val tokenStore: AuthTokenStore,
    private val store: EmploymentConditionStore,
) {
    val conditions: StateFlow<List<EmploymentCondition>> = store.conditions

    /** Lets network errors propagate; callers guard. */
    suspend fun refresh() {
        val userId = tokenStore.currentUserId ?: return
        store.set(api.getEmploymentConditions(userId))
    }

    suspend fun create(condition: EmploymentCondition) {
        val userId = tokenStore.currentUserId ?: return
        api.createEmploymentCondition(userId, condition.toPayload())
        refresh()
    }

    suspend fun update(condition: EmploymentCondition) {
        val userId = tokenStore.currentUserId ?: return
        api.updateEmploymentCondition(userId, condition.id, condition.toPayload())
        refresh()
    }

    suspend fun delete(id: String) {
        val userId = tokenStore.currentUserId ?: return
        api.deleteEmploymentCondition(userId, id)
        refresh()
    }
}
