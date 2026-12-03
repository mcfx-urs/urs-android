package ch.mcfx.urs.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.DefaultWageRules
import ch.mcfx.urs.data.EmploymentCondition
import ch.mcfx.urs.data.EmploymentConditionRepository
import ch.mcfx.urs.data.WageRules
import ch.mcfx.urs.data.toConditionNumber
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

enum class EmploymentConditionError { DUPLICATE_DATE, FAILED }

/**
 * The row being edited or added. [id] is null for a new row; every value is
 * the unsaved text input.
 */
data class EmploymentConditionEditorState(
    val id: String?,
    val validFrom: String,
    val hourlyWage: String,
    val employmentPercent: String,
    val dailyTargetHours: String,
    val wageRules: WageRules,
    val confirmingDelete: Boolean = false,
    val saving: Boolean = false,
    val error: EmploymentConditionError? = null,
) {
    val isValid: Boolean
        get() {
            val date = runCatching { LocalDate.parse(validFrom) }.getOrNull()
            val rates = listOf(
                wageRules.vacationPaySurchargePercent,
                wageRules.holidaySurchargePercent,
                wageRules.thirteenthMonthSurchargePercent,
                wageRules.ahvIvEoDeductionPercent,
                wageRules.alvDeductionPercent,
                wageRules.suvaNbuDeductionPercent,
                wageRules.ktgDeductionPercent,
                employmentPercent,
            )
            return date != null &&
                inRange(hourlyWage, 999_999.99) &&
                inRange(dailyTargetHours, 24.0) &&
                rates.all { inRange(it, 100.0) }
        }

    fun toCondition() = EmploymentCondition(
        id = id.orEmpty(),
        validFrom = validFrom,
        hourlyWage = hourlyWage,
        employmentPercent = employmentPercent,
        dailyTargetHours = dailyTargetHours,
        wageRules = wageRules,
    )
}

/** Blank is allowed (the value is then unset); anything else must parse and lie in 0..[max]. */
private fun inRange(value: String?, max: Double): Boolean {
    if (value.isNullOrBlank()) return true
    val number = value.toConditionNumber() ?: return false
    return number in 0.0..max
}

/**
 * Settings → Account → Employment conditions (#137): the dated history of
 * hourly wage, employment percent, daily target hours and wage rates
 * (mcfx-urs/urs-backend#28). Writes are online-only.
 */
class EmploymentConditionsViewModel(private val repository: EmploymentConditionRepository) : ViewModel() {

    val conditions: StateFlow<List<EmploymentCondition>> = repository.conditions

    private val _editor = MutableStateFlow<EmploymentConditionEditorState?>(null)
    val editor: StateFlow<EmploymentConditionEditorState?> = _editor.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep showing the cached list.
            }
        }
    }

    /** A new row starts from the latest row's values, dated today. */
    fun openNew() {
        val latest = conditions.value.lastOrNull()
        _editor.value = EmploymentConditionEditorState(
            id = null,
            validFrom = LocalDate.now().toString(),
            hourlyWage = latest?.hourlyWage.orEmpty(),
            employmentPercent = latest?.employmentPercent.orEmpty(),
            dailyTargetHours = latest?.dailyTargetHours.orEmpty(),
            wageRules = latest?.wageRules ?: DefaultWageRules,
        )
    }

    fun openEdit(condition: EmploymentCondition) {
        _editor.value = EmploymentConditionEditorState(
            id = condition.id,
            validFrom = condition.validFrom,
            hourlyWage = condition.hourlyWage,
            employmentPercent = condition.employmentPercent,
            dailyTargetHours = condition.dailyTargetHours,
            wageRules = condition.wageRules,
        )
    }

    fun closeEditor() {
        _editor.value = null
    }

    fun update(transform: (EmploymentConditionEditorState) -> EmploymentConditionEditorState) =
        _editor.update { current -> current?.let(transform)?.copy(error = null) }

    fun requestDelete() = _editor.update { it?.copy(confirmingDelete = true) }

    fun cancelDelete() = _editor.update { it?.copy(confirmingDelete = false) }

    fun save() {
        val editor = _editor.value ?: return
        if (!editor.isValid || editor.saving) return
        _editor.update { it?.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val condition = editor.toCondition()
                if (editor.id == null) repository.create(condition) else repository.update(condition)
                _editor.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = if (e is HttpException && e.code() == 409) {
                    EmploymentConditionError.DUPLICATE_DATE
                } else {
                    EmploymentConditionError.FAILED
                }
                _editor.update { it?.copy(saving = false, error = error) }
            }
        }
    }

    fun confirmDelete() {
        val editor = _editor.value ?: return
        val id = editor.id ?: return
        if (editor.saving) return
        _editor.update { it?.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                repository.delete(id)
                _editor.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _editor.update { it?.copy(saving = false, confirmingDelete = false, error = EmploymentConditionError.FAILED) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                EmploymentConditionsViewModel(app.container.employmentConditionRepository)
            }
        }
    }
}
