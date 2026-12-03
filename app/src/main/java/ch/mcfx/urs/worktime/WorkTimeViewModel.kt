package ch.mcfx.urs.worktime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.EmploymentCondition
import ch.mcfx.urs.data.EmploymentConditionRepository
import ch.mcfx.urs.data.WorkTimeRepository
import ch.mcfx.urs.data.local.WorkTimeEntryWithBreaks
import ch.mcfx.urs.data.local.WorkTimeMonthOverrideEntity
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface WorkTimeUiState {
    data object Loading : WorkTimeUiState
    data class Data(
        val entries: List<WorkTimeEntryWithBreaks>,
        /** Sorted by valid-from ascending; see [ch.mcfx.urs.data.conditionOn]. */
        val conditions: List<EmploymentCondition>,
        val monthOverrides: List<WorkTimeMonthOverrideEntity>,
    ) : WorkTimeUiState
}

private val breakDraftIds = AtomicLong()

// Form times are entered as "HH:mm" (no seconds picker in this simple text
// form) and normalized to "HH:mm:ss" only at submit time, matching what the
// backend's TIME columns and WorkTimeCalculations both expect.
data class BreakDraft(val id: Long = breakDraftIds.incrementAndGet(), val startTime: String = "", val endTime: String = "")

data class WorkTimeFormState(
    // null = creating a new entry; set = editing this local row (its date
    // isn't editable — see EntryForm — but is still carried through PUT).
    val editingEntryId: Long? = null,
    val date: String = LocalDate.now().toString(),
    val workStart: String = "",
    val workEnd: String = "",
    val targetDailyHours: String = "",
    // Default on since the paid morning break applies almost every day —
    // see WorkTimeEntryEntity.paidBreak.
    val paidBreak: Boolean = true,
    // Default off — most days don't require eating out, see
    // WorkTimeEntryEntity.mealAllowance.
    val mealAllowance: Boolean = false,
    val comment: String = "",
    val breaks: List<BreakDraft> = emptyList(),
    val submitting: Boolean = false,
    val submitFailed: Boolean = false,
) {
    val isValid: Boolean
        get() = date.isNotBlank() && isValidTimeInput(workStart) && isValidTimeInput(workEnd) &&
            breaks.all { isValidTimeInput(it.startTime) && isValidTimeInput(it.endTime) }
}

class WorkTimeViewModel(
    private val repository: WorkTimeRepository,
    private val employmentConditionRepository: EmploymentConditionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<WorkTimeUiState>(WorkTimeUiState.Loading)
    val uiState: StateFlow<WorkTimeUiState> = _uiState.asStateFlow()

    private val _formState = MutableStateFlow(WorkTimeFormState())
    val formState: StateFlow<WorkTimeFormState> = _formState.asStateFlow()

    private val _showForm = MutableStateFlow(false)
    val showForm: StateFlow<Boolean> = _showForm.asStateFlow()

    private val _showOverrideSheet = MutableStateFlow(false)
    val showOverrideSheet: StateFlow<Boolean> = _showOverrideSheet.asStateFlow()

    private val _overrideSaveFailed = MutableStateFlow(false)
    val overrideSaveFailed: StateFlow<Boolean> = _overrideSaveFailed.asStateFlow()

    private val _pendingDeleteEntryId = MutableStateFlow<Long?>(null)
    val pendingDeleteEntryId: StateFlow<Long?> = _pendingDeleteEntryId.asStateFlow()

    private val today = LocalDate.now()
    private val _selectedYear = MutableStateFlow(today.year)
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _selectedMonth = MutableStateFlow(today.monthValue)
    val selectedMonth: StateFlow<Int> = _selectedMonth.asStateFlow()

    init {
        // Entries/overrides are Room-backed Flows and the employment
        // conditions a SharedPreferences cache, so the history screen has
        // something to show on a cold start with no connectivity — load()
        // below only refreshes them opportunistically.
        viewModelScope.launch {
            combine(
                repository.observeEntries(),
                repository.observeMonthOverrides(),
                employmentConditionRepository.conditions,
            ) { entries, overrides, conditions ->
                WorkTimeUiState.Data(
                    entries = entries,
                    conditions = conditions,
                    monthOverrides = overrides,
                )
            }.collect { _uiState.value = it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch { repository.refreshFromBackend() }
        viewModelScope.launch {
            try {
                employmentConditionRepository.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort refresh — on failure, keep showing whatever
                // was already cached rather than blanking it out.
            }
        }
    }

    fun selectMonth(year: Int, month: Int) {
        _selectedYear.value = year
        _selectedMonth.value = month
    }

    fun openOverrideSheet() {
        _overrideSaveFailed.value = false
        _showOverrideSheet.value = true
    }

    fun closeOverrideSheet() {
        _showOverrideSheet.value = false
    }

    fun setMonthOverride(daysWorked: String, bvgAmount: String) {
        viewModelScope.launch {
            try {
                if (daysWorked.isBlank() && bvgAmount.isBlank()) {
                    repository.clearMonthOverride(_selectedYear.value, _selectedMonth.value)
                } else {
                    repository.setMonthOverride(_selectedYear.value, _selectedMonth.value, daysWorked, bvgAmount)
                }
                _showOverrideSheet.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _overrideSaveFailed.value = true
            }
        }
    }

    fun clearMonthOverride() {
        viewModelScope.launch {
            try {
                repository.clearMonthOverride(_selectedYear.value, _selectedMonth.value)
                _showOverrideSheet.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _overrideSaveFailed.value = true
            }
        }
    }

    fun openForm() {
        _formState.value = WorkTimeFormState()
        _showForm.value = true
    }

    /**
     * Loads the entry fresh from Room (not from [uiState], which may not
     * have emitted yet on a cold navigation into this screen) and pre-fills
     * the same form the create flow uses — [showForm] flips to `true` only
     * once that load completes, so the screen shows its loading indicator
     * until then rather than a flash of an empty form.
     */
    fun openFormForEdit(entryId: Long) {
        viewModelScope.launch {
            val entry = repository.getEntry(entryId) ?: return@launch
            _formState.value = WorkTimeFormState(
                editingEntryId = entry.entry.id,
                date = entry.entry.date,
                workStart = entry.entry.workStart.take(5),
                workEnd = entry.entry.workEnd.take(5),
                targetDailyHours = entry.entry.targetDailyHours,
                paidBreak = entry.entry.paidBreak,
                mealAllowance = entry.entry.mealAllowance,
                comment = entry.entry.comment,
                breaks = entry.breaks.map { BreakDraft(startTime = it.startTime.take(5), endTime = it.endTime.take(5)) },
            )
            _showForm.value = true
        }
    }

    fun closeForm() {
        _showForm.value = false
    }

    /** Asks for delete confirmation of the entry currently open in the edit form. */
    fun requestDelete() {
        _pendingDeleteEntryId.value = _formState.value.editingEntryId ?: return
    }

    fun cancelDelete() {
        _pendingDeleteEntryId.value = null
    }

    fun confirmDelete() {
        val id = _pendingDeleteEntryId.value ?: return
        _pendingDeleteEntryId.value = null
        // Local delete inside repository.deleteEntry is immediate and
        // effectively can't fail — no submitting/failure UI state needed
        // here, unlike the form's submit().
        viewModelScope.launch {
            repository.deleteEntry(id)
            _showForm.value = false
        }
    }

    fun setDate(value: String) = _formState.update { it.copy(date = value) }

    fun setWorkStart(value: String) = _formState.update { it.copy(workStart = value) }

    fun setWorkEnd(value: String) = _formState.update { it.copy(workEnd = value) }

    fun setTargetDailyHours(value: String) = _formState.update { it.copy(targetDailyHours = value) }

    fun setPaidBreak(value: Boolean) = _formState.update { it.copy(paidBreak = value) }

    fun setMealAllowance(value: Boolean) = _formState.update { it.copy(mealAllowance = value) }

    fun setComment(value: String) = _formState.update { it.copy(comment = value) }

    /** @return the new break's id, so the caller can move keyboard focus onto its start-time field. */
    fun addBreak(): Long {
        val draft = BreakDraft()
        _formState.update { it.copy(breaks = it.breaks + draft) }
        return draft.id
    }

    fun removeBreak(id: Long) = _formState.update { state -> state.copy(breaks = state.breaks.filterNot { it.id == id }) }

    fun setBreakStart(id: Long, value: String) = _formState.update { state ->
        state.copy(breaks = state.breaks.map { if (it.id == id) it.copy(startTime = value) else it })
    }

    fun setBreakEnd(id: Long, value: String) = _formState.update { state ->
        state.copy(breaks = state.breaks.map { if (it.id == id) it.copy(endTime = value) else it })
    }

    fun submit() {
        val form = _formState.value
        if (!form.isValid || form.submitting) return

        viewModelScope.launch {
            _formState.update { it.copy(submitting = true, submitFailed = false) }
            try {
                val breaksArg = form.breaks.map { it.startTime.withSeconds() to it.endTime.withSeconds() }
                val editingEntryId = form.editingEntryId
                if (editingEntryId != null) {
                    repository.updateEntry(
                        localId = editingEntryId,
                        date = form.date,
                        workStart = form.workStart.withSeconds(),
                        workEnd = form.workEnd.withSeconds(),
                        targetDailyHours = form.targetDailyHours,
                        paidBreak = form.paidBreak,
                        mealAllowance = form.mealAllowance,
                        comment = form.comment.trim(),
                        breaks = breaksArg,
                    )
                } else {
                    repository.createEntry(
                        date = form.date,
                        workStart = form.workStart.withSeconds(),
                        workEnd = form.workEnd.withSeconds(),
                        targetDailyHours = form.targetDailyHours,
                        paidBreak = form.paidBreak,
                        mealAllowance = form.mealAllowance,
                        comment = form.comment.trim(),
                        breaks = breaksArg,
                    )
                }
                // Both paths above are local-only writes that return instantly —
                // no network round-trip to wait on, so the form can close
                // right away. A later sync failure surfaces via the entry's
                // own pending/failed badge (see WorkTimeScreen), not here.
                _showForm.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _formState.update { it.copy(submitting = false, submitFailed = true) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                WorkTimeViewModel(app.container.workTimeRepository, app.container.employmentConditionRepository)
            }
        }
    }
}

// Submit is only reachable once isValidTimeInput has confirmed "HH:mm", so
// appending seconds unconditionally is safe.
private fun String.withSeconds(): String = "$this:00"
