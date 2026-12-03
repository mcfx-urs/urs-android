package ch.mcfx.urs.data

import ch.mcfx.urs.data.local.WorkTimeEntryWithBreaks
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun rangeHours(start: String, end: String): Float? {
    val t1 = runCatching { LocalTime.parse(start, TimeFormatter) }.getOrNull() ?: return null
    val t2 = runCatching { LocalTime.parse(end, TimeFormatter) }.getOrNull() ?: return null
    return java.time.Duration.between(t1, t2).toMinutes() / 60f
}

private const val PaidBreakHours = 0.25f

// Primitive-parameter core so it can be shared between a saved entry
// (WorkTimeEntryWithBreaks below) and the add/edit form's live preview
// (WorkTimeFormState, in the worktime package) without either depending on
// the other's type.
fun dailyHoursWorked(workStart: String, workEnd: String, paidBreak: Boolean, breaks: List<Pair<String, String>>): Float? =
    rangeHours(workStart, workEnd)?.let { workSpan ->
        val withoutBreaks = breaks.fold(workSpan) { acc, (start, end) -> acc - (rangeHours(start, end) ?: 0f) }
        if (paidBreak) withoutBreaks + PaidBreakHours else withoutBreaks
    }

private fun WorkTimeEntryWithBreaks.dailyHoursWorked(): Float? =
    dailyHoursWorked(entry.workStart, entry.workEnd, entry.paidBreak, breaks.map { it.startTime to it.endTime })

/**
 * Client-side mirror of urs-backend's `computeDailyTotals` — kept so a
 * not-yet-synced entry can show its total immediately, without waiting for
 * a server round-trip. Both sides must be changed together if the formula
 * ever changes.
 */
data class WorkTimeTotals(val dailyTotalHours: Float?, val overUndertimeHours: Float?)

/** [defaultTargetHours] is the daily target of the employment condition valid on the entry's date; the entry's own target wins. */
fun computeTotals(dailyTotalHours: Float?, targetDailyHours: String, defaultTargetHours: String?): WorkTimeTotals {
    dailyTotalHours ?: return WorkTimeTotals(null, null)
    val target = targetDailyHours.toFloatOrNull() ?: defaultTargetHours?.toFloatOrNull()
    return WorkTimeTotals(dailyTotalHours, target?.let { dailyTotalHours - it })
}

fun WorkTimeEntryWithBreaks.computeTotals(conditions: List<EmploymentCondition>): WorkTimeTotals =
    computeTotals(dailyHoursWorked(), entry.targetDailyHours, conditions.conditionOn(entry.date)?.dailyTargetHours)

data class MonthlySummary(
    val actualHours: Float,
    val overUndertimeHours: Float?,
    /** Null whenever [WageRules.withDefaults]-independent inputs (e.g. hourly wage) aren't configured — see [computeWage]. */
    val wageBreakdown: WageBreakdown?,
    /** Null while [year]/[month] (see [computeMonthlySummary]) is the current, still-active month. */
    val percentOfContractSoll: Float?,
)

/**
 * The fixed, built-in set of wage-rule rates a user configures once
 * (Settings → Work Settings → Surcharges & deductions) — mirrors
 * urs-backend's `UserWageRules`. All percentages as plain strings (e.g.
 * `"10.6"`), same convention as every other user-editable numeric setting
 * in this app; a blank/unparseable rate contributes nothing (0), so an
 * unconfigured rule simply doesn't affect the total rather than blocking it.
 */
data class WageRules(
    val vacationPaySurchargePercent: String?,
    val holidaySurchargePercent: String?,
    val thirteenthMonthSurchargePercent: String?,
    val ahvIvEoDeductionPercent: String?,
    val alvDeductionPercent: String?,
    val suvaNbuDeductionPercent: String?,
    val ktgDeductionPercent: String?,
)

// Pre-filled the first time a user's wage rules are loaded (backend value
// blank), so the feature works out of the box and only needs adjusting, not
// filling in from scratch — see GitHub issue #11's worked example. AHV/ALV
// match current official Swiss employee-share rates. The BVG deduction is
// not a rate here — it's a per-month franc amount on the month override
// (see [WorkTimeMonthOverrideEntity]).
val DefaultWageRules = WageRules(
    vacationPaySurchargePercent = "10.6",
    holidaySurchargePercent = "3.8",
    thirteenthMonthSurchargePercent = "8.33",
    ahvIvEoDeductionPercent = "5.3",
    alvDeductionPercent = "1.1",
    suvaNbuDeductionPercent = "1.76",
    ktgDeductionPercent = "1.621",
)

/** Substitutes the built-in default for any field the caller left blank/unset. */
fun WageRules.withDefaults(): WageRules = WageRules(
    vacationPaySurchargePercent = vacationPaySurchargePercent?.takeIf { it.isNotBlank() } ?: DefaultWageRules.vacationPaySurchargePercent,
    holidaySurchargePercent = holidaySurchargePercent?.takeIf { it.isNotBlank() } ?: DefaultWageRules.holidaySurchargePercent,
    thirteenthMonthSurchargePercent = thirteenthMonthSurchargePercent?.takeIf { it.isNotBlank() } ?: DefaultWageRules.thirteenthMonthSurchargePercent,
    ahvIvEoDeductionPercent = ahvIvEoDeductionPercent?.takeIf { it.isNotBlank() } ?: DefaultWageRules.ahvIvEoDeductionPercent,
    alvDeductionPercent = alvDeductionPercent?.takeIf { it.isNotBlank() } ?: DefaultWageRules.alvDeductionPercent,
    suvaNbuDeductionPercent = suvaNbuDeductionPercent?.takeIf { it.isNotBlank() } ?: DefaultWageRules.suvaNbuDeductionPercent,
    ktgDeductionPercent = ktgDeductionPercent?.takeIf { it.isNotBlank() } ?: DefaultWageRules.ktgDeductionPercent,
)

/** One row of [WageBreakdown]'s surcharge/deduction chain — [percent] is null for BVG, the chain's only flat-amount item. */
enum class WageLineItemType { VACATION_PAY, HOLIDAY_PAY, THIRTEENTH_MONTH, AHV_IV_EO, ALV, SUVA_NBU, KTG, BVG }

data class WageLineItem(val type: WageLineItemType, val percent: Float?, val amount: Float)

/** CHF meal allowance owed per calendar day a work-time entry flags via [ch.mcfx.urs.data.local.WorkTimeEntryEntity.mealAllowance]. */
const val MealAllowancePerDay = 18f

/** Hours worked at one hourly wage within the month; a month that spans a wage change has several. */
data class BaseWageLine(val hours: Float, val hourlyWage: Float, val amount: Float)

/** A part of the month worked under one employment condition. */
data class WageSegment(val hours: Float, val hourlyWage: Float, val rules: WageRules)

data class WageBreakdown(
    /** One line per distinct hourly wage, in date order. */
    val baseWageLines: List<BaseWageLine>,
    val baseWage: Float,
    val surcharges: List<WageLineItem>,
    val gross: Float,
    val deductions: List<WageLineItem>,
    /** Sum of the (rounded) [deductions] amounts — the payslip's "Total deductions" line. */
    val totalDeductions: Float,
    val net: Float,
    /** Distinct calendar days in the month with the meal-allowance flag set — see [computeMonthlySummary]'s dedup. */
    val mealAllowanceDays: Int,
    /** Part of [gross] but excluded from every deduction base, so it flows straight through to [net]. */
    val mealAllowanceAmount: Float,
)

private fun applyPercent(base: Float, percent: String?): Float = base * (percent?.toFloatOrNull() ?: 0f) / 100f

private fun Float.roundToNearestFiveRappen(): Float = Math.round(this * 20f) / 20f

/**
 * Chained surcharges (each a % of a running subtotal, order matters), then
 * the meal allowance ([mealAllowanceDays] × [MealAllowancePerDay]) added
 * into [WageBreakdown.gross], then chained deductions (each a % of the gross
 * *before* the meal allowance, plus BVG's fixed amount) — see the worked
 * example in GitHub issue #11 this mirrors. The meal allowance is part of
 * gross but carries no surcharge or deduction, so it passes straight through
 * to [WageBreakdown.net]. [bvgDeduction] is the month's flat BVG franc
 * amount (resolved and carried forward by [computeMonthlySummary]). Every
 * line is rounded to 5 Rappen and the totals are the sum of the rounded
 * lines, as on the official payslip.
 *
 * Each [WageSegment] is calculated with its own wage and rates and the
 * lines of the same type are summed (#137). A line's percent is shown only
 * when it is the same in every segment.
 */
fun computeWage(segments: List<WageSegment>, mealAllowanceDays: Int = 0, bvgDeduction: Float = 0f): WageBreakdown {
    fun line(type: WageLineItemType, percent: String?, base: Float) =
        WageLineItem(type, percent?.toFloatOrNull() ?: 0f, applyPercent(base, percent).roundToNearestFiveRappen())

    class SegmentResult(val base: Float, val surcharges: List<WageLineItem>, val grossBeforeMealAllowance: Float, val deductions: List<WageLineItem>)

    val results = segments.map { segment ->
        val rules = segment.rules
        val base = segment.hours * segment.hourlyWage
        val vacationPay = line(WageLineItemType.VACATION_PAY, rules.vacationPaySurchargePercent, base)
        val holidayPay = line(WageLineItemType.HOLIDAY_PAY, rules.holidaySurchargePercent, base)
        val beforeThirteenthMonth = base + vacationPay.amount + holidayPay.amount
        val thirteenthMonth = line(WageLineItemType.THIRTEENTH_MONTH, rules.thirteenthMonthSurchargePercent, beforeThirteenthMonth)
        val grossBeforeMealAllowance = beforeThirteenthMonth + thirteenthMonth.amount
        SegmentResult(
            base = base,
            surcharges = listOf(vacationPay, holidayPay, thirteenthMonth),
            grossBeforeMealAllowance = grossBeforeMealAllowance,
            deductions = listOf(
                line(WageLineItemType.AHV_IV_EO, rules.ahvIvEoDeductionPercent, grossBeforeMealAllowance),
                line(WageLineItemType.ALV, rules.alvDeductionPercent, grossBeforeMealAllowance),
                line(WageLineItemType.SUVA_NBU, rules.suvaNbuDeductionPercent, grossBeforeMealAllowance),
                line(WageLineItemType.KTG, rules.ktgDeductionPercent, grossBeforeMealAllowance),
            ),
        )
    }

    fun merge(type: WageLineItemType, items: List<WageLineItem>): WageLineItem {
        val ofType = items.filter { it.type == type }
        val percent = ofType.map { it.percent }.distinct().singleOrNull()
        return WageLineItem(type, percent, ofType.sumOf { it.amount.toDouble() }.toFloat())
    }

    val allSurcharges = results.flatMap { it.surcharges }
    val allDeductions = results.flatMap { it.deductions }
    val surcharges = listOf(WageLineItemType.VACATION_PAY, WageLineItemType.HOLIDAY_PAY, WageLineItemType.THIRTEENTH_MONTH)
        .map { merge(it, allSurcharges) }

    val baseWage = results.sumOf { it.base.toDouble() }.toFloat()
    val grossBeforeMealAllowance = results.sumOf { it.grossBeforeMealAllowance.toDouble() }.toFloat()
    val mealAllowanceAmount = mealAllowanceDays * MealAllowancePerDay
    val gross = grossBeforeMealAllowance + mealAllowanceAmount

    val bvg = WageLineItem(WageLineItemType.BVG, percent = null, amount = bvgDeduction.roundToNearestFiveRappen())
    // Order matches the official payslip: AHV/IV/EO, ALV, SUVA/NBU, BVG, KTG.
    val deductions = listOf(
        merge(WageLineItemType.AHV_IV_EO, allDeductions),
        merge(WageLineItemType.ALV, allDeductions),
        merge(WageLineItemType.SUVA_NBU, allDeductions),
        bvg,
        merge(WageLineItemType.KTG, allDeductions),
    )
    val totalDeductions = deductions.sumOf { it.amount.toDouble() }.toFloat()
    val net = (gross - totalDeductions).roundToNearestFiveRappen()

    // Grouped by wage, not by segment: a change of rates alone adds no base wage line.
    val baseWageLines = segments.groupBy { it.hourlyWage }.map { (wage, group) ->
        val hours = group.sumOf { it.hours.toDouble() }.toFloat()
        BaseWageLine(hours = hours, hourlyWage = wage, amount = hours * wage)
    }

    return WageBreakdown(
        baseWageLines = baseWageLines,
        baseWage = baseWage,
        surcharges = surcharges,
        gross = gross,
        deductions = deductions,
        totalDeductions = totalDeductions,
        net = net,
        mealAllowanceDays = mealAllowanceDays,
        mealAllowanceAmount = mealAllowanceAmount,
    )
}

/**
 * Aggregates a calendar month's entries into two deliberately independent
 * measures, each day counted with the [EmploymentCondition] valid on its
 * date (#137):
 *
 * - **Plus/Minus** (`overUndertimeHours`) is self-referential: its Soll is
 *   the sum of the daily targets of the days worked. With a manual
 *   [overrideDaysWorked], the Soll is that number of days times the average
 *   daily target of the month's entries (the target valid at the end of the
 *   month when there are no entries). Answers "on the days I logged, did I
 *   hit my daily target?" — always meaningful, including for the currently
 *   active month, since it never expects hours for days that haven't
 *   happened yet (no "always behind mid-month" distortion).
 * - **percentOfContractSoll** answers a different question — "of my full
 *   month's contractual hour obligation, what fraction did I actually
 *   work?" — summing `employmentPercent/100 * dailyTarget` over every
 *   weekday of the month, entirely independent of daysWorked/the override.
 *   Only meaningful once a month has fully ended (its weekday count is
 *   otherwise the full month's, so it would always read as "behind" for
 *   the active month purely because the month isn't over yet) — callers
 *   pass [isCurrentMonth] and get `null` back for the active month.
 *
 * The wage is calculated per [WageSegment]: the month's entries grouped by
 * the condition valid on their date.
 */
fun computeMonthlySummary(
    entries: List<WorkTimeEntryWithBreaks>,
    year: Int,
    month: Int,
    /** Sorted by [EmploymentCondition.validFrom] ascending. */
    conditions: List<EmploymentCondition>,
    overrideDaysWorked: String?,
    /** The month's BVG franc amount, already resolved by the caller from the carried-forward month overrides. */
    bvgAmountForMonth: String?,
    isCurrentMonth: Boolean,
): MonthlySummary {
    val yearMonth = YearMonth.of(year, month)
    val monthPrefix = "%04d-%02d".format(year, month)
    val monthEntries = entries.filter { it.entry.date.startsWith(monthPrefix) }
    val actualHours = monthEntries.sumOf { (it.dailyHoursWorked() ?: 0f).toDouble() }.toFloat()

    fun targetOn(date: String) = conditions.conditionOn(date)?.dailyTargetHours?.toFloatOrNull()

    val entryTargets = monthEntries.map { targetOn(it.entry.date) }
    val entriesTargetSum = if (entryTargets.any { it == null }) null else entryTargets.sumOf { it!!.toDouble() }.toFloat()
    val override = overrideDaysWorked?.toFloatOrNull()
    val plusMinusSoll = when {
        override != null && monthEntries.isNotEmpty() -> entriesTargetSum?.let { override * it / monthEntries.size }
        override != null -> targetOn(yearMonth.atEndOfMonth().toString())?.let { override * it }
        monthEntries.isNotEmpty() -> entriesTargetSum
        else -> targetOn(yearMonth.atEndOfMonth().toString())?.let { 0f }
    }

    val percentOfContractSoll = if (isCurrentMonth) {
        null
    } else {
        val dailySoll = (1..yearMonth.lengthOfMonth())
            .map { yearMonth.atDay(it) }
            .filter { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }
            .map { day ->
                val condition = conditions.conditionOn(day.toString())
                val percent = condition?.employmentPercent?.toFloatOrNull()
                val target = condition?.dailyTargetHours?.toFloatOrNull()
                if (percent != null && target != null) percent / 100f * target else null
            }
        val contractSollHours = if (dailySoll.isEmpty() || dailySoll.any { it == null }) null else dailySoll.sumOf { it!!.toDouble() }.toFloat()
        contractSollHours?.takeIf { it != 0f }?.let { actualHours / it * 100f }
    }

    // Capped at one flagged day per calendar date, not per entry — a split
    // shift logged as two entries the same day must not double the
    // allowance (GitHub issue #24).
    val mealAllowanceDays = monthEntries.filter { it.entry.mealAllowance }.map { it.entry.date }.distinct().size
    val wage = wageSegments(monthEntries, conditions, monthStart = yearMonth.atDay(1).toString())?.let {
        computeWage(it, mealAllowanceDays, bvgAmountForMonth?.toFloatOrNull() ?: 0f)
    }

    return MonthlySummary(
        actualHours = actualHours,
        overUndertimeHours = plusMinusSoll?.let { actualHours - it },
        wageBreakdown = wage,
        percentOfContractSoll = percentOfContractSoll,
    )
}

/**
 * The month's entries grouped by the condition valid on their date, in
 * date order. Null (no wage shown) when there is no condition at all or a
 * condition used by an entry has no hourly wage. A month without entries
 * gives one zero-hour segment with the condition valid at its start.
 */
private fun wageSegments(
    monthEntries: List<WorkTimeEntryWithBreaks>,
    conditions: List<EmploymentCondition>,
    monthStart: String,
): List<WageSegment>? {
    if (conditions.isEmpty()) return null
    val byCondition = monthEntries
        .sortedBy { it.entry.date }
        .groupBy { conditions.conditionOn(it.entry.date)!! }
    if (byCondition.isEmpty()) {
        val condition = conditions.conditionOn(monthStart)!!
        val wage = condition.hourlyWage.toFloatOrNull() ?: return null
        return listOf(WageSegment(0f, wage, condition.wageRules))
    }
    return byCondition.map { (condition, group) ->
        val wage = condition.hourlyWage.toFloatOrNull() ?: return null
        WageSegment(group.sumOf { (it.dailyHoursWorked() ?: 0f).toDouble() }.toFloat(), wage, condition.wageRules)
    }
}
