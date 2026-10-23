package ch.mcfx.urs.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.UserReminderRepository
import ch.mcfx.urs.data.local.UserReminderEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal val STORE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

/** The list, split the way it is shown: overdue first, then upcoming, finished ones last. */
data class ReminderSections(
    val overdue: List<UserReminderEntity>,
    val upcoming: List<UserReminderEntity>,
    val done: List<UserReminderEntity>,
)

class RemindersViewModel(private val repository: UserReminderRepository) : ViewModel() {

    // A new "now" every minute, so a reminder turns overdue without a data change.
    private val minuteTicker = flow {
        while (true) {
            emit(LocalDateTime.now().format(STORE_FORMAT))
            delay(60_000)
        }
    }

    val sections: StateFlow<ReminderSections?> = combine(repository.observeReminders(), minuteTicker) { all, now ->
        val (open, done) = all.partition { it.status == UserReminderEntity.STATUS_OPEN }
        val (overdue, upcoming) = open.partition { it.remindAt <= now }
        ReminderSections(overdue = overdue, upcoming = upcoming, done = done.sortedByDescending { it.remindAt })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { repository.refreshFromBackend() }
    }

    /** Arms the alarms of all open reminders, e.g. after exact alarms were allowed. */
    fun rearmAll() {
        viewModelScope.launch { repository.rearmAll() }
    }

    fun markDone(reminder: UserReminderEntity) {
        viewModelScope.launch { repository.markDone(reminder.id) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                RemindersViewModel(app.container.userReminderRepository)
            }
        }
    }
}

data class ReminderFormState(
    val title: String = "",
    val date: String = LocalDate.now().toString(),
    val time: String = LocalTime.now().plusHours(1).withSecond(0).format(TIME_FORMAT),
    val loaded: Boolean = true,
)

class ReminderEditViewModel(private val repository: UserReminderRepository) : ViewModel() {

    private val _form = MutableStateFlow(ReminderFormState())
    val form: StateFlow<ReminderFormState> = _form.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    private var editing: UserReminderEntity? = null

    /** Null starts a new reminder one hour from now; an id loads that reminder for editing. */
    fun load(reminderId: Long?) {
        if (reminderId == null) {
            applyTime(LocalDateTime.now().plusHours(1))
            return
        }
        _form.update { it.copy(loaded = false) }
        viewModelScope.launch {
            val reminder = repository.getReminder(reminderId) ?: run {
                _saved.value = true
                return@launch
            }
            editing = reminder
            val at = LocalDateTime.parse(reminder.remindAt, STORE_FORMAT)
            _form.value = ReminderFormState(
                title = reminder.title, date = at.toLocalDate().toString(), time = at.format(TIME_FORMAT),
            )
        }
    }

    fun setTitle(value: String) = _form.update { it.copy(title = value) }

    fun setDate(value: String) = _form.update { it.copy(date = value) }

    fun setTime(value: String) = _form.update { it.copy(time = value) }

    fun pickInOneHour() = applyTime(LocalDateTime.now().plusHours(1))

    /** 19:00 today, or tomorrow once it is later than that. */
    fun pickThisEvening() {
        val today = LocalDate.now().atTime(19, 0)
        applyTime(if (today.isAfter(LocalDateTime.now())) today else today.plusDays(1))
    }

    fun pickTomorrowMorning() = applyTime(LocalDate.now().plusDays(1).atTime(8, 0))

    private fun applyTime(at: LocalDateTime) =
        _form.update { it.copy(date = at.toLocalDate().toString(), time = at.format(TIME_FORMAT)) }

    fun save() {
        val form = _form.value
        val title = form.title.trim()
        if (title.isEmpty() || !form.loaded) return
        val remindAt = "${form.date} ${form.time}:00"
        val current = editing
        viewModelScope.launch {
            if (current == null) {
                repository.create(title, remindAt)
            } else {
                // Moving a finished reminder to a new time opens it again.
                val status = if (remindAt != current.remindAt) UserReminderEntity.STATUS_OPEN else current.status
                repository.update(current.id, title, remindAt, status)
            }
            _saved.value = true
        }
    }

    fun delete() {
        val current = editing ?: return
        viewModelScope.launch {
            repository.delete(current.id)
            _saved.value = true
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                ReminderEditViewModel(app.container.userReminderRepository)
            }
        }
    }
}
