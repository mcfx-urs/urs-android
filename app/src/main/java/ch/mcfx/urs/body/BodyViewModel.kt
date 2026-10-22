package ch.mcfx.urs.body

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.BodyMeasurementRepository
import ch.mcfx.urs.data.BodyMeasurementValues
import ch.mcfx.urs.data.local.BodyMeasurementEntity
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The list of stored readings, newest first. */
class BodyViewModel(private val repository: BodyMeasurementRepository) : ViewModel() {

    val measurements: StateFlow<List<BodyMeasurementEntity>?> = repository.observeMeasurements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                BodyViewModel(app.container.bodyMeasurementRepository)
            }
        }
    }
}

/** Form text per value; kept as strings so a half-typed number is never lost. */
data class BodyFormState(
    val date: String = LocalDate.now().toString(),
    val time: String = LocalTime.now().format(TIME_FORMAT),
    val weight: String = "",
    val fat: String = "",
    val muscle: String = "",
    val water: String = "",
    val bone: String = "",
    val bmi: String = "",
    val pulse: String = "",
    val submitting: Boolean = false,
    val missingValues: Boolean = false,
    val loaded: Boolean = true,
)

/** What the last photo scan produced; drives the message above the form. */
sealed interface ScanState {
    data object Idle : ScanState
    data object Reading : ScanState
    data object NotFound : ScanState
    data class Done(val valuesRead: Int) : ScanState
}

/** Plausibility notes for the review step; each is shown as a hint, never blocks saving. */
enum class BodyHint { SHARES_DONT_ADD_UP, HEIGHT_DIFFERS }

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val STORE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

class BodyEditViewModel(
    private val repository: BodyMeasurementRepository,
    private val cacheDir: File,
) : ViewModel() {

    private val _form = MutableStateFlow(BodyFormState())
    val form: StateFlow<BodyFormState> = _form.asStateFlow()

    private val _scan = MutableStateFlow<ScanState>(ScanState.Idle)
    val scan: StateFlow<ScanState> = _scan.asStateFlow()

    private val _photo = MutableStateFlow<ImageBitmap?>(null)
    val photo: StateFlow<ImageBitmap?> = _photo.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    // Height implied by the latest stored reading (sqrt(weight / BMI)), for the plausibility hint.
    private var knownHeightMeters: Double? = null
    private var editingId: Long? = null
    private var photoFile: File? = null

    init {
        viewModelScope.launch {
            knownHeightMeters = repository.observeMeasurements().first().firstNotNullOfOrNull { m ->
                val w = m.weightKg
                val b = m.bmi
                if (w != null && b != null && b > 0) sqrt(w / b) else null
            }
        }
    }

    /** Loads the reading to edit; a null id keeps the fresh form for a new one. */
    fun load(id: Long?) {
        if (id == null || editingId == id) return
        editingId = id
        _form.value = BodyFormState(loaded = false)
        viewModelScope.launch {
            val m = repository.getMeasurement(id) ?: return@launch
            val at = LocalDateTime.parse(m.measuredAt, STORE_FORMAT)
            _form.value = BodyFormState(
                date = at.toLocalDate().toString(),
                time = at.toLocalTime().format(TIME_FORMAT),
                weight = m.weightKg.text(), fat = m.fatPercent.text(), muscle = m.musclePercent.text(),
                water = m.waterPercent.text(), bone = m.boneKg.text(), bmi = m.bmi.text(), pulse = m.pulseBpm?.toString() ?: "",
            )
        }
    }

    fun setDate(value: String) = _form.update { it.copy(date = value) }
    fun setTime(value: String) = _form.update { it.copy(time = value) }
    fun setWeight(value: String) = _form.update { it.copy(weight = value, missingValues = false) }
    fun setFat(value: String) = _form.update { it.copy(fat = value, missingValues = false) }
    fun setMuscle(value: String) = _form.update { it.copy(muscle = value, missingValues = false) }
    fun setWater(value: String) = _form.update { it.copy(water = value, missingValues = false) }
    fun setBone(value: String) = _form.update { it.copy(bone = value, missingValues = false) }
    fun setBmi(value: String) = _form.update { it.copy(bmi = value, missingValues = false) }
    fun setPulse(value: String) = _form.update { it.copy(pulse = value, missingValues = false) }

    /** The cache file the camera app writes the photo to; replaced by every new scan. */
    fun newPhotoFile(): File {
        discardPhoto()
        val dir = File(cacheDir, PHOTO_DIR).apply { mkdirs() }
        return File(dir, "scan.jpg").also { photoFile = it }
    }

    /** Called once the camera app delivered the photo: reads the display and fills the form. */
    fun onPhotoTaken() {
        val file = photoFile ?: return
        _scan.value = ScanState.Reading
        viewModelScope.launch {
            try {
                val reading = withContext(Dispatchers.Default) {
                    ScalePhotoLoader.loadGray(file)?.let { ScaleDisplayReader.read(it) }
                }
                val preview: Bitmap? = withContext(Dispatchers.Default) { ScalePhotoLoader.loadPreview(file) }
                _photo.value = preview?.asImageBitmap()
                if (reading == null) {
                    _scan.value = ScanState.NotFound
                    return@launch
                }
                var read = 0
                _form.update { form ->
                    fun pick(value: Double?, old: String, decimals: Int): String =
                        if (value == null) old else { read++; "%.${decimals}f".format(java.util.Locale.ROOT, value) }
                    form.copy(
                        weight = pick(reading.weightKg, form.weight, 2),
                        fat = pick(reading.fatPercent, form.fat, 1),
                        muscle = pick(reading.musclePercent, form.muscle, 1),
                        water = pick(reading.waterPercent, form.water, 1),
                        bone = pick(reading.boneKg, form.bone, 1),
                        bmi = pick(reading.bmi, form.bmi, 1),
                        pulse = reading.pulseBpm?.let { read++; it.toString() } ?: form.pulse,
                        missingValues = false,
                    )
                }
                _scan.value = if (read == 0) ScanState.NotFound else ScanState.Done(read)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _scan.value = ScanState.NotFound
            }
        }
    }

    /** Camera cancelled or the photo is no longer needed. */
    fun discardPhoto() {
        photoFile?.delete()
        photoFile = null
        _photo.value = null
        _scan.value = ScanState.Idle
    }

    fun hints(form: BodyFormState): Set<BodyHint> {
        val hints = mutableSetOf<BodyHint>()
        val fat = form.fat.number()
        val muscle = form.muscle.number()
        val bone = form.bone.number()
        if (fat != null && muscle != null && bone != null && abs(fat + muscle + bone - 100.0) > 3.0) hints += BodyHint.SHARES_DONT_ADD_UP
        val weight = form.weight.number()
        val bmi = form.bmi.number()
        val known = knownHeightMeters
        if (weight != null && bmi != null && bmi > 0 && known != null && abs(sqrt(weight / bmi) - known) / known > 0.03) {
            hints += BodyHint.HEIGHT_DIFFERS
        }
        return hints
    }

    fun save() {
        val form = _form.value
        val values = BodyMeasurementValues(
            measuredAt = "${form.date} ${form.time}:00",
            weightKg = form.weight.number(), fatPercent = form.fat.number(), musclePercent = form.muscle.number(),
            waterPercent = form.water.number(), boneKg = form.bone.number(), bmi = form.bmi.number(),
            pulseBpm = form.pulse.trim().toIntOrNull(),
        )
        if (values.weightKg == null && values.fatPercent == null && values.musclePercent == null && values.waterPercent == null &&
            values.boneKg == null && values.bmi == null && values.pulseBpm == null
        ) {
            _form.update { it.copy(missingValues = true) }
            return
        }
        _form.update { it.copy(submitting = true) }
        viewModelScope.launch {
            val id = editingId
            if (id == null) repository.create(values) else repository.update(id, values)
            discardPhoto()
            _saved.value = true
        }
    }

    fun delete() {
        val id = editingId ?: return
        viewModelScope.launch {
            repository.delete(id)
            discardPhoto()
            _saved.value = true
        }
    }

    override fun onCleared() {
        photoFile?.delete()
    }

    companion object {
        private const val PHOTO_DIR = "body-photos"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                BodyEditViewModel(app.container.bodyMeasurementRepository, app.cacheDir)
            }
        }
    }
}

private fun String.number(): Double? = trim().replace(',', '.').toDoubleOrNull()

private fun Double?.text(): String = this?.toString() ?: ""
