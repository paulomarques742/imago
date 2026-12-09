package eu.studio742.imago.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.ImagoNavBarSurface
import eu.studio742.imago.core.designsystem.ImagoRadii
import eu.studio742.imago.core.designsystem.ImagoSizes
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.designsystem.i18n.resolve
import eu.studio742.imago.core.designsystem.i18n.uiPlural
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.feature.library.resources.*
import java.io.File
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Saving copies with the person's photos. Rendering an edit and knowing where exports live belong to
 * the editor, which depends on this module; the app hands this in. Null where there is no such
 * thing — on desktop, sharing already is saving copies to a folder.
 */
interface DeviceCopies {
    /** The original as the library serves it: a photo or a video. */
    suspend fun saveOriginal(asset: AssetUiModel)

    /** The photo with its recipe, at full resolution, as the editor's "Save to gallery" makes it. */
    suspend fun saveEdited(asset: AssetUiModel, recipe: EditRecipe)

    /** The same render as [saveEdited], written to [destination] instead: what a share hands over. */
    suspend fun renderEdited(asset: AssetUiModel, recipe: EditRecipe, destination: File)

    /**
     * Runs [work] so that it carries on when the app is left, with the system's notice saying where it
     * is and offering to cancel. [work] is handed a way to say which photo it is on; [onResult] hears
     * how it ended, a cancellation from the notice included. Returns false, and does nothing, while
     * another export runs.
     */
    fun runInBackground(
        work: suspend (onPhase: (UiText) -> Unit) -> UiText?,
        onResult: (Result<UiText?>) -> Unit,
    ): Boolean
}

/** Where the shared originals go: the share menu on Android, a folder the person picks on desktop. */
interface SelectionShare {
    /** The folder to download into, empty of anything else; null when the person gave up. */
    suspend fun prepare(): File?

    /** Hands the downloaded files over; the sentence to show afterwards, if there is one. */
    fun deliver(files: List<File>, mimeType: String): UiText?
}

internal enum class CopyKind { ORIGINAL, EDITED }

internal fun AssetUiModel.isOnDevice(): Boolean =
    runCatching { AssetReference.parse(id).libraryId == DEVICE_LIBRARY_ID }.getOrDefault(false)

/** The recipe a copy could apply. A video never has one: the editor works on still images. */
private fun AssetUiModel.copyRecipe(): EditRecipe? = recipe?.takeUnless { isVideo }

/**
 * What saving each chosen asset to the device makes, in the order chosen.
 *
 * One already on the device has only its edit to add, and nothing at all without one. One from a
 * server goes as the original, or as the edit when it has one and [edited] was chosen.
 */
internal fun deviceCopyPlan(selection: List<AssetUiModel>, edited: Boolean): List<Pair<AssetUiModel, CopyKind>> =
    selection.mapNotNull { asset ->
        val canEdit = asset.copyRecipe() != null
        when {
            asset.isOnDevice() -> if (canEdit && edited) asset to CopyKind.EDITED else null
            canEdit && edited -> asset to CopyKind.EDITED
            else -> asset to CopyKind.ORIGINAL
        }
    }

/**
 * Saves each copy of [plan] with [copies], one at a time, and returns the sentence that counts them. A
 * photo that fails does not stop the others: a server that lost one original should not cost the whole
 * selection. Throws when none could be saved.
 */
internal suspend fun saveDeviceCopies(
    plan: List<Pair<AssetUiModel, CopyKind>>,
    copies: DeviceCopies,
    onProgress: (UiText) -> Unit,
): UiText {
    var failed = 0
    var failure: Exception? = null
    plan.forEachIndexed { index, (asset, kind) ->
        onProgress(uiPlural(Res.plurals.library_selection_saving, plan.size, index + 1, plan.size))
        try {
            when (kind) {
                CopyKind.ORIGINAL -> copies.saveOriginal(asset)
                CopyKind.EDITED -> copies.saveEdited(asset, checkNotNull(asset.recipe))
            }
        } catch (cancelled: CancellationException) {
            // Cancelling the whole save ends it; a photo's own work cancelled is that photo failing.
            if (!currentCoroutineContext().isActive) throw cancelled
            failed++
            failure = cancelled
        } catch (error: Exception) {
            LocalDiagnostics.failure(DiagnosticArea.EXPORT, error, DiagnosticOperation.PHOTO_EXPORT)
            failed++
            failure = error
        }
    }
    val saved = plan.size - failed
    if (saved == 0) throw failure ?: IllegalStateException("No copy could be saved")
    return if (failed == 0) uiPlural(Res.plurals.library_selection_saved, saved, saved)
    else uiPlural(Res.plurals.library_selection_saved_some, failed, saved, failed)
}

/** Asked once for the whole selection, and only when a server photo in it has edits. */
internal fun deviceCopyNeedsChoice(selection: List<AssetUiModel>): Boolean =
    selection.any { !it.isOnDevice() && it.copyRecipe() != null }

/**
 * Asked once for the whole selection when any photo in it has edits — the phone's own too: unlike a
 * save, a share has somewhere to send the original that is not already there.
 */
internal fun shareNeedsChoice(selection: List<AssetUiModel>): Boolean = selection.any { it.copyRecipe() != null }

/** The recipe a share renders for [asset]: when the edit was chosen and there is one to apply. */
internal fun AssetUiModel.shareRecipe(edited: Boolean): EditRecipe? = copyRecipe()?.takeIf { edited }

/** Taps the heart on every one, unless they are all favourites already: then it takes them all out. */
internal fun favoriteTarget(selection: Collection<AssetUiModel>): Boolean = !selection.all { it.isFavorite }

/** The type the receiving apps filter by; a mix of photos and videos can only say "anything". */
internal fun sharedMimeType(selection: List<AssetUiModel>): String = when {
    selection.all { it.isVideo } -> "video/*"
    selection.none { it.isVideo } -> "image/*"
    else -> "*/*"
}

/**
 * A name nobody in [taken] or in [directory] has yet. Two photos from different folders can both be
 * IMG_0001.JPG, and the second would replace the first in the share; on desktop the chosen folder may
 * already hold a file with that name, and it is not ours to overwrite.
 */
internal fun uniqueFileName(fileName: String, directory: File, taken: MutableSet<String>, fallback: String): String {
    val name = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { fallback }
    val stem = name.substringBeforeLast('.', name)
    val extension = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
    var candidate = name
    var counter = 2
    while (candidate.lowercase() in taken || File(directory, candidate).exists()) {
        candidate = "$stem ($counter)$extension"
        counter++
    }
    taken += candidate.lowercase()
    return candidate
}

/** What the album place in the selection bar does, if anything. */
internal enum class AlbumSlot { NONE, ADD, REMOVE }

/**
 * Which album action takes the bar and which goes to "More". Inside a server album this person may
 * change, taking out is what is wanted there, and adding to another album moves to "More". A folder
 * of the device is never taken out of — a photo lives in one — only moved or copied to another.
 */
internal fun albumSlotFor(selection: List<AssetUiModel>, openAlbum: AlbumUiModel?): AlbumSlot = when {
    selection.isEmpty() -> AlbumSlot.NONE
    selection.any { it.isOnDevice() } && !selection.all { it.isOnDevice() } -> AlbumSlot.NONE
    selection.any { it.isOnDevice() } -> AlbumSlot.ADD
    openAlbum?.canEditContent == true && !openAlbum.isFolder -> AlbumSlot.REMOVE
    else -> AlbumSlot.ADD
}

/**
 * The bottom bar while photos are chosen: what can be done with all of them at once.
 *
 * Only what works for this selection shows. "More" holds deleting and the copies between the device
 * and a server.
 */
@Composable
internal fun SelectionActionsBar(
    selection: List<AssetUiModel>,
    work: UiText?,
    albumSlot: AlbumSlot,
    canSaveToDevice: Boolean,
    canSendToImmich: Boolean,
    canRotate: Boolean,
    /** Two photos or more, all of one Immich library. */
    canStack: Boolean,
    onStack: () -> Unit,
    /** True archives, false brings back from the archive; null where there is no archive. */
    archive: Boolean?,
    onArchive: () -> Unit,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onCompose: () -> Unit,
    onAddToAlbum: () -> Unit,
    onRemoveFromAlbum: () -> Unit,
    onRequestDelete: () -> Unit,
    onSaveToDevice: () -> Unit,
    onSendToImmich: () -> Unit,
    onRotate: () -> Unit,
    /** A recipe is copied and the selection has photos to paste it on: "Paste" joins the bar. */
    canPaste: Boolean = false,
    onPaste: () -> Unit = {},
    canApplyRecipe: Boolean = false,
    onApplyRecipe: () -> Unit = {},
    canCopyRecipe: Boolean = false,
    onCopyRecipe: () -> Unit = {},
    canExportToImmich: Boolean = false,
    /** Opens the export's choice of place; saving to the gallery is one of them. */
    onExport: () -> Unit = onSaveToDevice,
) {
    ImagoNavBarSurface {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ImagoSizes.TouchTarget + ImagoSpacing.Xl)
                .padding(horizontal = ImagoSpacing.Sm),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (work != null) {
                // Halfway through, the buttons would start a second job over the first.
                CircularProgressIndicator(color = ImagoUi.colors.emphasis, modifier = Modifier.size(ImagoSizes.IconDefault))
                Text(
                    work.resolve(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ImagoUi.colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = ImagoSpacing.Md),
                )
                return@Row
            }
            val allFavorite = !favoriteTarget(selection)
            val cell = Modifier.weight(1f)
            SelectionAction(SelectionShareIcon, stringResource(SelectionShareLabel), cell, onShare)
            SelectionAction(
                if (allFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                stringResource(if (allFavorite) Res.string.library_selection_unfavorite else Res.string.library_selection_favorite),
                cell,
                onFavorite,
            )
            // Only while there is something to paste: an action that does nothing has no place on the bar.
            if (canPaste) SelectionAction(Icons.Outlined.ContentPaste, stringResource(Res.string.library_selection_paste), cell, onPaste)
            SelectionAction(Icons.Outlined.ViewCarousel, stringResource(Res.string.library_selection_compose), cell, onCompose)
            when (albumSlot) {
                AlbumSlot.ADD -> SelectionAction(
                    Icons.Outlined.PhotoAlbum, stringResource(Res.string.library_selection_album), cell, onAddToAlbum,
                )
                AlbumSlot.REMOVE -> SelectionAction(
                    Icons.Outlined.RemoveCircleOutline, stringResource(Res.string.library_selection_remove_from_album), cell, onRemoveFromAlbum,
                )
                AlbumSlot.NONE -> Unit
            }
            run {
                var menu by remember { mutableStateOf(false) }
                Box(cell) {
                    SelectionAction(Icons.Outlined.MoreHoriz, stringResource(Res.string.library_selection_more), Modifier.fillMaxWidth()) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (albumSlot == AlbumSlot.REMOVE) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.library_selection_add_to_album)) },
                                leadingIcon = { Icon(Icons.Outlined.PhotoAlbum, contentDescription = null) },
                                onClick = { menu = false; onAddToAlbum() },
                            )
                        }
                        if (canApplyRecipe) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.library_selection_apply_recipe)) },
                                leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
                                onClick = { menu = false; onApplyRecipe() },
                            )
                        }
                        if (canCopyRecipe) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.library_selection_copy_recipe)) },
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                onClick = { menu = false; onCopyRecipe() },
                            )
                        }
                        if (canRotate) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.library_selection_rotate)) },
                                leadingIcon = { Icon(Icons.Outlined.RotateRight, contentDescription = null) },
                                onClick = { menu = false; onRotate() },
                            )
                        }
                        if (canStack) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.library_selection_stack)) },
                                leadingIcon = { Icon(Icons.Outlined.Layers, contentDescription = null) },
                                onClick = { menu = false; onStack() },
                            )
                        }
                        if (archive != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(if (archive) Res.string.library_selection_archive else Res.string.library_selection_unarchive)) },
                                leadingIcon = {
                                    Icon(if (archive) Icons.Outlined.Archive else Icons.Outlined.Unarchive, contentDescription = null)
                                },
                                onClick = { menu = false; onArchive() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.library_selection_delete)) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                            onClick = { menu = false; onRequestDelete() },
                        )
                        // The gallery and Immich are both places an export goes: one entry, the place chosen inside.
                        if (canSaveToDevice || canExportToImmich) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.library_selection_export)) },
                                leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                                onClick = { menu = false; onExport() },
                            )
                        }
                        if (canSendToImmich) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.library_selection_send_to_immich)) },
                                leadingIcon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
                                onClick = { menu = false; onSendToImmich() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(ImagoRadii.Medium))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .sizeIn(minHeight = ImagoSizes.TouchTarget)
            .padding(vertical = ImagoSpacing.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = ImagoUi.colors.emphasis, modifier = Modifier.size(ImagoSizes.IconDefault))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = ImagoUi.colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** One confirmation for the whole selection, saying where the photos go and whether they come back. */
@Composable
internal fun SelectionDeleteDialog(selection: List<AssetUiModel>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val onDevice = selection.any { it.isOnDevice() }
    val onServer = selection.any { !it.isOnDevice() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(Res.plurals.library_selection_delete_question, selection.size, selection.size)) },
        text = {
            Text(
                listOfNotNull(
                    // As a media management app, Android no longer asks: saying it would is a promise of a dialog.
                    stringResource(
                        if (rememberMediaManagement()?.granted == true) Res.string.library_selection_delete_device_body_managed
                        else SelectionDeleteDeviceBody,
                    ).takeIf { onDevice },
                    stringResource(Res.string.library_selection_delete_server_body).takeIf { onServer },
                ).joinToString("\n\n"),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.library_selection_delete), color = ImagoUi.colors.danger) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.library_cancel)) } },
    )
}

/**
 * Originals or edits, asked once for the whole selection: when saving, with a server photo that has
 * edits; when sharing, with any photo that has them.
 */
@Composable
internal fun SelectionWhichDialog(
    sharing: Boolean,
    onChoose: (edited: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (sharing) Res.string.library_selection_share_which_question else Res.string.library_selection_save_which_question)) },
        text = { Text(stringResource(if (sharing) Res.string.library_selection_share_which_body else Res.string.library_selection_save_which_body)) },
        confirmButton = {
            TextButton(onClick = { onChoose(true) }) { Text(stringResource(Res.string.library_selection_save_edited)) }
        },
        dismissButton = {
            TextButton(onClick = { onChoose(false) }) { Text(stringResource(Res.string.library_selection_save_original)) }
        },
    )
}

/**
 * Turning a photo a quarter clockwise without opening the editor: its recipe turns, crop and all,
 * and a server's copy follows. The editor, which knows geometry, does it; the library and the detail
 * only ask. Null where nothing turns photos.
 */
interface PhotoRotation {
    /** The photo's recipe after turning it. */
    suspend fun rotateClockwise(assetId: String, checksum: String): eu.studio742.imago.core.model.EditRecipe
}

/**
 * Where the chosen photos go: the gallery, as before, or Immich, each edit stacked with its original.
 * Only edits go to Immich; how many photos stay out for having none is said before sending.
 */
@Composable
internal fun SelectionExportDialog(
    canSaveToDevice: Boolean,
    canExportToImmich: Boolean,
    count: Int,
    unedited: Int,
    originId: String?,
    onSaveToDevice: () -> Unit,
    onExportToImmich: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var destination by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ImagoUi.colors.elevated,
        title = { Text(pluralStringResource(Res.plurals.library_export_title, count, count)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Md),
            ) {
                Text(stringResource(Res.string.library_export_body))
                if (canSaveToDevice) {
                    Button(onClick = onSaveToDevice, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(Res.string.library_selection_save_to_gallery))
                    }
                }
                if (canExportToImmich) {
                    ExportLibrarySelector(originId = originId, onSelected = { destination = it })
                    Text(
                        stringResource(Res.string.library_export_immich_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = ImagoUi.colors.secondaryText,
                    )
                    if (unedited > 0) {
                        Text(
                            pluralStringResource(Res.plurals.library_export_unedited, unedited, unedited),
                            style = MaterialTheme.typography.bodySmall,
                            color = ImagoUi.colors.secondaryText,
                        )
                    }
                    Button(
                        onClick = { destination?.let(onExportToImmich) },
                        enabled = destination != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(Res.string.library_export_immich)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.library_cancel)) } },
    )
}
