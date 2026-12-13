package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiEditAction
import com.example.model.StudioBackgroundPreset
import com.example.ui.theme.LensaAiTeal
import com.example.ui.theme.LensaAmber
import com.example.ui.theme.LensaBlack
import com.example.ui.theme.LensaRecordRed
import com.example.ui.theme.LensaSurface
import com.example.ui.theme.LensaSurfaceElevated
import com.example.ui.theme.LensaSurfaceGlass
import com.example.ui.theme.LensaTextPrimary
import com.example.ui.theme.LensaTextSecondary

@Composable
fun AiEditorScreen(
    state: CameraUiState,
    onClose: () -> Unit,
    onPickPhoto: (android.net.Uri) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveCopy: () -> Unit,
    onRunAiEdit: (AiEditAction, String, List<List<Pair<Float, Float>>>) -> Unit,
    onRunBackgroundStudio: (StudioBackgroundPreset, String) -> Unit,
    onCancelAi: () -> Unit,
    onGrantConsent: () -> Unit,
    onDismissConsent: () -> Unit
) {
    BackHandler { onClose() }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) onPickPhoto(uri) }
    )

    var editorTab by remember { mutableIntStateOf(0) } // 0 = Editor AI, 1 = Studio Latar
    var brushActive by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var customPrompt by remember { mutableStateOf("") }
    var selectedAction by remember { mutableStateOf(AiEditAction.REMOVE_OBJECT) }
    var selectedBgPreset by remember { mutableStateOf(StudioBackgroundPreset.PROFESSIONAL_STUDIO) }

    val brushStrokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    val activeStroke = remember { mutableStateListOf<Pair<Float, Float>>() }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    val originalBitmap: Bitmap? = state.editorUndoStack.firstOrNull() ?: state.editorCurrentBitmap
    val displayBitmap: Bitmap? = if (isComparingOriginal) originalBitmap else state.editorCurrentBitmap

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LensaBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top minimal toolbar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("editor_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = LensaTextPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("editor_pick_photo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = stringResource(R.string.cd_pick_photo),
                            tint = LensaTextPrimary
                        )
                    }

                    IconButton(
                        onClick = onUndo,
                        enabled = state.editorUndoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(R.string.cd_undo),
                            tint = if (state.editorUndoStack.isNotEmpty()) LensaTextPrimary else LensaTextSecondary.copy(alpha = 0.35f)
                        )
                    }

                    IconButton(
                        onClick = onRedo,
                        enabled = state.editorRedoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_redo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = stringResource(R.string.cd_redo),
                            tint = if (state.editorRedoStack.isNotEmpty()) LensaTextPrimary else LensaTextSecondary.copy(alpha = 0.35f)
                        )
                    }

                    // Hold-to-compare Before/After
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        isComparingOriginal = true
                                        tryAwaitRelease()
                                        isComparingOriginal = false
                                    }
                                )
                            }
                            .testTag("editor_compare_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Compare,
                            contentDescription = stringResource(R.string.cd_compare),
                            tint = if (isComparingOriginal) LensaAmber else LensaTextPrimary
                        )
                    }

                    IconButton(
                        onClick = onSaveCopy,
                        enabled = state.editorCurrentBitmap != null,
                        modifier = Modifier.testTag("editor_save_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.cd_save),
                            tint = LensaAmber
                        )
                    }
                }
            }

            // Center Photo + Optional Brush Mask Overlay
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                if (displayBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(brushActive) {
                                if (brushActive) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            activeStroke.clear()
                                            activeStroke.add(
                                                (offset.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f) to
                                                    (offset.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            )
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activeStroke.add(
                                                (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f) to
                                                    (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            )
                                        },
                                        onDragEnd = {
                                            if (activeStroke.size >= 2) {
                                                brushStrokes.add(activeStroke.toList())
                                            }
                                            activeStroke.clear()
                                        }
                                    )
                                }
                            }
                    ) {
                        Image(
                            bitmap = displayBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (brushActive || brushStrokes.isNotEmpty()) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val drawStrokeList: (List<Pair<Float, Float>>) -> Unit = { pts ->
                                    if (pts.size >= 2) {
                                        val path = Path()
                                        path.moveTo(pts.first().first * size.width, pts.first().second * size.height)
                                        for (i in 1 until pts.size) {
                                            path.lineTo(pts[i].first * size.width, pts[i].second * size.height)
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color(0x99FF2D95),
                                            style = Stroke(
                                                width = 22.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }
                                }
                                brushStrokes.forEach(drawStrokeList)
                                if (activeStroke.isNotEmpty()) drawStrokeList(activeStroke)
                            }
                        }
                    }
                }

                // Loading Indicator + Cancel
                if (state.aiEditorState is AiEditorUiState.Loading) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(LensaSurfaceGlass)
                            .padding(20.dp)
                    ) {
                        CircularProgressIndicator(color = LensaAmber)
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(
                            onClick = onCancelAi,
                            modifier = Modifier.testTag("editor_cancel_ai_btn")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = LensaRecordRed)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.cd_cancel), color = LensaRecordRed)
                        }
                    }
                }

                // Error Display (Real error propagation)
                if (state.aiEditorState is AiEditorUiState.Error) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(LensaRecordRed.copy(alpha = 0.88f))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = state.aiEditorState.message,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Bottom AI Controls Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(LensaSurface)
                    .padding(top = 10.dp, bottom = 12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorTabButton(
                            icon = Icons.Filled.AutoFixHigh,
                            title = stringResource(R.string.editor_ai_title),
                            selected = editorTab == 0,
                            tag = "editor_tab_ai"
                        ) { editorTab = 0 }

                        EditorTabButton(
                            icon = Icons.Filled.Wallpaper,
                            title = stringResource(R.string.studio_bg_title),
                            selected = editorTab == 1,
                            tag = "editor_tab_bg"
                        ) { editorTab = 1 }
                    }

                    if (editorTab == 0) {
                        Row {
                            IconButton(
                                onClick = { brushActive = !brushActive },
                                modifier = Modifier.testTag("editor_brush_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Brush,
                                    contentDescription = "Kuas area",
                                    tint = if (brushActive) LensaAiTeal else LensaTextSecondary
                                )
                            }
                            if (brushStrokes.isNotEmpty()) {
                                IconButton(
                                    onClick = { brushStrokes.clear() },
                                    modifier = Modifier.testTag("editor_clear_brush_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteSweep,
                                        contentDescription = "Hapus kuas",
                                        tint = LensaTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (editorTab == 0) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(AiEditAction.entries) { action ->
                            val selected = action == selectedAction
                            Text(
                                text = action.label,
                                color = if (selected) Color.Black else LensaTextPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) LensaAmber else LensaSurfaceElevated)
                                    .clickable { selectedAction = action }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("ai_action_${action.name.lowercase()}")
                            )
                        }
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(StudioBackgroundPreset.entries) { preset ->
                            val selected = preset == selectedBgPreset
                            Text(
                                text = preset.label,
                                color = if (selected) Color.Black else LensaTextPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) LensaAiTeal else LensaSurfaceElevated)
                                    .clickable { selectedBgPreset = preset }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("bg_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Detail input + Execute button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    val needsPrompt = (editorTab == 0 && selectedAction in setOf(
                        AiEditAction.ADD_OBJECT,
                        AiEditAction.CHANGE_HAIR,
                        AiEditAction.CHANGE_OUTFIT,
                        AiEditAction.REPLACE_BG
                    )) || (editorTab == 1 && selectedBgPreset == StudioBackgroundPreset.CUSTOM)

                    if (needsPrompt) {
                        OutlinedTextField(
                            value = customPrompt,
                            onValueChange = { customPrompt = it },
                            singleLine = true,
                            placeholder = {
                                Text("Detail...", color = LensaTextSecondary, style = MaterialTheme.typography.bodyMedium)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LensaAmber,
                                unfocusedBorderColor = LensaTextSecondary.copy(alpha = 0.4f),
                                focusedTextColor = LensaTextPrimary,
                                unfocusedTextColor = LensaTextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                                .testTag("editor_prompt_input")
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Button(
                        onClick = {
                            if (editorTab == 0) {
                                onRunAiEdit(selectedAction, customPrompt, brushStrokes.toList())
                                brushStrokes.clear()
                            } else {
                                onRunBackgroundStudio(selectedBgPreset, customPrompt)
                            }
                        },
                        enabled = state.aiEditorState !is AiEditorUiState.Loading && state.editorCurrentBitmap != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LensaAmber,
                            contentColor = Color.Black
                        ),
                        shape = CircleShape,
                        modifier = Modifier.testTag("editor_apply_ai_btn")
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Terapkan", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // One-time Cloud AI Consent Dialog
        if (state.showConsentDialog) {
            AlertDialog(
                onDismissRequest = onDismissConsent,
                containerColor = LensaSurface,
                title = {
                    Text(
                        text = stringResource(R.string.ai_consent_title),
                        color = LensaTextPrimary
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.ai_consent_body),
                        color = LensaTextSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = onGrantConsent,
                        modifier = Modifier.testTag("consent_allow_btn")
                    ) {
                        Text(stringResource(R.string.ai_consent_allow), color = LensaAmber)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismissConsent,
                        modifier = Modifier.testTag("consent_decline_btn")
                    ) {
                        Text(stringResource(R.string.ai_consent_decline), color = LensaTextSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun EditorTabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) LensaAmber else LensaSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (selected) Color.Black else LensaTextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            color = if (selected) Color.Black else LensaTextPrimary,
            style = MaterialTheme.typography.labelMedium
        )
    }
}
