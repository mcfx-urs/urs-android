package ch.mcfx.urs.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.data.EmploymentCondition
import ch.mcfx.urs.data.WageRules
import ch.mcfx.urs.ui.components.UrsBottomSheet
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsCard
import ch.mcfx.urs.ui.components.UrsDateField
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.ursFormScrollPadding
import ch.mcfx.urs.ui.components.ursScreenContentPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing

// No "error" role in the design system's palette yet — same local-constant
// pattern already used in the other screens.
private val FormErrorColor = Color(0xFFD64545)

/**
 * Settings → Account → Employment conditions (#137): the history as a list
 * (valid from → values), newest first. "Add change" starts from the latest
 * row; tapping a row edits it. The form replaces the list on the same
 * screen, Back returns to the list.
 */
@Composable
fun EmploymentConditionsScreen(
    viewModel: EmploymentConditionsViewModel = viewModel(factory = EmploymentConditionsViewModel.Factory),
) {
    val conditions by viewModel.conditions.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()

    val currentEditor = editor
    if (currentEditor == null) {
        ConditionList(conditions = conditions, onAdd = viewModel::openNew, onEdit = viewModel::openEdit)
        return
    }

    BackHandler(onBack = viewModel::closeEditor)
    ConditionForm(editor = currentEditor, viewModel = viewModel)

    if (currentEditor.confirmingDelete) {
        UrsBottomSheet(onDismissRequest = viewModel::cancelDelete) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                UrsText(stringResource(R.string.employment_conditions_delete_confirm_title), style = UrsTheme.typography.cardTitle)
                UrsText(
                    stringResource(R.string.employment_conditions_delete_confirm_body),
                    style = UrsTheme.typography.body,
                    color = UrsTheme.colors.onSurfaceMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    UrsOutlinedButton(
                        text = stringResource(R.string.cancel),
                        onClick = viewModel::cancelDelete,
                        modifier = Modifier.weight(1f),
                    )
                    UrsButton(
                        text = stringResource(R.string.worktime_delete),
                        onClick = viewModel::confirmDelete,
                        enabled = !currentEditor.saving,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConditionList(conditions: List<EmploymentCondition>, onAdd: () -> Unit, onEdit: (EmploymentCondition) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ursScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.padding(bottom = Spacing.s)) {
                UrsText(
                    stringResource(R.string.employment_conditions_description),
                    style = UrsTheme.typography.body,
                    color = UrsTheme.colors.onSurfaceMuted,
                )
                UrsButton(
                    text = stringResource(R.string.employment_conditions_add),
                    onClick = onAdd,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (conditions.isEmpty()) {
            item {
                UrsText(stringResource(R.string.employment_conditions_empty), color = UrsTheme.colors.onSurfaceMuted)
            }
        }
        items(conditions.asReversed(), key = { it.id }) { condition ->
            UrsCard(
                radius = Radius.row,
                modifier = Modifier.fillMaxWidth().clickable { onEdit(condition) },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    UrsText(
                        stringResource(R.string.employment_conditions_row_title, condition.validFrom),
                        style = UrsTheme.typography.cardTitle,
                    )
                    UrsText(
                        stringResource(
                            R.string.employment_conditions_row_summary,
                            condition.hourlyWage.ifBlank { "–" },
                            condition.employmentPercent.ifBlank { "–" },
                            condition.dailyTargetHours.ifBlank { "–" },
                        ),
                        style = UrsTheme.typography.body,
                        color = UrsTheme.colors.onSurfaceMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConditionForm(editor: EmploymentConditionEditorState, viewModel: EmploymentConditionsViewModel) {
    val decimalKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    @Composable
    fun NumberField(value: String?, label: String, onChange: (String) -> Unit, supportingText: String? = null) {
        UrsTextField(
            value = value.orEmpty(),
            onValueChange = onChange,
            label = label,
            supportingText = supportingText,
            keyboardOptions = decimalKeyboard,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    fun updateRules(transform: WageRules.() -> WageRules) = viewModel.update { it.copy(wageRules = it.wageRules.transform()) }

    Column(
        modifier = Modifier.fillMaxSize().ursFormScrollPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsDateField(
            value = editor.validFrom,
            onValueChange = { value -> viewModel.update { it.copy(validFrom = value) } },
            label = stringResource(R.string.employment_conditions_valid_from),
            modifier = Modifier.fillMaxWidth(),
        )
        NumberField(editor.hourlyWage, stringResource(R.string.worktime_settings_hourly_wage_label), { value ->
            viewModel.update { it.copy(hourlyWage = value) }
        })
        NumberField(
            editor.employmentPercent,
            stringResource(R.string.worktime_settings_employment_percent_label),
            { value -> viewModel.update { it.copy(employmentPercent = value) } },
            supportingText = stringResource(R.string.worktime_settings_employment_percent_hint),
        )
        NumberField(editor.dailyTargetHours, stringResource(R.string.worktime_settings_target_hours_label), { value ->
            viewModel.update { it.copy(dailyTargetHours = value) }
        })

        UrsText(stringResource(R.string.worktime_wage_rules_title), style = UrsTheme.typography.cardTitle)
        NumberField(editor.wageRules.vacationPaySurchargePercent, stringResource(R.string.worktime_wage_rules_vacation_pay_label), { value ->
            updateRules { copy(vacationPaySurchargePercent = value) }
        })
        NumberField(editor.wageRules.holidaySurchargePercent, stringResource(R.string.worktime_wage_rules_holiday_label), { value ->
            updateRules { copy(holidaySurchargePercent = value) }
        })
        NumberField(editor.wageRules.thirteenthMonthSurchargePercent, stringResource(R.string.worktime_wage_rules_thirteenth_month_label), { value ->
            updateRules { copy(thirteenthMonthSurchargePercent = value) }
        })
        NumberField(editor.wageRules.ahvIvEoDeductionPercent, stringResource(R.string.worktime_wage_rules_ahv_iv_eo_label), { value ->
            updateRules { copy(ahvIvEoDeductionPercent = value) }
        })
        NumberField(editor.wageRules.alvDeductionPercent, stringResource(R.string.worktime_wage_rules_alv_label), { value ->
            updateRules { copy(alvDeductionPercent = value) }
        })
        NumberField(editor.wageRules.suvaNbuDeductionPercent, stringResource(R.string.worktime_wage_rules_suva_nbu_label), { value ->
            updateRules { copy(suvaNbuDeductionPercent = value) }
        })
        NumberField(editor.wageRules.ktgDeductionPercent, stringResource(R.string.worktime_wage_rules_ktg_label), { value ->
            updateRules { copy(ktgDeductionPercent = value) }
        })

        val errorText = when {
            editor.error == EmploymentConditionError.DUPLICATE_DATE -> stringResource(R.string.employment_conditions_error_duplicate)
            editor.error == EmploymentConditionError.FAILED -> stringResource(R.string.error_save)
            !editor.isValid -> stringResource(R.string.employment_conditions_error_invalid)
            else -> null
        }
        errorText?.let { UrsText(it, color = FormErrorColor, style = UrsTheme.typography.body) }

        UrsButton(
            text = stringResource(if (editor.saving) R.string.saving else R.string.save),
            onClick = viewModel::save,
            enabled = editor.isValid && !editor.saving,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsOutlinedButton(
            text = stringResource(R.string.cancel),
            onClick = viewModel::closeEditor,
            enabled = !editor.saving,
            modifier = Modifier.fillMaxWidth(),
        )
        if (editor.id != null) {
            UrsOutlinedButton(
                text = stringResource(R.string.worktime_delete),
                onClick = viewModel::requestDelete,
                enabled = !editor.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
