package ch.mcfx.urs.assets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.data.AssetCategory
import ch.mcfx.urs.data.local.AssetCommentEntity
import ch.mcfx.urs.data.local.AssetItemEntity
import ch.mcfx.urs.data.local.AssetSetEntity
import ch.mcfx.urs.data.local.publicId
import ch.mcfx.urs.data.toRaw
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsDateField
import ch.mcfx.urs.ui.components.UrsDropdownField
import ch.mcfx.urs.ui.components.UrsIconButton
import ch.mcfx.urs.ui.components.UrsPill
import ch.mcfx.urs.ui.components.UrsProgressIndicator
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.ursFormScrollPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Spacing

private val FormErrorColor = Color(0xFFD64545)

@Composable
fun AssetAddScreen(
    onDone: () -> Unit,
    /** Null creates a new item; set edits that existing row. */
    itemId: Long? = null,
    /** Pre-selects this set (publicId) for a new item. */
    setId: String? = null,
    /** Copies the fields of this item into a new one. */
    fromItemId: Long? = null,
    viewModel: AssetsViewModel = viewModel(factory = AssetsViewModel.Factory),
) {
    val form by viewModel.formState.collectAsStateWithLifecycle()
    val ready by viewModel.formReady.collectAsStateWithLifecycle()
    val done by viewModel.formDone.collectAsStateWithLifecycle()
    val sets by viewModel.sets.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val newComment by viewModel.newComment.collectAsStateWithLifecycle()
    val brandSuggestions by viewModel.brandSuggestions.collectAsStateWithLifecycle()
    val dealerSuggestions by viewModel.dealerSuggestions.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { if (itemId != null) viewModel.openEdit(itemId) else viewModel.openNew(setId, fromItemId) }
    LaunchedEffect(done) { if (done) onDone() }

    Box(modifier = Modifier.fillMaxSize()) {
        if (ready) {
            ItemForm(
                form = form,
                sets = sets,
                comments = comments,
                newComment = newComment,
                brandSuggestions = brandSuggestions,
                dealerSuggestions = dealerSuggestions,
                viewModel = viewModel,
            )
        } else {
            UrsProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun ItemForm(
    form: AssetItemFormState,
    sets: List<AssetSetEntity>,
    comments: List<AssetCommentEntity>,
    newComment: NewCommentInput,
    brandSuggestions: List<String>,
    dealerSuggestions: List<String>,
    viewModel: AssetsViewModel,
) {
    val focusManager = LocalFocusManager.current
    val next = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) })
    val nextOptions = KeyboardOptions(imeAction = ImeAction.Next)

    Column(
        modifier = Modifier.ursFormScrollPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsTextField(
            value = form.brand,
            onValueChange = viewModel::setBrand,
            label = stringResource(R.string.assets_brand),
            keyboardOptions = nextOptions,
            keyboardActions = next,
            modifier = Modifier.fillMaxWidth(),
        )
        SuggestionRow(brandSuggestions, viewModel::setBrand)
        UrsTextField(
            value = form.model,
            onValueChange = viewModel::setModel,
            label = stringResource(R.string.assets_model),
            keyboardOptions = nextOptions,
            keyboardActions = next,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsTextField(
            value = form.description,
            onValueChange = viewModel::setDescription,
            label = stringResource(R.string.assets_description),
            keyboardOptions = nextOptions,
            keyboardActions = next,
            modifier = Modifier.fillMaxWidth(),
        )
        if (form.model.isBlank() && form.description.isBlank()) {
            UrsText(stringResource(R.string.assets_model_or_description_hint), style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsTextField(
                value = form.price,
                onValueChange = viewModel::setPrice,
                label = stringResource(R.string.assets_price),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                keyboardActions = next,
                modifier = Modifier.weight(1f),
            )
            UrsDateField(
                value = form.purchaseDate,
                onValueChange = viewModel::setPurchaseDate,
                label = stringResource(R.string.assets_purchase_date),
                modifier = Modifier.weight(1f),
            )
        }
        UrsTextField(
            value = form.dealer,
            onValueChange = viewModel::setDealer,
            label = stringResource(R.string.assets_dealer),
            keyboardOptions = nextOptions,
            keyboardActions = next,
            modifier = Modifier.fillMaxWidth(),
        )
        SuggestionRow(dealerSuggestions, viewModel::setDealer)
        UrsDropdownField(
            label = stringResource(R.string.assets_category),
            options = AssetCategory.entries,
            selectedLabel = form.category?.toRaw(),
            optionLabel = { it.toRaw() },
            onSelect = viewModel::setCategory,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsTextField(
            value = form.location,
            onValueChange = viewModel::setLocation,
            label = stringResource(R.string.assets_location),
            keyboardOptions = nextOptions,
            keyboardActions = next,
            modifier = Modifier.fillMaxWidth(),
        )
        SetPicker(form = form, sets = sets, viewModel = viewModel)
        if (form.isEditing) {
            val statusLabels = assetStatusLabels()
            UrsDropdownField(
                label = stringResource(R.string.assets_status),
                options = AssetItemEntity.STATUSES,
                selectedLabel = statusLabels.getValue(form.status),
                optionLabel = { statusLabels.getValue(it) },
                onSelect = viewModel::setStatus,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        TagsEditor(form = form, viewModel = viewModel)

        if (form.isEditing) {
            AssetCommentsEditor(
                comments = comments,
                newComment = newComment,
                onTextChange = viewModel::setNewCommentText,
                onDateChange = viewModel::setNewCommentDate,
                onAdd = viewModel::addComment,
                onDelete = viewModel::deleteComment,
            )
        }

        if (form.submitFailed) {
            UrsText(stringResource(R.string.error_save), color = FormErrorColor, style = UrsTheme.typography.body)
        }

        UrsButton(
            text = stringResource(if (form.submitting) R.string.saving else R.string.save),
            onClick = viewModel::submit,
            enabled = form.isValid && !form.submitting,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SetPicker(form: AssetItemFormState, sets: List<AssetSetEntity>, viewModel: AssetsViewModel) {
    val noneLabel = stringResource(R.string.assets_set_none)
    val newLabel = stringResource(R.string.assets_set_new)
    val names = sets.associate { it.publicId to it.name }
    val options: List<SetChoice> = listOf(SetChoice.None) + sets.map { SetChoice.Existing(it.publicId) } + SetChoice.New
    val label: (SetChoice) -> String = { choice ->
        when (choice) {
            SetChoice.None -> noneLabel
            SetChoice.New -> newLabel
            is SetChoice.Existing -> names[choice.setId] ?: noneLabel
        }
    }
    UrsDropdownField(
        label = stringResource(R.string.assets_set),
        options = options,
        selectedLabel = label(form.setChoice),
        optionLabel = label,
        onSelect = viewModel::setSetChoice,
        modifier = Modifier.fillMaxWidth(),
    )
    if (form.setChoice == SetChoice.New) {
        UrsTextField(
            value = form.newSetName,
            onValueChange = viewModel::setNewSetName,
            label = stringResource(R.string.assets_set_new_name),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsEditor(form: AssetItemFormState, viewModel: AssetsViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (form.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                form.tags.forEach { tag ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UrsPill(text = tag)
                        UrsIconButton(
                            onClick = { viewModel.removeTag(tag) },
                            contentDescription = stringResource(R.string.assets_remove_tag, tag),
                            imageVector = Icons.Filled.Close,
                        )
                    }
                }
            }
        }
        UrsTextField(
            value = form.tagInput,
            onValueChange = viewModel::setTagInput,
            label = stringResource(R.string.assets_field_tags),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { viewModel.addTag(form.tagInput) }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
