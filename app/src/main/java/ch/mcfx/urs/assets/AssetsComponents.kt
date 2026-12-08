package ch.mcfx.urs.assets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ch.mcfx.urs.R
import ch.mcfx.urs.data.local.AssetCommentEntity
import ch.mcfx.urs.data.local.AssetItemEntity
import ch.mcfx.urs.data.local.AssetSetEntity
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsDateField
import ch.mcfx.urs.ui.components.UrsIconButton
import ch.mcfx.urs.ui.components.UrsPill
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Spacing
import java.util.Locale

internal fun formatChf(value: Double): String = String.format(Locale.US, "CHF %.2f", value)

// Plain lookup map: UrsDropdownField's optionLabel is a plain (T) -> String lambda that can't call stringResource.
@Composable
internal fun assetStatusLabels(): Map<String, String> = mapOf(
    AssetItemEntity.STATUS_ACTIVE to stringResource(R.string.assets_status_active),
    AssetItemEntity.STATUS_SOLD to stringResource(R.string.assets_status_sold),
    AssetItemEntity.STATUS_DISPOSED to stringResource(R.string.assets_status_disposed),
    AssetItemEntity.STATUS_LOST to stringResource(R.string.assets_status_lost),
    AssetSetEntity.STATUS_EMPTY to stringResource(R.string.assets_status_empty),
)

/** Tappable suggestions under a text field; hidden when empty. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuggestionRow(suggestions: List<String>, onPick: (String) -> Unit) {
    if (suggestions.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        suggestions.forEach { value ->
            UrsPill(text = value, modifier = Modifier.clickable { onPick(value) })
        }
    }
}

@Composable
internal fun AssetCommentsEditor(
    comments: List<AssetCommentEntity>,
    newComment: NewCommentInput,
    onTextChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onAdd: () -> Unit,
    onDelete: (AssetCommentEntity) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        UrsText(stringResource(R.string.assets_comments), style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
        comments.forEach { comment ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    UrsText(comment.text, style = UrsTheme.typography.body)
                    UrsText(comment.date, style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
                }
                UrsIconButton(
                    onClick = { onDelete(comment) },
                    contentDescription = stringResource(R.string.assets_comment_delete),
                    imageVector = Icons.Filled.Close,
                )
            }
        }
        UrsTextField(
            value = newComment.text,
            onValueChange = onTextChange,
            label = stringResource(R.string.assets_comment_add),
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsDateField(
            value = newComment.date,
            onValueChange = onDateChange,
            label = stringResource(R.string.assets_comment_date),
            modifier = Modifier.fillMaxWidth(),
        )
        UrsButton(
            text = stringResource(R.string.assets_comment_add),
            onClick = onAdd,
            enabled = newComment.isValid,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
