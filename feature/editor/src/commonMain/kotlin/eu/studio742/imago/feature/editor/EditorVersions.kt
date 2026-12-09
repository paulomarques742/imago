package eu.studio742.imago.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.studio742.imago.core.designsystem.ImagoRadii
import eu.studio742.imago.core.designsystem.ImagoSizes
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.model.RecipeVersion
import eu.studio742.imago.feature.editor.resources.*
import org.jetbrains.compose.resources.stringResource

/** What the Versions tab can do; the view model's functions of the same names. */
class VersionActions(
    val onCreate: (name: String) -> Unit,
    val onRename: (id: String, name: String) -> Unit,
    val onDelete: (id: String) -> Unit,
    val onPreview: (id: String?) -> Unit,
    val onApply: (id: String) -> Unit,
)

/** The Versions tab's button that keeps the edit on screen: it asks for a name, with one suggested. */
@Composable
internal fun CreateVersionButton(versions: List<RecipeVersion>, actions: VersionActions) {
    var naming by remember { mutableStateOf(false) }
    // An icon only: beside the two tabs, a label would leave them too little room on a narrow panel.
    IconButton(onClick = { naming = true }) {
        Icon(
            Icons.Outlined.BookmarkAdd,
            contentDescription = stringResource(Res.string.editor_photo_version_create),
            tint = ImagoUi.colors.text,
            modifier = Modifier.size(ImagoSizes.IconDefault),
        )
    }
    if (naming) {
        VersionNameDialog(
            title = stringResource(Res.string.editor_photo_version_create_title),
            initialName = stringResource(Res.string.editor_photo_version_default_name, versions.count { !it.automatic } + 1),
            confirmLabel = stringResource(Res.string.editor_photo_version_create_confirm),
            onDismiss = { naming = false },
            onConfirm = { name ->
                naming = false
                actions.onCreate(name)
            },
        )
    }
}

/**
 * The versions of the photo: the named ones first, then the ones the app kept on its own. Tapping one
 * shows it on the stage; "Apply" makes it the edit. Leaving the tab lets go of what was being shown.
 */
@Composable
internal fun VersionsList(
    assetId: String?,
    versions: List<RecipeVersion>,
    previewId: String?,
    actions: VersionActions,
) {
    DisposableEffect(Unit) { onDispose { actions.onPreview(null) } }
    if (versions.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(ImagoSpacing.Xl), contentAlignment = Alignment.TopCenter) {
            Text(
                stringResource(Res.string.editor_photo_versions_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = ImagoUi.colors.tertiaryText,
            )
        }
        return
    }
    val named = versions.filter { !it.automatic }
    val automatic = versions.filter { it.automatic }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = ImagoSpacing.Lg, end = ImagoSpacing.Lg, bottom = ImagoSpacing.Lg),
    ) {
        if (named.isNotEmpty()) {
            item(key = "named") { VersionSection(stringResource(Res.string.editor_photo_versions_named)) }
            items(named, key = { it.id }) { version -> VersionRow(assetId, version, version.id == previewId, actions) }
        }
        if (automatic.isNotEmpty()) {
            item(key = "automatic") {
                Column {
                    VersionSection(stringResource(Res.string.editor_photo_versions_automatic))
                    Text(
                        stringResource(Res.string.editor_photo_versions_automatic_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = ImagoUi.colors.tertiaryText,
                        modifier = Modifier.padding(bottom = ImagoSpacing.Sm),
                    )
                }
            }
            items(automatic, key = { it.id }) { version -> VersionRow(assetId, version, version.id == previewId, actions) }
        }
    }
}

@Composable
private fun VersionSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = ImagoUi.colors.secondaryText,
        modifier = Modifier.padding(top = ImagoSpacing.Md, bottom = ImagoSpacing.Xs),
    )
}

@Composable
private fun VersionRow(assetId: String?, version: RecipeVersion, isShown: Boolean, actions: VersionActions) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val title = version.name ?: stringResource(version.reason.versionLabel())
    val preview by rememberRecipePreview(assetId, "version-${version.id}", version.recipe)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(ImagoRadii.Medium))
            .then(if (isShown) Modifier.background(ImagoUi.colors.choiceSurface) else Modifier)
            .clickable(role = Role.Button) { actions.onPreview(if (isShown) null else version.id) }
            .sizeIn(minHeight = ImagoSizes.TouchTarget)
            .padding(horizontal = ImagoSpacing.Md, vertical = ImagoSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Md),
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(ImagoRadii.Small)).background(ImagoUi.colors.elevated),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = preview
            if (bitmap != null) {
                Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else if (version.automatic) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ImagoUi.colors.tertiaryText)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = ImagoUi.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                formatHistoryTime(version.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = ImagoUi.colors.tertiaryText,
                maxLines = 1,
            )
            // Under the name rather than beside it, so showing the version does not squeeze its name.
            if (isShown) {
                // No minimum width: the button's would centre the word, out of line with the name above.
                TextButton(
                    onClick = { actions.onApply(version.id) },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = ImagoSpacing.Xs),
                    modifier = Modifier.defaultMinSize(minWidth = 1.dp),
                ) { Text(stringResource(Res.string.editor_photo_version_apply)) }
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(Res.string.editor_photo_version_more), tint = ImagoUi.colors.secondaryText)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.editor_photo_version_rename)) },
                    onClick = { menu = false; renaming = true },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.editor_photo_version_delete), color = ImagoUi.colors.danger) },
                    onClick = { menu = false; actions.onDelete(version.id) },
                )
            }
        }
    }
    if (renaming) {
        VersionNameDialog(
            title = stringResource(Res.string.editor_photo_version_rename_title),
            initialName = title,
            confirmLabel = stringResource(Res.string.editor_save_changes),
            onDismiss = { renaming = false },
            onConfirm = { name ->
                renaming = false
                actions.onRename(version.id, name)
            },
        )
    }
}

@Composable
internal fun VersionNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    // The name comes selected: typing replaces it, as a rename expects; keeping it is one tap at the end.
    var name by remember(initialName) {
        mutableStateOf(TextFieldValue(initialName, selection = TextRange(0, initialName.length)))
    }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // Here, not beside the state: the dialog composes its content later, in its own window.
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.editor_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.text) }, enabled = name.text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.editor_cancel)) } },
    )
}
