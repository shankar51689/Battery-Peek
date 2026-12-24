package com.ms.jhaanko.ui

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ms.jhaanko.R
import com.ms.jhaanko.data.PeekSettings
import com.ms.jhaanko.peek.EyeLayout
import com.ms.jhaanko.peek.PeekRenderer
import com.ms.jhaanko.photo.CharacterMaker
import com.ms.jhaanko.photo.ManualCrop
import com.ms.jhaanko.photo.PhotoCharacter
import com.ms.jhaanko.photo.PhotoKind
import com.ms.jhaanko.photo.PhotoProblem
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Covers the home screen while a photo is being turned into a character. */
@Composable
fun PhotoCharacterScreen(
    step: PhotoStep,
    settings: PeekSettings,
    viewModel: PhotoCharacterViewModel,
    onPickAnother: () -> Unit,
) {
    if (step == PhotoStep.Closed) return
    BackHandler(onBack = viewModel::close)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                PhotoStep.Closed -> Unit
                is PhotoStep.Working -> Working(step.downloading, viewModel::close)
                is PhotoStep.Problem -> Problem(step.problem, onPickAnother, viewModel::openCrop, viewModel::close)
                is PhotoStep.Crop -> Crop(step.photo, viewModel::onCropped, viewModel::close)
                is PhotoStep.Edit -> Edit(step, settings, viewModel, onPickAnother)
            }
        }
    }
}

@Composable
private fun Working(downloading: Boolean, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            stringResource(if (downloading) R.string.photo_downloading else R.string.photo_working),
            textAlign = TextAlign.Center,
        )
        OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun Problem(problem: PhotoProblem, onPickAnother: () -> Unit, onCrop: () -> Unit, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.photo_problem_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(
                when (problem) {
                    PhotoProblem.UNREADABLE -> R.string.photo_problem_unreadable
                    PhotoProblem.FACE_TOO_SMALL -> R.string.photo_problem_small_face
                    PhotoProblem.NOTHING_FOUND -> R.string.photo_problem_nothing
                    PhotoProblem.NO_CUTOUT -> R.string.photo_problem_no_cutout
                },
            ),
            textAlign = TextAlign.Center,
        )
        Button(onClick = onPickAnother, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.photo_pick_another)) }
        if (problem != PhotoProblem.UNREADABLE) {
            OutlinedButton(onClick = onCrop, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.photo_crop_myself)) }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun Crop(photo: Bitmap, onDone: (ManualCrop) -> Unit, onCancel: () -> Unit) {
    var crop by remember(photo) { mutableStateOf(ManualCrop()) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }

    Text(stringResource(R.string.photo_crop_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.photo_crop_body))
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clipToBounds()
            .background(Color.Black)
            .pointerInput(photo) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newZoom = (crop.zoom * zoom).coerceIn(0.5f, 8f)
                    val applied = newZoom / crop.zoom
                    // Zoom around the fingers, not around the middle.
                    fun move(current: Float, finger: Float, drag: Float, length: Int): Float {
                        val focus = finger / length - 0.5f
                        return ((current - focus) * applied + focus + drag / length).coerceIn(-4f, 4f)
                    }
                    crop = ManualCrop(
                        zoom = newZoom,
                        panX = move(crop.panX, centroid.x, pan.x, size.width),
                        panY = move(crop.panY, centroid.y, pan.y, size.height),
                    )
                }
            },
    ) {
        val matrix = CharacterMaker.cropMatrix(photo.width, photo.height, crop, size.width.roundToInt())
        drawIntoCanvas { it.nativeCanvas.drawBitmap(photo, matrix, paint) }
        val half = Size(size.width * CharacterMaker.OVAL_HALF_WIDTH, size.height * CharacterMaker.OVAL_HALF_HEIGHT)
        val oval = Rect(center.x - half.width, center.y - half.height, center.x + half.width, center.y + half.height)
        val outside = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addOval(oval)
        }
        drawPath(outside, Color.Black.copy(alpha = 0.55f))
        drawOval(Color.White, oval.topLeft, oval.size, style = Stroke(3.dp.toPx()))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.cancel))
        }
        Button(onClick = { onDone(crop) }, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.photo_crop_done))
        }
    }
}

@Composable
private fun Edit(
    step: PhotoStep.Edit,
    settings: PeekSettings,
    viewModel: PhotoCharacterViewModel,
    onPickAnother: () -> Unit,
) {
    val defaultName = stringResource(R.string.photo_default_name)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(
                when (step.kind) {
                    PhotoKind.FACE -> R.string.photo_kind_face
                    PhotoKind.THING -> R.string.photo_kind_thing
                    PhotoKind.STICKER -> R.string.photo_kind_sticker
                    PhotoKind.MANUAL -> R.string.photo_kind_manual
                },
            ),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        if (step.blurry) {
            Text(stringResource(R.string.photo_blurry), color = MaterialTheme.colorScheme.error)
        }

        Text(stringResource(R.string.photo_real_size), style = MaterialTheme.typography.titleMedium)
        PeekPreview(step.character, settings)

        Text(stringResource(R.string.photo_eyes), style = MaterialTheme.typography.titleMedium)
        EyeEditor(step.character, viewModel::setEyes)
        LabeledSlider(
            label = stringResource(R.string.photo_eye_size),
            value = step.character.eyes.size,
            range = PhotoCharacter.EYE_SIZES,
        ) { size -> viewModel.setEyes { it.copy(size = size) } }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step.kind == PhotoKind.FACE) {
                OutlinedButton(onClick = viewModel::useWholeThing, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.photo_use_whole), textAlign = TextAlign.Center)
                }
            }
            OutlinedButton(onClick = viewModel::openCrop, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.photo_crop_myself), textAlign = TextAlign.Center)
            }
        }

        OutlinedTextField(
            value = step.name,
            onValueChange = viewModel::setName,
            label = { Text(stringResource(R.string.photo_name)) },
            placeholder = { Text(defaultName) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (step.saveFailed) {
            Text(stringResource(R.string.photo_save_failed), color = MaterialTheme.colorScheme.error)
        }
        Button(
            onClick = { viewModel.save(defaultName) },
            enabled = !step.saving,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.photo_save)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = viewModel::close, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.cancel))
            }
            OutlinedButton(onClick = onPickAnother, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.photo_pick_another))
            }
        }
    }
}

/** The character, large. Dragging moves whichever eye is closer to the finger. */
@Composable
private fun EyeEditor(character: PhotoCharacter, onChange: ((EyeLayout) -> EyeLayout) -> Unit) {
    val renderer = remember { PeekRenderer() }
    val eyes by rememberUpdatedState(character.eyes)
    val change by rememberUpdatedState(onChange)
    Canvas(
        Modifier
            .fillMaxWidth(0.8f)
            .aspectRatio(1f)
            .background(Palette.of("").stage, RoundedCornerShape(28.dp))
            .pointerInput(Unit) {
                var left = true
                detectDragGestures(
                    onDragStart = { start ->
                        val x = start.x * 100f / size.width
                        val y = start.y * 100f / size.height
                        left = hypot(x - eyes.leftX, y - eyes.leftY) <= hypot(x - eyes.rightX, y - eyes.rightY)
                    },
                ) { pointer, drag ->
                    pointer.consume()
                    val dx = drag.x * 100f / size.width
                    val dy = drag.y * 100f / size.height
                    change {
                        if (left) {
                            it.copy(leftX = it.leftX + dx, leftY = it.leftY + dy)
                        } else {
                            it.copy(rightX = it.rightX + dx, rightY = it.rightY + dy)
                        }
                    }
                }
            },
    ) {
        drawIntoCanvas { renderer.drawPortrait(it.nativeCanvas, size.width, character) }
    }
}
