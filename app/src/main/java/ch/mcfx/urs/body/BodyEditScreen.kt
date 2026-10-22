package ch.mcfx.urs.body

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.ui.components.UrsBottomSheet
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsDateField
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.UrsTimeField
import ch.mcfx.urs.ui.components.ursFormScrollPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing

private val FormErrorColor = Color(0xFFD64545)

/**
 * Add or edit one body measurement. A photo of the scale display fills the
 * fields (see [ScaleDisplayReader]); the photo stays next to them for checking
 * and is deleted from the cache when the form is saved or left.
 */
@Composable
fun BodyEditScreen(
    onDone: () -> Unit,
    /** Null adds a new reading; set edits that existing row. */
    measurementId: Long? = null,
    viewModel: BodyEditViewModel = viewModel(factory = BodyEditViewModel.Factory),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val scan by viewModel.scan.collectAsStateWithLifecycle()
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }

    LaunchedEffect(measurementId) { viewModel.load(measurementId) }
    LaunchedEffect(saved) { if (saved) onDone() }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) viewModel.onPhotoTaken() else viewModel.discardPhoto()
    }
    fun launchCamera() {
        val file = viewModel.newPhotoFile()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingUri = uri
        takePicture.launch(uri)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else permissionDenied = true
    }
    fun scan() {
        permissionDenied = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val colors = UrsTheme.colors
    val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    Column(modifier = Modifier.ursFormScrollPadding(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        UrsOutlinedButton(
            text = stringResource(R.string.body_scan),
            onClick = ::scan,
            modifier = Modifier.fillMaxWidth(),
        )
        if (permissionDenied) {
            UrsText(stringResource(R.string.body_camera_permission_denied), style = UrsTheme.typography.caption, color = FormErrorColor)
        }
        when (val s = scan) {
            ScanState.Reading -> UrsText(stringResource(R.string.body_scan_reading), style = UrsTheme.typography.caption, color = colors.onSurfaceMuted)
            ScanState.NotFound -> UrsText(stringResource(R.string.body_scan_not_found), style = UrsTheme.typography.caption, color = FormErrorColor)
            is ScanState.Done -> UrsText(
                stringResource(R.string.body_scan_done, s.valuesRead),
                style = UrsTheme.typography.caption,
                color = colors.onSurfaceMuted,
            )
            ScanState.Idle -> Unit
        }
        photo?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(Radius.row)),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsDateField(value = form.date, onValueChange = viewModel::setDate, label = stringResource(R.string.body_date), modifier = Modifier.weight(1f))
            UrsTimeField(value = form.time, onValueChange = viewModel::setTime, label = stringResource(R.string.body_time), modifier = Modifier.weight(1f))
        }
        UrsTextField(form.weight, viewModel::setWeight, stringResource(R.string.body_weight), Modifier.fillMaxWidth(), keyboardOptions = numberKeyboard)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsTextField(form.fat, viewModel::setFat, stringResource(R.string.body_fat), Modifier.weight(1f), keyboardOptions = numberKeyboard)
            UrsTextField(form.muscle, viewModel::setMuscle, stringResource(R.string.body_muscle), Modifier.weight(1f), keyboardOptions = numberKeyboard)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsTextField(form.water, viewModel::setWater, stringResource(R.string.body_water), Modifier.weight(1f), keyboardOptions = numberKeyboard)
            UrsTextField(form.bone, viewModel::setBone, stringResource(R.string.body_bone), Modifier.weight(1f), keyboardOptions = numberKeyboard)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsTextField(form.bmi, viewModel::setBmi, stringResource(R.string.body_bmi), Modifier.weight(1f), keyboardOptions = numberKeyboard)
            UrsTextField(form.pulse, viewModel::setPulse, stringResource(R.string.body_pulse), Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }

        viewModel.hints(form).forEach { hint ->
            UrsText(
                stringResource(if (hint == BodyHint.SHARES_DONT_ADD_UP) R.string.body_hint_shares else R.string.body_hint_height),
                style = UrsTheme.typography.caption,
                color = colors.onSurfaceMuted,
            )
        }
        if (form.missingValues) {
            UrsText(stringResource(R.string.body_missing_values), style = UrsTheme.typography.caption, color = FormErrorColor)
        }

        UrsButton(
            text = stringResource(R.string.body_save),
            onClick = viewModel::save,
            enabled = !form.submitting && form.loaded,
            modifier = Modifier.fillMaxWidth(),
        )
        if (measurementId != null) {
            UrsOutlinedButton(
                text = stringResource(R.string.body_delete),
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmDelete) {
        UrsBottomSheet(onDismissRequest = { confirmDelete = false }) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                UrsText(stringResource(R.string.body_delete_confirm_title), style = UrsTheme.typography.cardTitle)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    UrsOutlinedButton(text = stringResource(R.string.cancel), onClick = { confirmDelete = false }, modifier = Modifier.weight(1f))
                    UrsButton(text = stringResource(R.string.body_delete), onClick = viewModel::delete, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
