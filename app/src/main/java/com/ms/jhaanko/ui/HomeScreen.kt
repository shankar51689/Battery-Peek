package com.ms.jhaanko.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ms.jhaanko.R
import com.ms.jhaanko.autoadjust.AutoAdjustState
import com.ms.jhaanko.data.PeekSettings
import com.ms.jhaanko.peek.CharacterId
import com.ms.jhaanko.peek.PeekCharacter
import com.ms.jhaanko.peek.Festival
import com.ms.jhaanko.peek.PeekStyle
import com.ms.jhaanko.peek.builtInCharacter
import com.ms.jhaanko.photo.SavedCharacter
import java.time.LocalDate
import kotlinx.coroutines.delay

@Composable
fun HomeRoute(
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
    photoViewModel: PhotoCharacterViewModel = viewModel(factory = PhotoCharacterViewModel.Factory),
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tuning by viewModel.tuning.collectAsStateWithLifecycle()
    val autoAdjust by viewModel.autoAdjust.collectAsStateWithLifecycle()
    val savedCharacters by viewModel.savedCharacters.collectAsStateWithLifecycle()
    val photoStep by photoViewModel.step.collectAsStateWithLifecycle()
    var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var today by remember { mutableStateOf(LocalDate.now()) }

    // The permission is granted on a system screen, so check again every time we come back.
    LifecycleResumeEffect(Unit) {
        canDraw = Settings.canDrawOverlays(context)
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(settings != null, canDraw) { viewModel.syncService(canDraw) }
    LifecycleStartEffect(Unit) {
        onStopOrDispose { viewModel.setTuning(false) }
    }

    // The service works without this permission too; only its notification stays hidden.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.setEnabled(true) }

    val captureConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onCaptureConsent(result.resultCode, result.data.takeIf { result.resultCode == Activity.RESULT_OK })
    }
    LaunchedEffect(autoAdjust) {
        if (autoAdjust == AutoAdjustState.DONE) {
            // Show the result straight away, once the plain screen is gone.
            delay(400)
            viewModel.showNow()
        }
    }

    // The system photo picker hands over just the chosen photo, so no gallery permission is needed.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoViewModel.onPicked(uri)
    }
    val pickPhoto = {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val current = settings ?: return
    // Saved characters load a moment later than the settings; look the choice up again when they do.
    val character = remember(current.characterKey, savedCharacters) { viewModel.resolve(current.characterKey) }
    val savedCharacter = savedCharacters.find { it.key == current.characterKey }
    val festival = current.festival(today)
    val palette = Palette.of(current.characterKey, festival)

    // The home screen is as colourful as its character; everything that covers it follows the system theme.
    val covered = photoStep != PhotoStep.Closed || autoAdjust == AutoAdjustState.RUNNING
    StatusBarIcons(dark = if (covered) !isSystemInDarkTheme() else palette.onStage == Ink)

    var openSettings by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    LaunchedEffect(autoAdjust) {
        // Back to where auto adjust was started, which now tells what to do instead.
        if (autoAdjust == AutoAdjustState.FAILED) openSettings = SettingsSection.POSITION
    }

    JhaankoTheme(palette) {
        Box(Modifier.fillMaxSize()) {
            HomeScreen(
                settings = current.copy(styles = current.stylesOn(festival)),
                festival = festival,
                palette = palette,
                character = character,
                name = savedCharacter?.name
                    ?: (CharacterId.entries.find { it.name == current.characterKey } ?: CharacterId.BILLU).displayName,
                savedCharacters = savedCharacters,
                onAddCharacter = pickPhoto,
                onDeleteCharacter = viewModel::deleteCharacter,
                tuning = tuning,
                canDraw = canDraw,
                onGrantPermission = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)),
                    )
                },
                onEnabledChange = { on ->
                    if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        // Calls back at once if it was already answered.
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.setEnabled(on)
                    }
                },
                onShowNow = viewModel::showNow,
                onOpenSettings = { openSettings = it },
                onToggleStyle = viewModel::toggleStyle,
                onSelectCharacter = { key -> viewModel.update { it.copy(characterKey = key) } },
            )
            openSettings?.let { section ->
                SettingsSheet(
                    section = section,
                    settings = current,
                    tuning = tuning,
                    autoAdjust = autoAdjust,
                    onDismiss = {
                        openSettings = null
                        viewModel.setTuning(false)
                    },
                    onAutoAdjust = {
                        // The sheet would cover the plain screen that auto adjust needs.
                        openSettings = null
                        viewModel.beginAutoAdjust()
                        captureConsent.launch(context.screenCaptureIntent())
                    },
                    onTuningChange = viewModel::setTuning,
                    onPositionChange = viewModel::updatePosition,
                    onChange = viewModel::update,
                )
            }
            PhotoCharacterScreen(photoStep, current, photoViewModel, onPickAnother = pickPhoto)
            if (autoAdjust == AutoAdjustState.RUNNING) {
                BackHandler(onBack = viewModel::cancelAutoAdjust)
                PlainScreen()
            }
        }
    }
}

@Composable
private fun StatusBarIcons(dark: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = dark }
}

private fun Context.screenCaptureIntent(): Intent {
    val manager = getSystemService(MediaProjectionManager::class.java)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        // "A single app" would leave the status bar out of the picture, so ask for the whole screen only.
        manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
    } else {
        manager.createScreenCaptureIntent()
    }
}

/** One flat colour behind the status bar makes the battery icon easy to tell apart. */
@Composable
private fun PlainScreen() {
    val dark = isSystemInDarkTheme()
    Surface(
        color = if (dark) Color.Black else Color.White,
        contentColor = if (dark) Color.White else Color.Black,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.auto_adjust_running), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Colourful stage on top, controls on a sheet below it. Scrolls only when the phone is too short for both. */
@Composable
private fun HomeScreen(
    settings: PeekSettings,
    festival: Festival?,
    palette: Palette,
    character: PeekCharacter,
    name: String,
    savedCharacters: List<SavedCharacter>,
    onAddCharacter: () -> Unit,
    onDeleteCharacter: (SavedCharacter) -> Unit,
    tuning: Boolean,
    canDraw: Boolean,
    onGrantPermission: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onShowNow: () -> Unit,
    onOpenSettings: (SettingsSection) -> Unit,
    onToggleStyle: (PeekStyle) -> Unit,
    onSelectCharacter: (String) -> Unit,
) {
    val stageColor by animateColorAsState(palette.stage, label = "stage")
    val discColor by animateColorAsState(palette.disc, label = "disc")
    // Play a gesture right after it was switched on.
    var lastAdded by remember { mutableStateOf<PeekStyle?>(null) }

    val room = rememberRoomAbove(settings)

    BoxWithConstraints(Modifier.fillMaxSize().background(stageColor)) {
        val screenHeight = constraints.maxHeight
        Layout(
            content = {
                Stage(name, character, settings, lastAdded, room, festival, discColor, palette.onStage, canDraw, onEnabledChange)
                Surface(shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(top = 14.dp, bottom = 16.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle(stringResource(R.string.section_character), Modifier.weight(1f))
                            savedCharacters.find { it.key == settings.characterKey }?.let { DeleteCharacterButton(it, onDeleteCharacter) }
                        }
                        CharacterPicker(settings.characterKey, savedCharacters, festival, onSelectCharacter, onAddCharacter)
                        SectionTitle(stringResource(R.string.section_style), Modifier.padding(start = 20.dp, top = 12.dp))
                        GesturePicker(character, settings.styles, room, festival, palette) { style ->
                            if (style !in settings.styles) lastAdded = style
                            onToggleStyle(style)
                        }
                        if (canDraw) {
                            Dock(showEnabled = settings.enabled && !tuning, onShowNow, onOpenSettings)
                        } else {
                            PermissionCard(onGrantPermission)
                        }
                    }
                }
            },
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) { (stage, sheet), limits ->
            val sheetPart = sheet.measure(limits.copy(minHeight = 0))
            val stageHeight = maxOf(screenHeight - sheetPart.height, 360.dp.roundToPx())
            val stagePart = stage.measure(Constraints.fixed(limits.maxWidth, stageHeight))
            layout(limits.maxWidth, stageHeight + sheetPart.height) {
                stagePart.place(0, 0)
                sheetPart.place(0, stageHeight)
            }
        }
    }
}

@Composable
private fun Stage(
    name: String,
    character: PeekCharacter,
    settings: PeekSettings,
    startWith: PeekStyle?,
    room: Float,
    festival: Festival?,
    disc: Color,
    onStage: Color,
    canDraw: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .clipToBounds()
            .drawBehind {
                val radius = maxOf(size.width * 0.58f, 215.dp.toPx())
                drawCircle(disc, radius, Offset(center.x, size.height * 0.3f + radius))
            }
            .festivalBackdrop(festival)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        val largestName = minOf(108.dp, maxHeight * 0.2f)
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp).heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = onStage,
                    modifier = Modifier.weight(1f),
                )
                if (canDraw) {
                    val label = stringResource(R.string.enable_title)
                    Row(
                        Modifier
                            .toggleable(settings.enabled, role = Role.Switch, onValueChange = onEnabledChange)
                            .semantics { contentDescription = label }
                            .minimumInteractiveComponentSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(if (settings.enabled) R.string.on else R.string.off),
                            style = MaterialTheme.typography.titleMedium,
                            color = onStage,
                        )
                        AppSwitch(settings.enabled)
                    }
                }
            }
            BigName(name, largestName)
            GestureStage(character, settings, startWith, room, festival, Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp))
        }
    }
}

/** As large as the width and [largest] allow. Decoration as much as text, so it ignores the font size setting. */
@Composable
private fun BigName(name: String, largest: Dp) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val style = MaterialTheme.typography.headlineLarge.copy(
            color = Color.White,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        )
        val size = remember(name, constraints.maxWidth, density, style, largest) {
            val sample = measurer.measure(name, style.copy(fontSize = with(density) { 100.dp.toSp() }, letterSpacing = (-0.02).em), maxLines = 1, softWrap = false).size.width
            val fitting = 100f * constraints.maxWidth / sample.coerceAtLeast(1)
            (fitting * 0.98f).coerceIn(30f, largest.value.coerceAtLeast(30f))
        }
        val textSize = with(density) { size.dp.toSp() }
        Text(
            name,
            style = style.copy(fontSize = textSize, lineHeight = textSize * 1.05f, letterSpacing = (-0.02).em),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .semantics { heading() }
                // The font keeps room for Devanagari marks above and below, which would push the character down.
                .layout { text, limits ->
                    val placed = text.measure(limits.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                    val height = minOf(placed.height, (size.dp * 0.95f).roundToPx())
                    layout(placed.width, height) { placed.place(0, (height - placed.height) / 2) }
                },
        )
    }
}

private val PeekStyle.label: Int
    get() = when (this) {
        PeekStyle.GIFT -> R.string.style_gift
        PeekStyle.PARTY -> R.string.style_party
        PeekStyle.WAVE -> R.string.style_wave
        PeekStyle.DANCE -> R.string.style_dance
        PeekStyle.SLEEP -> R.string.style_sleep
        PeekStyle.SWING -> R.string.style_swing
        PeekStyle.HUG -> R.string.style_hug
        PeekStyle.RUN -> R.string.style_run
        PeekStyle.SIT -> R.string.style_sit
        PeekStyle.TOP -> R.string.style_top
        PeekStyle.SIDE -> R.string.style_side
        PeekStyle.HANG -> R.string.style_hang
    }

@Composable
private fun Dock(showEnabled: Boolean, onShowNow: () -> Unit, onOpenSettings: (SettingsSection) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigButton(stringResource(R.string.show_now), onShowNow, Modifier.weight(1f), showEnabled)
        RoundButton(stringResource(R.string.section_when), { onOpenSettings(SettingsSection.WHEN) }) { ClockIcon() }
        RoundButton(stringResource(R.string.section_position), { onOpenSettings(SettingsSection.POSITION) }) { BatteryIcon() }
    }
}

@Composable
private fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.heightIn(min = 56.dp), enabled) {
        Text(text, style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp))
    }
}

@Composable
private fun RoundButton(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.size(56.dp).semantics { contentDescription = label },
    ) { icon() }
}

@Composable
private fun PermissionCard(onGrant: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.permission_body), style = MaterialTheme.typography.bodyMedium)
            BigButton(stringResource(R.string.permission_button), onGrant, Modifier.fillMaxWidth())
        }
    }
}

private val CHARACTER_BUTTON = 66.dp
private val CHARACTER_GAP = 6.dp

@Composable
private fun CharacterPicker(
    selectedKey: String,
    saved: List<SavedCharacter>,
    festival: Festival?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
) {
    var explaining by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val step = with(LocalDensity.current) { (CHARACTER_BUTTON + CHARACTER_GAP).roundToPx() }
    LaunchedEffect(saved.size) {
        // Show the chosen character when the app opens or a new one was made, with its neighbour before it.
        val keys = saved.asReversed().map { it.key } + CharacterId.entries.map { it.name }
        val index = keys.indexOf(selectedKey)
        if (index >= 0) scroll.scrollTo(if (index < 3) 0 else index * step)
    }
    Row(
        Modifier.horizontalScroll(scroll).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(CHARACTER_GAP),
    ) {
        val add = stringResource(R.string.photo_add)
        Box(
            Modifier
                .padding(4.dp)
                .size(58.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Button) { explaining = true }
                .semantics { contentDescription = add },
            contentAlignment = Alignment.Center,
        ) { PlusIcon() }
        // Newest first, next to the button that made it.
        saved.asReversed().forEach { entry ->
            CharacterButton(entry.name, entry.key, entry.character, entry.key == selectedKey, festival, onSelect)
        }
        CharacterId.entries.forEach { id ->
            CharacterButton(id.displayName, id.name, builtInCharacter(id), id.name == selectedKey, festival, onSelect)
        }
    }
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(R.string.photo_add)) },
            text = { Text(stringResource(R.string.photo_tip)) },
            confirmButton = {
                Button(
                    onClick = {
                        explaining = false
                        onAdd()
                    },
                ) { Text(stringResource(R.string.photo_choose)) }
            },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun CharacterButton(
    name: String, key: String, character: PeekCharacter, selected: Boolean, festival: Festival?, onSelect: (String) -> Unit,
) {
    Box(
        Modifier
            .size(CHARACTER_BUTTON)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton) { onSelect(key) }
            .semantics { contentDescription = name }
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
            .padding(if (selected) 6.dp else 4.dp)
            .background(Palette.of(key).stage, CircleShape),
        contentAlignment = Alignment.Center,
    ) { CharacterPortrait(character, festival, Modifier.size(42.dp)) }
}

@Composable
private fun GesturePicker(character: PeekCharacter, chosen: Set<PeekStyle>, room: Float, festival: Festival?, palette: Palette, onToggle: (PeekStyle) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PeekStyle.entries.filter { it.festival == null || it.festival == festival }.forEach { style ->
            val selected = style in chosen
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier
                    .width(82.dp)
                    .clip(shape)
                    .toggleable(selected, role = Role.Checkbox) { onToggle(style) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(82.dp, 76.dp)
                        .background(if (selected) palette.stage else palette.disc.copy(alpha = 0.55f), shape)
                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                        .padding(5.dp),
                ) {
                    GesturePicture(character, style, room, festival, Modifier.fillMaxSize())
                    if (selected) CheckBadge(Modifier.align(Alignment.TopEnd))
                }
                Text(
                    stringResource(style.label),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun DeleteCharacterButton(character: SavedCharacter, onDelete: (SavedCharacter) -> Unit) {
    var asking by remember(character.id) { mutableStateOf(false) }
    TextButton(
        onClick = { asking = true },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) { Text(stringResource(R.string.photo_delete, character.name), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.photo_delete_title, character.name)) },
            text = { Text(stringResource(R.string.photo_delete_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        asking = false
                        onDelete(character)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(stringResource(R.string.photo_delete_confirm)) }
            },
            dismissButton = { OutlinedButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
