package eu.studio742.imago.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import eu.studio742.imago.core.data.ImportMode
import eu.studio742.imago.core.data.ImportSource
import eu.studio742.imago.core.data.ImportState
import eu.studio742.imago.core.data.ImportSourceFile
import eu.studio742.imago.core.designsystem.ImagoChipRow
import eu.studio742.imago.core.designsystem.ImagoRadii
import eu.studio742.imago.core.designsystem.ImagoSizes
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.i18n.resolve
import eu.studio742.imago.core.designsystem.i18n.resolveNow
import eu.studio742.imago.feature.library.resources.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Whether this platform imports from cameras, cards and disks. Where it does not, the menu leaves it out. */
expect val importAvailable: Boolean

/** Whether this platform imports into the device's own photos, besides a server. */
expect val importToDeviceAvailable: Boolean

@Composable
expect fun importViewModel(): ImportViewModel

/** Opens the platform's picker of a card, disk or folder; [onPicked] gets the source chosen. */
@Composable
expect fun rememberImportSourcePicker(onPicked: (ImportSource) -> Unit): () -> Unit

/** A camera plugged in by cable, offered as a source. */
data class ImportCamera(val id: String, val name: String)

/** The cameras plugged in now, and how to open one. */
class ImportCameras(val attached: List<ImportCamera>, val open: (ImportCamera) -> Unit)

/**
 * The cameras plugged in, kept current while the screen shows. Opening one asks for the permission to
 * use it when the app does not have it yet; [onOpened] gets it as a source, [onFailed] says it could not.
 */
@Composable
expect fun rememberImportCameras(onOpened: (ImportSource) -> Unit, onFailed: () -> Unit): ImportCameras

@Composable
fun ImportRoute(
    libraryId: String,
    onBack: () -> Unit,
    /** A source the screen opens on, chosen before it: a camera that was just plugged in. */
    incoming: ImportSource? = null,
    onIncomingTaken: () -> Unit = {},
    viewModel: ImportViewModel = importViewModel(),
) {
    LaunchedEffect(libraryId) { viewModel.open(libraryId) }
    LaunchedEffect(incoming) {
        if (incoming != null) {
            viewModel.choose(incoming)
            onIncomingTaken()
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pick = rememberImportSourcePicker(viewModel::choose)
    val cameras = rememberImportCameras(onOpened = viewModel::choose, onFailed = viewModel::cameraUnavailable)
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.error) {
        val error = state.error ?: return@LaunchedEffect
        snackbar.showSnackbar(error.resolveNow())
        viewModel.consumeError()
    }
    val choosing = state.stage != ImportStage.Start
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    androidx.compose.ui.backhandler.BackHandler(onBack = if (choosing) viewModel::cancelChoice else onBack)
    Scaffold(
        containerColor = ImagoUi.colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = ImagoSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = if (choosing) viewModel::cancelChoice else onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(Res.string.library_back_to_library), tint = ImagoUi.colors.text)
                }
                Text(
                    stringResource(
                        Res.string.library_import_title,
                        if (state.toDevice) stringResource(Res.string.library_import_this_device) else state.libraryName,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = ImagoUi.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = ImagoSpacing.Xs),
                )
            }
        },
        bottomBar = {
            if (state.stage == ImportStage.Choosing && state.files.isNotEmpty()) {
                ImportOptions(state, viewModel)
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state.stage) {
                ImportStage.Start -> ImportStart(state, cameras, onPick = pick, onResume = viewModel::resume, onPause = viewModel::pause, onCancel = viewModel::cancel, onRestore = viewModel::restoreTrashed, onClose = viewModel::close)
                ImportStage.Listing -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = ImagoUi.colors.emphasis)
                    Text(stringResource(Res.string.library_import_listing), color = ImagoUi.colors.secondaryText, modifier = Modifier.padding(top = ImagoSpacing.Md))
                    if (state.found > 0) {
                        Text(
                            pluralStringResource(Res.plurals.library_import_found, state.found, state.found),
                            color = ImagoUi.colors.text,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = ImagoSpacing.Xs),
                        )
                    }
                }
                ImportStage.Choosing -> ImportChoice(state, viewModel)
            }
        }
    }
}

/** The imports not yet closed, and the way to a new one. */
@Composable
private fun ImportStart(
    state: ImportUiState,
    cameras: ImportCameras,
    onPick: () -> Unit,
    onResume: (OpenImport) -> Unit,
    onPause: (OpenImport) -> Unit,
    onCancel: (OpenImport) -> Unit,
    onRestore: (OpenImport) -> Unit,
    onClose: (OpenImport) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(ImagoSpacing.Lg)) {
        item {
            Text(stringResource(Res.string.library_import_source_hint), color = ImagoUi.colors.secondaryText, style = MaterialTheme.typography.bodyMedium)
            // A camera plugged in is what the person most likely came for: it comes first.
            cameras.attached.forEach { camera ->
                Button(onClick = { cameras.open(camera) }, modifier = Modifier.fillMaxWidth().padding(top = ImagoSpacing.Lg)) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null)
                    Text(
                        stringResource(Res.string.library_import_from_camera, camera.name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = ImagoSpacing.Sm),
                    )
                }
            }
            val pickFolder: @Composable () -> Unit = {
                Icon(Icons.Outlined.SdCard, contentDescription = null)
                Text(stringResource(Res.string.library_import_choose_source), modifier = Modifier.padding(start = ImagoSpacing.Sm))
            }
            if (cameras.attached.isEmpty()) {
                Button(onClick = onPick, modifier = Modifier.fillMaxWidth().padding(top = ImagoSpacing.Lg)) { pickFolder() }
            } else {
                OutlinedButton(onClick = onPick, modifier = Modifier.fillMaxWidth().padding(top = ImagoSpacing.Md)) { pickFolder() }
            }
        }
        if (state.open.isNotEmpty()) {
            item {
                Text(
                    stringResource(Res.string.library_import_open),
                    style = MaterialTheme.typography.titleSmall,
                    color = ImagoUi.colors.text,
                    modifier = Modifier.padding(top = ImagoSpacing.Xl, bottom = ImagoSpacing.Sm),
                )
            }
            items(state.open, key = { it.directory.absolutePath }) { open ->
                OpenImportCard(
                    open,
                    onResume = { onResume(open) },
                    onPause = { onPause(open) },
                    onCancel = { onCancel(open) },
                    onRestore = { onRestore(open) },
                    onClose = { onClose(open) },
                )
            }
        }
    }
}

@Composable
private fun OpenImportCard(
    open: OpenImport,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onRestore: () -> Unit,
    onClose: () -> Unit,
) {
    val summary = open.summary
    val activity = summary.activity
    val name = if (open.toDevice) stringResource(Res.string.library_import_this_device) else open.libraryName
    var confirmCancel by remember { mutableStateOf(false) }
    if (confirmCancel) {
        ImportCancelDialog(
            libraryName = name,
            toDevice = open.toDevice,
            onConfirm = {
                confirmCancel = false
                onCancel()
            },
            onDismiss = { confirmCancel = false },
        )
    }
    Column(
        Modifier.fillMaxWidth().padding(bottom = ImagoSpacing.Md)
            .clip(RoundedCornerShape(ImagoRadii.Small)).background(ImagoUi.colors.elevated).padding(ImagoSpacing.Md),
    ) {
        // While a pass runs, the bar and the first line follow the step at hand: the count on the
        // server only moves once the server confirms, and copying first moves it not at all.
        val fraction = activity?.fraction
        when {
            activity != null && fraction == null -> LinearProgressIndicator(
                color = ImagoUi.colors.emphasis,
                trackColor = ImagoUi.colors.subtleBorder,
                modifier = Modifier.fillMaxWidth().padding(bottom = ImagoSpacing.Sm),
            )
            summary.total > 0 -> LinearProgressIndicator(
                progress = { fraction ?: (summary.onServer.toFloat() / summary.total) },
                color = ImagoUi.colors.emphasis,
                trackColor = ImagoUi.colors.subtleBorder,
                modifier = Modifier.fillMaxWidth().padding(bottom = ImagoSpacing.Sm),
            )
        }
        if (activity != null) {
            Text(activity.line(open.toDevice).resolve(), color = ImagoUi.colors.text, style = MaterialTheme.typography.bodyMedium)
        }
        summary.lines(name, toDevice = open.toDevice).forEach { line ->
            Text(line.resolve(), color = ImagoUi.colors.text, style = MaterialTheme.typography.bodyMedium)
        }
        Row(Modifier.fillMaxWidth().padding(top = ImagoSpacing.Sm), horizontalArrangement = Arrangement.End) {
            // An import with files left is resumed, not closed: closing would forget what is left.
            if (summary.count(ImportState.IN_SERVER_TRASH) > 0) {
                TextButton(onClick = onRestore) { Text(stringResource(Res.string.library_import_restore), color = ImagoUi.colors.emphasis) }
            }
            if (summary.unsettled > 0) {
                TextButton(onClick = { confirmCancel = true }) { Text(stringResource(Res.string.library_import_cancel), color = ImagoUi.colors.danger) }
                if (!summary.paused) {
                    TextButton(onClick = onPause) { Text(stringResource(Res.string.library_import_pause), color = ImagoUi.colors.emphasis) }
                }
                TextButton(onClick = onResume) { Text(stringResource(Res.string.library_import_resume), color = ImagoUi.colors.emphasis) }
            } else {
                TextButton(onClick = onClose) { Text(stringResource(Res.string.library_import_close), color = ImagoUi.colors.emphasis) }
            }
        }
    }
}

/** Before an import is given up: what stays where it went, and what does not go. */
@Composable
private fun ImportCancelDialog(libraryName: String, toDevice: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.library_import_cancel_question)) },
        text = {
            Text(
                if (toDevice) stringResource(Res.string.library_import_cancel_body_device)
                else stringResource(Res.string.library_import_cancel_body, libraryName),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.library_import_cancel_confirm), color = ImagoUi.colors.danger) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.library_import_keep)) } },
    )
}

/** The files of the source by day, the new ones chosen. */
@Composable
private fun ImportChoice(state: ImportUiState, viewModel: ImportViewModel) {
    if (state.files.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.library_import_empty_source), color = ImagoUi.colors.secondaryText)
        }
        return
    }
    val days = remember(state.files, state.newestFirst) { importDays(state.files, state.newestFirst) }
    val dayFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(96.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = ImagoSpacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs),
        verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { ChoiceHeader(state, viewModel) }
        days.forEach { (day, files) ->
            item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
                val allChosen = files.all { it.selected }
                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.toggleDay(day) }.padding(horizontal = ImagoSpacing.Sm, vertical = ImagoSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (day == LocalDate.MIN) stringResource(Res.string.library_import_unknown_day) else day.format(dayFormat),
                        style = MaterialTheme.typography.titleSmall,
                        color = ImagoUi.colors.text,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        if (allChosen) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = stringResource(Res.string.library_import_select_day),
                        tint = if (allChosen) ImagoUi.colors.emphasis else ImagoUi.colors.secondaryText,
                    )
                }
            }
            items(files, key = { it.file.key }) { file ->
                ImportTile(file, viewModel.thumbnailOf(file.file), state.toDevice, onClick = { viewModel.toggle(file.file.key) })
            }
        }
    }
}

@Composable
private fun ChoiceHeader(state: ImportUiState, viewModel: ImportViewModel) {
    Column(Modifier.fillMaxWidth().padding(ImagoSpacing.Sm)) {
        Text(
            pluralStringResource(Res.plurals.library_import_new_of, state.newCount, state.newCount, state.files.size) +
                " · " + stringResource(Res.string.library_import_size, formatBytes(state.selectedBytes)),
            color = ImagoUi.colors.text,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (state.scanning) {
            val total = state.files.size
            Text(
                stringResource(Res.string.library_import_scanning, state.scanned, total),
                color = ImagoUi.colors.secondaryText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = ImagoSpacing.Xs),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = ImagoSpacing.Xs), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = viewModel::selectNew) { Text(stringResource(Res.string.library_import_select_new), color = ImagoUi.colors.emphasis) }
            TextButton(onClick = viewModel::selectNone) { Text(stringResource(Res.string.library_import_select_none), color = ImagoUi.colors.emphasis) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { viewModel.setNewestFirst(!state.newestFirst) }) {
                Icon(
                    if (state.newestFirst) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                    contentDescription = null,
                    tint = ImagoUi.colors.emphasis,
                )
                Text(
                    stringResource(if (state.newestFirst) Res.string.library_import_newest_first else Res.string.library_import_oldest_first),
                    color = ImagoUi.colors.emphasis,
                    modifier = Modifier.padding(start = ImagoSpacing.Xs),
                )
            }
        }
    }
}

@Composable
private fun ImportTile(file: ImportFileUi, thumbnail: Any?, toDevice: Boolean, onClick: () -> Unit) {
    val context = LocalPlatformContext.current
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(ImagoRadii.Small)).background(ImagoUi.colors.elevated).clickable(onClick = onClick),
    ) {
        if (thumbnail != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(thumbnail).size(Size(256, 256)).crossfade(true).build(),
                contentDescription = file.file.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // RAW and videos are not decoded for a tile: their name says what they are.
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (file.file.mimeType.startsWith("video/") || isVideoName(file.file.fileName)) Icons.Filled.PlayArrow else Icons.Outlined.Image,
                    contentDescription = null,
                    tint = ImagoUi.colors.secondaryText,
                )
                Text(
                    file.file.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = ImagoUi.colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = ImagoSpacing.Xs),
                )
            }
        }
        if (file.onServer) {
            Icon(
                if (toDevice) Icons.Outlined.PhoneAndroid else Icons.Outlined.CloudDone,
                contentDescription = stringResource(if (toDevice) Res.string.library_import_on_device else Res.string.library_import_on_server),
                tint = ImagoUi.colors.onImage,
                modifier = Modifier.align(Alignment.BottomEnd).padding(ImagoSpacing.Xs)
                    .clip(RoundedCornerShape(ImagoRadii.Pill)).background(ImagoUi.colors.imageShade.copy(alpha = 0.55f))
                    .padding(2.dp).size(ImagoSizes.IconSmall),
            )
        }
        if (file.selected) {
            Box(Modifier.fillMaxSize().background(ImagoUi.colors.imageShade.copy(alpha = 0.35f)))
            Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = stringResource(Res.string.library_asset_selected, file.file.fileName),
                tint = ImagoUi.colors.emphasis,
                modifier = Modifier.align(Alignment.TopStart).padding(ImagoSpacing.Xs).size(ImagoSizes.IconDefault),
            )
        }
    }
}

/** Where the chosen files go and how, and the button that starts. */
@Composable
private fun ImportOptions(state: ImportUiState, viewModel: ImportViewModel) {
    Column(
        Modifier.fillMaxWidth().background(ImagoUi.colors.elevated).navigationBarsPadding()
            .heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(vertical = ImagoSpacing.Sm),
    ) {
        Text(
            stringResource(Res.string.library_import_destination),
            style = MaterialTheme.typography.labelLarge,
            color = ImagoUi.colors.secondaryText,
            modifier = Modifier.padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs),
        )
        // An existing album only when there is one the key can add to.
        val kinds = listOfNotNull(DestinationKind.LIBRARY, DestinationKind.ALBUM.takeIf { state.albums.isNotEmpty() }, DestinationKind.NEW_ALBUM)
        ImagoChipRow(
            options = kinds,
            selected = state.destination.kind,
            label = { stringResource(if (it == DestinationKind.LIBRARY && state.toDevice) Res.string.library_import_to_device_folder else it.label) },
            onSelect = { kind ->
                viewModel.setDestination(
                    when (kind) {
                        DestinationKind.LIBRARY -> DestinationChoice.Library
                        DestinationKind.ALBUM -> DestinationChoice.Album(state.albums.first())
                        DestinationKind.NEW_ALBUM -> DestinationChoice.NewAlbum(ImportViewModel.newAlbumName(state.selected))
                    },
                )
            },
        )
        when (val destination = state.destination) {
            is DestinationChoice.Album -> AlbumChoice(destination, state, viewModel)
            is DestinationChoice.NewAlbum -> OutlinedTextField(
                value = destination.name,
                onValueChange = { viewModel.setDestination(DestinationChoice.NewAlbum(it)) },
                singleLine = true,
                label = { Text(stringResource(Res.string.library_import_album_name)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs),
            )
            DestinationChoice.Library -> Unit
        }
        HorizontalDivider(color = ImagoUi.colors.subtleBorder, modifier = Modifier.padding(vertical = ImagoSpacing.Sm))
        if (state.toDevice) {
            // One way only: copied, checked, and shown. What it needs is all there is to say.
            Text(
                stringResource(Res.string.library_import_mode_copy_hint, formatBytes(state.selectedBytes), formatBytes(state.freeSpace)),
                color = if (state.copyFits) ImagoUi.colors.secondaryText else ImagoUi.colors.accent,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs),
            )
        } else {
            ImportModes(state, viewModel)
        }
        val count = state.selected.size
        Button(
            onClick = viewModel::start,
            enabled = count > 0 && (state.toDevice || state.mode == ImportMode.DIRECT || state.copyFits),
            modifier = Modifier.fillMaxWidth().padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Sm),
        ) {
            Text(pluralStringResource(Res.plurals.library_import_start, count, count))
        }
    }
}

/** Copying first or sending straight from the source, and what each costs. */
@Composable
private fun ImportModes(state: ImportUiState, viewModel: ImportViewModel) {
    Column {
        Text(
            stringResource(Res.string.library_import_mode),
            style = MaterialTheme.typography.labelLarge,
            color = ImagoUi.colors.secondaryText,
            modifier = Modifier.padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs),
        )
        ModeOption(
            selected = state.mode == ImportMode.COPY_FIRST,
            enabled = state.copyFits,
            title = stringResource(Res.string.library_import_mode_copy),
            hint = stringResource(Res.string.library_import_mode_copy_hint, formatBytes(state.selectedBytes), formatBytes(state.freeSpace)),
            onClick = { viewModel.setMode(ImportMode.COPY_FIRST) },
        )
        ModeOption(
            selected = state.mode == ImportMode.DIRECT,
            enabled = true,
            title = stringResource(Res.string.library_import_mode_direct),
            hint = stringResource(Res.string.library_import_mode_direct_hint),
            onClick = { viewModel.setMode(ImportMode.DIRECT) },
        )
        if (state.largeForAddresses > 0) {
            Text(
                pluralStringResource(Res.plurals.library_import_large_warning, state.largeForAddresses, state.largeForAddresses),
                color = ImagoUi.colors.accent,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs),
            )
        }
    }
}

@Composable
private fun AlbumChoice(destination: DestinationChoice.Album, state: ImportUiState, viewModel: ImportViewModel) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs)) {
        TextButton(onClick = { open = true }) {
            Text(destination.album.name.ifBlank { stringResource(Res.string.library_import_choose_album) }, color = ImagoUi.colors.emphasis)
            Icon(Icons.Outlined.ArrowDropDown, contentDescription = stringResource(Res.string.library_import_choose_album), tint = ImagoUi.colors.emphasis)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.albums.forEach { album ->
                DropdownMenuItem(text = { Text(album.name) }, onClick = { open = false; viewModel.setDestination(DestinationChoice.Album(album)) })
            }
        }
    }
}

@Composable
private fun ModeOption(selected: Boolean, enabled: Boolean, title: String, hint: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = ImagoSpacing.Sm, vertical = ImagoSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) ImagoUi.colors.text else ImagoUi.colors.disabledText, style = MaterialTheme.typography.bodyMedium)
            Text(hint, color = ImagoUi.colors.secondaryText, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private enum class DestinationKind(val label: org.jetbrains.compose.resources.StringResource) {
    LIBRARY(Res.string.library_import_to_library),
    ALBUM(Res.string.library_import_to_album),
    NEW_ALBUM(Res.string.library_import_to_new_album),
}

private val DestinationChoice.kind: DestinationKind
    get() = when (this) {
        DestinationChoice.Library -> DestinationKind.LIBRARY
        is DestinationChoice.Album -> DestinationKind.ALBUM
        is DestinationChoice.NewAlbum -> DestinationKind.NEW_ALBUM
    }

private fun isVideoName(name: String) = name.substringAfterLast('.', "").lowercase() in setOf("mp4", "mov", "m4v", "avi", "mts", "m2ts", "3gp", "mkv", "webm")

/** Sizes in decimal units, as cards and disks are sold. */
internal fun formatBytes(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1000 && unit < units.lastIndex) {
        value /= 1000
        unit++
    }
    return if (unit == 0) "$bytes B" else String.format(java.util.Locale.getDefault(), "%.1f %s", value, units[unit])
}

/** The files by day, in the order chosen: the days, and the files within each day. */
internal fun importDays(files: List<ImportFileUi>, newestFirst: Boolean): Map<LocalDate, List<ImportFileUi>> {
    val byDay = files.sortedWith(compareBy<ImportFileUi> { it.file.capturedAt }.thenBy { it.file.fileName }).groupBy { it.day }
    val order = if (newestFirst) byDay.keys.sortedDescending() else byDay.keys.sorted()
    return order.associateWith { day -> byDay.getValue(day).let { if (newestFirst) it.reversed() else it } }
}
