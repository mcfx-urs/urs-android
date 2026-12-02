package ch.mcfx.urs.imagegen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsDropdownField
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.ursFormScrollPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Spacing

@Composable
fun ImageGenSettingsScreen(
    viewModel: ImageGenSettingsViewModel = viewModel(factory = ImageGenSettingsViewModel.Factory),
) {
    val colors = UrsTheme.colors
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val keyInput by viewModel.keyInput.collectAsStateWithLifecycle()
    val defaults by viewModel.defaults.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val modelsFailed by viewModel.modelsFailed.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize().ursFormScrollPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsText(stringResource(R.string.image_gen_settings_key_title), style = UrsTheme.typography.cardTitle)
        UrsText(
            stringResource(R.string.image_gen_settings_key_description),
            style = UrsTheme.typography.caption,
            color = colors.onSurfaceMuted,
        )
        if (hasApiKey) {
            UrsText(
                stringResource(R.string.image_gen_settings_key_stored),
                style = UrsTheme.typography.body,
                color = colors.onSurface,
            )
        }
        UrsTextField(
            value = keyInput,
            onValueChange = viewModel::setKeyInput,
            label = stringResource(
                if (hasApiKey) R.string.image_gen_settings_key_replace_label else R.string.image_gen_settings_key_label,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        UrsButton(
            text = stringResource(R.string.image_gen_settings_key_save),
            onClick = viewModel::saveKey,
            enabled = keyInput.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (hasApiKey) {
            UrsOutlinedButton(
                text = stringResource(R.string.image_gen_settings_key_remove),
                onClick = viewModel::removeKey,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        UrsText(stringResource(R.string.image_gen_settings_defaults_title), style = UrsTheme.typography.cardTitle)
        UrsDropdownField(
            label = stringResource(R.string.image_generator_model_label),
            options = modelOptions(models, defaults.model),
            selectedLabel = defaults.model,
            optionLabel = { it },
            onSelect = viewModel::setModel,
            modifier = Modifier.fillMaxWidth(),
        )
        if (modelsFailed) {
            UrsText(
                stringResource(R.string.image_generator_models_failed),
                style = UrsTheme.typography.caption,
                color = colors.onSurfaceMuted,
            )
        }
        UrsDropdownField(
            label = stringResource(R.string.image_generator_size_label),
            options = IMAGE_SIZE_OPTIONS,
            selectedLabel = defaults.size,
            optionLabel = { it },
            onSelect = viewModel::setSize,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsDropdownField(
            label = stringResource(R.string.image_generator_quality_label),
            options = IMAGE_QUALITY_OPTIONS,
            selectedLabel = qualityLabel(defaults.quality),
            optionLabel = ::qualityLabel,
            onSelect = viewModel::setQuality,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsDropdownField(
            label = stringResource(R.string.image_generator_background_label),
            options = IMAGE_BACKGROUND_OPTIONS,
            selectedLabel = defaults.background,
            optionLabel = { it },
            onSelect = viewModel::setBackground,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
