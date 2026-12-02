package ch.mcfx.urs.imagegen

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsDropdownField
import ch.mcfx.urs.ui.components.UrsIconButton
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsProgressIndicator
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.ursFormScrollPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.util.Locale

private val FormErrorColor = Color(0xFFD64545)
private val ReferenceThumbSize = 88.dp

@Composable
fun ImageGeneratorScreen(
    onOpenSettings: () -> Unit,
    viewModel: ImageGeneratorViewModel = viewModel(factory = ImageGeneratorViewModel.Factory),
) {
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    if (!hasApiKey) {
        Column(
            modifier = Modifier.fillMaxSize().ursFormScrollPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            UrsText(stringResource(R.string.image_generator_title), style = UrsTheme.typography.screenTitle)
            UrsText(
                stringResource(R.string.image_generator_no_key),
                style = UrsTheme.typography.body,
                color = UrsTheme.colors.onSurfaceMuted,
            )
            UrsButton(
                text = stringResource(R.string.image_generator_open_settings),
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }

    ImageGeneratorForm(viewModel)
}

@Composable
private fun ImageGeneratorForm(viewModel: ImageGeneratorViewModel) {
    val context = LocalContext.current
    val colors = UrsTheme.colors

    val form by viewModel.form.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val modelsFailed by viewModel.modelsFailed.collectAsStateWithLifecycle()
    val references by viewModel.references.collectAsStateWithLifecycle()
    val generating by viewModel.generating.collectAsStateWithLifecycle()
    val generateError by viewModel.generateError.collectAsStateWithLifecycle()
    val resultPng by viewModel.resultPng.collectAsStateWithLifecycle()
    val savedUri by viewModel.savedUri.collectAsStateWithLifecycle()
    val resultCostUsd by viewModel.resultCostUsd.collectAsStateWithLifecycle()
    val imageLoader = (context.applicationContext as UrsApplication).container.imageLoader

    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var cameraPermissionDenied by remember { mutableStateOf(false) }

    val pickImages = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_REFERENCE_IMAGES),
    ) { uris -> if (uris.isNotEmpty()) viewModel.addReferences(uris) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = pendingPhotoUri
        pendingPhotoUri = null
        if (taken && uri != null) viewModel.onPhotoTaken(uri) else viewModel.discardPhoto()
    }
    fun launchCamera() {
        val file = viewModel.newPhotoFile()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingPhotoUri = uri
        takePicture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else cameraPermissionDenied = true
    }
    fun takePhoto() {
        cameraPermissionDenied = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().ursFormScrollPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsText(stringResource(R.string.image_generator_title), style = UrsTheme.typography.screenTitle)
        UrsText(
            stringResource(R.string.image_generator_description),
            style = UrsTheme.typography.caption,
            color = colors.onSurfaceMuted,
        )

        UrsTextField(
            value = form.prompt,
            onValueChange = viewModel::setPrompt,
            label = stringResource(R.string.image_generator_prompt_label),
            singleLine = false,
            minLines = 5,
            modifier = Modifier.fillMaxWidth(),
        )

        UrsText(
            stringResource(R.string.image_generator_references_label),
            style = UrsTheme.typography.caption,
            color = colors.onSurfaceMuted,
        )
        if (references.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                items(references, key = { it.id }) { reference ->
                    Box(modifier = Modifier.size(ReferenceThumbSize)) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(reference.jpeg).build(),
                            imageLoader = imageLoader,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(Radius.row)),
                        )
                        UrsIconButton(
                            onClick = { viewModel.removeReference(reference.id) },
                            contentDescription = stringResource(R.string.image_generator_reference_remove),
                            imageVector = Icons.Filled.Close,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.xs)
                                .clip(CircleShape)
                                .background(colors.surface.copy(alpha = 0.8f)),
                        )
                    }
                }
            }
        }
        val canAddReference = references.size < MAX_REFERENCE_IMAGES && !generating
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.fillMaxWidth()) {
            UrsOutlinedButton(
                text = stringResource(R.string.image_generator_reference_gallery),
                onClick = {
                    pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = canAddReference,
                modifier = Modifier.weight(1f),
            )
            UrsOutlinedButton(
                text = stringResource(R.string.image_generator_reference_camera),
                onClick = ::takePhoto,
                enabled = canAddReference,
                modifier = Modifier.weight(1f),
            )
        }
        if (cameraPermissionDenied) {
            UrsText(
                stringResource(R.string.image_generator_camera_permission_denied),
                style = UrsTheme.typography.caption,
                color = FormErrorColor,
            )
        }

        UrsDropdownField(
            label = stringResource(R.string.image_generator_model_label),
            options = modelOptions(models, form.model),
            selectedLabel = form.model,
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
            selectedLabel = form.size,
            optionLabel = { it },
            onSelect = viewModel::setSize,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsDropdownField(
            label = stringResource(R.string.image_generator_quality_label),
            options = IMAGE_QUALITY_OPTIONS,
            selectedLabel = qualityLabel(form.quality),
            optionLabel = ::qualityLabel,
            onSelect = viewModel::setQuality,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsDropdownField(
            label = stringResource(R.string.image_generator_background_label),
            options = IMAGE_BACKGROUND_OPTIONS,
            selectedLabel = form.background,
            optionLabel = { it },
            onSelect = viewModel::setBackground,
            modifier = Modifier.fillMaxWidth(),
        )

        UrsButton(
            text = stringResource(if (generating) R.string.image_generator_generating else R.string.image_generator_generate),
            onClick = viewModel::generate,
            enabled = form.prompt.isNotBlank() && !generating,
            modifier = Modifier.fillMaxWidth(),
        )

        if (generating) {
            UrsProgressIndicator(Modifier.padding(top = Spacing.s))
        }

        generateError?.let { error ->
            UrsText(
                when (error) {
                    GenerateError.KeyRejected -> stringResource(R.string.image_generator_key_rejected)
                    is GenerateError.Api -> stringResource(R.string.image_generator_failed_with, error.message)
                    GenerateError.Unknown -> stringResource(R.string.image_generator_failed)
                },
                color = FormErrorColor,
                style = UrsTheme.typography.body,
            )
        }

        resultPng?.let { png ->
            AsyncImage(
                model = ImageRequest.Builder(context).data(png).build(),
                imageLoader = imageLoader,
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.row)),
            )

            resultCostUsd?.let { cost ->
                UrsText(
                    stringResource(R.string.image_generator_cost, formatUsd(cost)),
                    style = UrsTheme.typography.body,
                    color = colors.onSurfaceMuted,
                )
            }

            val currentSavedUri = savedUri
            if (currentSavedUri == null) {
                UrsButton(
                    text = stringResource(R.string.image_generator_save),
                    onClick = {
                        val uri = saveGeneratedImage(context, png)
                        if (uri != null) {
                            viewModel.onImageSaved(uri.toString())
                        } else {
                            Toast.makeText(context, R.string.image_generator_save_failed, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                UrsText(
                    stringResource(R.string.image_generator_saved),
                    style = UrsTheme.typography.body,
                    color = colors.onSurfaceMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.fillMaxWidth()) {
                    UrsOutlinedButton(
                        text = stringResource(R.string.image_generator_share),
                        onClick = { shareGeneratedImage(context, Uri.parse(currentSavedUri)) },
                        modifier = Modifier.weight(1f),
                    )
                    UrsOutlinedButton(
                        text = stringResource(R.string.image_generator_delete),
                        onClick = {
                            deleteGeneratedImage(context, Uri.parse(currentSavedUri))
                            viewModel.onImageDeleted()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** The loaded models plus the current selection, so a stored default shows even when the list failed to load. */
internal fun modelOptions(loaded: List<String>, selected: String): List<String> =
    (loaded + selected).filter { it.isNotBlank() }.distinct().sorted()

private fun formatUsd(value: Double): String = String.format(Locale.US, "%.3f", value)

/** Quality level with its approximate per-image price, e.g. "max (~$0.210)". */
internal fun qualityLabel(quality: String): String =
    IMAGE_QUALITY_ESTIMATED_USD[quality]?.let { "$quality (~$${formatUsd(it)})" } ?: quality

/** Writes [png] into the shared gallery under Pictures/URS. Returns its MediaStore URI, or null on failure. */
private fun saveGeneratedImage(context: Context, png: ByteArray): Uri? = runCatching {
    val resolver = context.contentResolver
    val pending = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "urs-generated-${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/URS")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, pending) ?: return@runCatching null
    val wrote = resolver.openOutputStream(uri)?.use { it.write(png); true } ?: false
    if (!wrote) {
        resolver.delete(uri, null, null)
        return@runCatching null
    }
    resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    uri
}.getOrNull()

private fun deleteGeneratedImage(context: Context, uri: Uri) {
    runCatching { context.contentResolver.delete(uri, null, null) }
}

private fun shareGeneratedImage(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}
