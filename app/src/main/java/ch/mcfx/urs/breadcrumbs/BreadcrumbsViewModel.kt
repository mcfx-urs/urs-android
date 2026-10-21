package ch.mcfx.urs.breadcrumbs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.LocationHistoryRepository
import ch.mcfx.urs.data.local.LocationHistoryDao
import ch.mcfx.urs.data.local.LocationHistoryEntity
import ch.mcfx.urs.location.GradientMode
import ch.mcfx.urs.location.LineWidthMode
import ch.mcfx.urs.location.LocationHistorySettingsStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.ln

/**
 * Approximate day-based windows rather than calendar-month arithmetic — good
 * enough for a browsing filter, and avoids picking a timezone/day-of-month
 * convention nothing else here needs to care about. [TODAY] is the one
 * exception (GitHub issue #92): a real calendar-day boundary (local midnight
 * through now), not a rolling window — that's the whole point of the
 * preset. [days] still holds 1 for it, the same upper bound as [LAST_DAY],
 * so duration comparisons elsewhere (e.g. the segment-chunking cutoff,
 * GitHub issue #93) stay meaningful.
 */
enum class TimeRange(val days: Long?) {
    TODAY(1),
    LAST_DAY(1),
    LAST_WEEK(7),
    LAST_MONTH(30),
    LAST_3_MONTHS(90),
    LAST_6_MONTHS(180),
    LAST_YEAR(365),
    ALL(null),
    ;

    fun toSinceMillis(): Long = when (this) {
        TODAY -> LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        else -> days?.let { Instant.now().minus(it, ChronoUnit.DAYS).toEpochMilli() } ?: 0L
    }
}

/**
 * Either one of the fixed [TimeRange] presets, or an explicit [Custom]
 * from/to instant pair picked via the custom-range sheet (GitHub issue #76)
 * — [BreadcrumbsPointsState.range] and [BreadcrumbsViewModel.selectedRange] use this
 * instead of a bare [TimeRange] so a custom pick and the preset dropdown can
 * share the same "what's currently active" slot. Picking a preset always
 * replaces an active custom pick and vice versa — there's no "both" state.
 */
sealed interface BreadcrumbsRange {
    data class Preset(val range: TimeRange) : BreadcrumbsRange
    data class Custom(val fromMillis: Long, val toMillis: Long) : BreadcrumbsRange
}

/**
 * Duration in days, or `null` for an unbounded range ([TimeRange.ALL]) —
 * used to compare the currently selected range against the segment-chunking
 * cutoff setting (GitHub issue #93): a [Custom] pick has no matching
 * [TimeRange] of its own, so this derives its duration directly from its
 * two millis bounds instead.
 */
fun BreadcrumbsRange.durationDays(): Long? = when (this) {
    is BreadcrumbsRange.Preset -> range.days
    is BreadcrumbsRange.Custom -> (toMillis - fromMillis) / (24 * 60 * 60 * 1000L)
}

/**
 * [points] bundled together with the exact [range] they were queried for —
 * never exposed as two independently-updating StateFlows. [selectedRange]
 * (below) updates the instant the user picks a new range, so the dropdown
 * label reacts immediately; but the Room query behind [observeSince] only
 * resolves a Flow-dispatch-and-query round trip later. If the map read
 * `selectedRange` and `points` as two separate StateFlows (as this used to
 * do), Compose would recompose once with (new range, still-old points) —
 * confirmed via logcat, e.g. `points.size` flipping 174→1661 across two
 * consecutive recompositions for one selection — and the map's own
 * zoom-to-bounding-box effect had no reliable way to tell that first,
 * mismatched recomposition apart from the real one: it raced
 * `mapView.post()` (UI message queue) against this Flow's coroutine
 * dispatch, two independent async mechanisms with no ordering guarantee
 * between them, so which one "won" and decided the final camera position
 * was pure timing luck — worked in some runs, silently stuck on a stale,
 * wrongly-zoomed viewport in others. Bundling them here means the map only
 * ever observes a (range, points) pair that was already consistent at
 * emission time — there is no intermediate mismatched state to race against.
 */
data class BreadcrumbsPointsState(val range: BreadcrumbsRange, val points: List<LocationHistoryEntity>)

/**
 * Track rendering options, read from [LocationHistorySettingsStore] when the
 * screen opens. [segmentChunkingCutoffDays]/[maxGradientChunksPerSegment]/
 * [minGradientChunkMeters] configure the gradient sub-chunking (GitHub issue
 * #93) — `null` cutoff days means [TimeRange.ALL], which never disables
 * sub-chunking regardless of the selected range.
 */
data class TrackStyle(
    val gradientStops: List<Int>,
    val lineWidth: TrackLineWidth,
    val haloEnabled: Boolean,
    val segmentChunkingCutoffDays: Long?,
    val maxGradientChunksPerSegment: Int,
    val minGradientChunkMeters: Double,
)

private const val LINE_WIDTH_THICK_UP_TO_KM = 5.0
private const val LINE_WIDTH_THIN_FROM_KM = 200.0

/**
 * Track line width. In variable mode the width runs from [thickDp] (route up
 * to 5 km) down to [thinDp] (route of 200 km or more), interpolated on a
 * logarithmic distance scale.
 */
data class TrackLineWidth(val variable: Boolean, val fixedDp: Float, val thickDp: Float, val thinDp: Float) {
    fun dpForDistanceKm(totalKm: Double): Float {
        if (!variable) return fixedDp
        val t = (ln(totalKm.coerceIn(LINE_WIDTH_THICK_UP_TO_KM, LINE_WIDTH_THIN_FROM_KM) / LINE_WIDTH_THICK_UP_TO_KM) /
            ln(LINE_WIDTH_THIN_FROM_KM / LINE_WIDTH_THICK_UP_TO_KM)).toFloat()
        return thickDp + (thinDp - thickDp) * t
    }
}

/** Oldest-point brightness as a fraction of the base colour's own value — never fully black unless the base colour itself is. */
private const val INTENSITY_MIN_VALUE_FRACTION = 0.25f

/**
 * Two stops sharing [baseArgb]'s hue/saturation, varying only value (GitHub
 * issue #66) — dim for the oldest point, the base colour's own brightness for
 * the newest. Two stops are enough for a smooth ramp here (unlike the HUE
 * mode's three fixed hues): [BreadcrumbsScreen]'s blendGradientStops already
 * linearly interpolates between them per segment.
 */
private fun intensityGradientStops(baseArgb: Int): List<Int> {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(baseArgb, hsv)
    val dim = hsv.copyOf().also { it[2] *= INTENSITY_MIN_VALUE_FRACTION }
    val alpha = android.graphics.Color.alpha(baseArgb)
    return listOf(android.graphics.Color.HSVToColor(alpha, dim), baseArgb)
}

@OptIn(ExperimentalCoroutinesApi::class)
class BreadcrumbsViewModel(
    private val locationHistoryDao: LocationHistoryDao,
    private val locationHistoryRepository: LocationHistoryRepository,
    private val settingsStore: LocationHistorySettingsStore,
) : ViewModel() {

    private val _selectedRange = MutableStateFlow<BreadcrumbsRange>(BreadcrumbsRange.Preset(TimeRange.TODAY))
    val selectedRange: StateFlow<BreadcrumbsRange> = _selectedRange.asStateFlow()

    private val _pointsState = MutableStateFlow(BreadcrumbsPointsState(BreadcrumbsRange.Preset(TimeRange.TODAY), emptyList()))
    val pointsState: StateFlow<BreadcrumbsPointsState> = _pointsState.asStateFlow()

    // Read once at construction — changing these lives in Location History
    // settings, which recreates this ViewModel on the way back here.
    val trackStyle: TrackStyle = TrackStyle(
        gradientStops = when (settingsStore.gradientMode()) {
            GradientMode.HUE -> settingsStore.trackColors()
            // Reuses the "newest" hue-mode stop as the intensity base colour
            // (see LocationHistorySettingsScreen) rather than a separate
            // stored colour — one fewer setting to keep in sync.
            GradientMode.INTENSITY -> intensityGradientStops(settingsStore.trackColors().last())
        },
        lineWidth = TrackLineWidth(
            variable = settingsStore.lineWidthMode() == LineWidthMode.VARIABLE,
            fixedDp = settingsStore.lineWidthFixedDp(),
            thickDp = settingsStore.lineWidthThickDp(),
            thinDp = settingsStore.lineWidthThinDp(),
        ),
        haloEnabled = settingsStore.isTrackHaloEnabled(),
        segmentChunkingCutoffDays = settingsStore.segmentChunkingCutoff().days,
        maxGradientChunksPerSegment = settingsStore.maxGradientChunksPerSegment(),
        minGradientChunkMeters = settingsStore.minGradientChunkMeters().toDouble(),
    )

    private val _mutedMap = MutableStateFlow(settingsStore.isMutedMap())
    val mutedMap: StateFlow<Boolean> = _mutedMap.asStateFlow()

    init {
        // Pull the full server-side history down on load so points
        // captured on another install of this same account also show up
        // here — observeSince below only ever sees this device's local Room.
        viewModelScope.launch { locationHistoryRepository.refreshFromBackend() }
        viewModelScope.launch {
            _selectedRange
                .flatMapLatest { range ->
                    val points = when (range) {
                        is BreadcrumbsRange.Preset -> locationHistoryDao.observeSince(range.range.toSinceMillis())
                        is BreadcrumbsRange.Custom -> locationHistoryDao.observeBetween(range.fromMillis, range.toMillis)
                    }
                    points.map { BreadcrumbsPointsState(range, it) }
                }
                .collect { _pointsState.value = it }
        }
    }

    fun selectRange(range: TimeRange) {
        _selectedRange.value = BreadcrumbsRange.Preset(range)
    }

    fun selectCustomRange(fromMillis: Long, toMillis: Long) {
        _selectedRange.value = BreadcrumbsRange.Custom(fromMillis, toMillis)
    }

    fun setMutedMap(muted: Boolean) {
        settingsStore.setMutedMap(muted)
        _mutedMap.value = muted
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                BreadcrumbsViewModel(
                    app.container.database.locationHistoryDao(),
                    app.container.locationHistoryRepository,
                    app.container.locationHistorySettingsStore,
                )
            }
        }
    }
}
