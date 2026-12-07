package com.ldrwidget.app.ui.doodle

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ldrwidget.app.ui.components.LdrPrimaryButton
import com.ldrwidget.app.ui.components.LdrTextField
import com.ldrwidget.app.ui.theme.LdrRadius
import com.ldrwidget.app.ui.theme.LdrSpacing
import com.ldrwidget.app.ui.theme.LdrTheme
import com.ldrwidget.app.ui.theme.LdrType

private data class DoodleStroke(
    val points: List<Offset>,
    val color: Color,
    val strokeWidthPx: Float,
)

// Cute stationery ink & pastel palette aligned with Strawberry Milk world
private val ArchivalInkPalette = listOf(
    Color(0xFF2D2124), // Warm Cocoa Ink
    Color(0xFFC84B66), // Berry Rose
    Color(0xFFEA7D6E), // Soft Peach Coral
    Color(0xFFE5B84B), // Butter Yellow
    Color(0xFF6BAE8A), // Matcha Mint
    Color(0xFF6B9FD4), // Baby Sky Blue
    Color(0xFFA98BD1), // Lavender Milk
    Color(0xFFFFFFFF), // Cloud Chalk
)

private val BrushOptions = listOf(
    Triple("Tipis", 8f, 4.dp),
    Triple("Sedang", 16f, 8.dp),
    Triple("Tebal", 28f, 12.dp),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoodleCanvasScreen(
    isSending: Boolean,
    onNavigateBack: () -> Unit,
    onExportAndSend: (Bitmap, String) -> Unit,
) {
    val colors = LdrTheme.colors
    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    val activePoints = remember { mutableStateListOf<Offset>() }

    var selectedColor by remember { mutableStateOf(ArchivalInkPalette[1]) }
    var selectedStrokeWidth by remember { mutableFloatStateOf(BrushOptions[1].second) }
    var isDarkPaper by remember { mutableStateOf(false) }
    var caption by remember { mutableStateOf("") }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val paperColor = if (isDarkPaper) Color(0xFF201A1D) else Color(0xFFFFFCF9)
    val sheetShape = RoundedCornerShape(LdrRadius.card)

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.textPrimary,
                ),
                title = {
                    Text(
                        text = "Coretan",
                        style = LdrType.headerSerif,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, enabled = !isSending) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            isDarkPaper = !isDarkPaper
                            if (isDarkPaper && selectedColor == ArchivalInkPalette[0]) {
                                selectedColor = ArchivalInkPalette.last()
                            } else if (!isDarkPaper && selectedColor == ArchivalInkPalette.last()) {
                                selectedColor = ArchivalInkPalette[0]
                            }
                        },
                        enabled = !isSending,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Contrast,
                            contentDescription = "Ganti warna kertas",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                        enabled = strokes.isNotEmpty() && !isSending,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = "Urungkan",
                            tint = if (strokes.isNotEmpty()) colors.textSecondary else colors.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = { strokes.clear() },
                        enabled = strokes.isNotEmpty() && !isSending,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Bersihkan kanvas",
                            tint = if (strokes.isNotEmpty()) colors.textSecondary else colors.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = LdrSpacing.xl, vertical = LdrSpacing.md),
            verticalArrangement = Arrangement.spacedBy(LdrSpacing.lg),
        ) {
            // Tactile cotton / charcoal square drawing sheet (scales cleanly when keyboard opens)
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .align(Alignment.CenterHorizontally)
                    .clip(sheetShape)
                    .background(paperColor)
                    .border(BorderStroke(1.dp, colors.hairlineStrong), sheetShape)
                    .onSizeChanged { canvasSize = it },
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(selectedColor, selectedStrokeWidth) {
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    activePoints.clear()
                                    activePoints.add(startOffset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activePoints.add(change.position)
                                },
                                onDragEnd = {
                                    if (activePoints.isNotEmpty()) {
                                        strokes.add(
                                            DoodleStroke(
                                                points = activePoints.toList(),
                                                color = selectedColor,
                                                strokeWidthPx = selectedStrokeWidth,
                                            ),
                                        )
                                        activePoints.clear()
                                    }
                                },
                                onDragCancel = {
                                    activePoints.clear()
                                },
                            )
                        },
                ) {
                    strokes.forEach { stroke ->
                        drawSmoothStroke(stroke.points, stroke.color, stroke.strokeWidthPx)
                    }
                    if (activePoints.isNotEmpty()) {
                        drawSmoothStroke(activePoints, selectedColor, selectedStrokeWidth)
                    }
                }
            }

            // Archival ink swatches (uniform 32dp slots on 4dp grid; ring indicates selection)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArchivalInkPalette.forEach { color ->
                    val isSelected = color == selectedColor
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .then(
                                if (isSelected) {
                                    Modifier.border(BorderStroke(2.dp, colors.textPrimary), CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { selectedColor = color }
                            .padding(LdrSpacing.xs),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(color)
                                .border(BorderStroke(1.dp, colors.hairlineStrong), CircleShape),
                        )
                    }
                }
            }

            // Segmented brush thickness selector (outer 10dp - 4dp padding = 6dp inner)
            val outerBrushShape = RoundedCornerShape(LdrRadius.control)
            val innerBrushShape = RoundedCornerShape(LdrRadius.tag)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(outerBrushShape)
                    .background(colors.raised)
                    .border(BorderStroke(1.dp, colors.hairline), outerBrushShape)
                    .padding(LdrSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(LdrSpacing.xs),
            ) {
                BrushOptions.forEach { (label, widthPx, dotSize) ->
                    val isSelected = selectedStrokeWidth == widthPx
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(innerBrushShape)
                            .background(if (isSelected) colors.surface else colors.raised)
                            .then(
                                if (isSelected) {
                                    Modifier.border(BorderStroke(1.dp, colors.hairline), innerBrushShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { selectedStrokeWidth = widthPx },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm, Alignment.CenterHorizontally),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(if (isSelected) colors.textPrimary else colors.textMuted),
                        )
                        Text(
                            text = label,
                            style = LdrType.secondary,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        )
                    }
                }
            }

            LdrTextField(
                value = caption,
                onValueChange = { caption = it.take(40) },
                label = "Catatan coretan",
                enabled = !isSending,
                supportingText = {
                    Text(
                        text = "${caption.length}/40",
                        style = LdrType.metaMono,
                        color = colors.textMuted,
                    )
                },
            )

            LdrPrimaryButton(
                onClick = {
                    val exportBitmap = exportDoodleToBitmap(
                        strokes = strokes.toList(),
                        sourceSize = canvasSize,
                        backgroundColor = paperColor,
                        targetSizePx = 800,
                    )
                    onExportAndSend(exportBitmap, caption)
                },
                enabled = strokes.isNotEmpty() && !isSending && canvasSize.width > 0,
                loading = isSending,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Kirim coretan",
                    style = LdrType.body,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSmoothStroke(
    points: List<Offset>,
    color: Color,
    strokeWidthPx: Float,
) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        drawCircle(
            color = color,
            radius = strokeWidthPx / 2f,
            center = points.first(),
        )
        return
    }
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            quadraticTo(prev.x, prev.y, (prev.x + curr.x) / 2f, (prev.y + curr.y) / 2f)
        }
        lineTo(points.last().x, points.last().y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun exportDoodleToBitmap(
    strokes: List<DoodleStroke>,
    sourceSize: IntSize,
    backgroundColor: Color,
    targetSizePx: Int = 800,
): Bitmap {
    val bitmap = Bitmap.createBitmap(targetSizePx, targetSizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(backgroundColor.toArgb())

    val scaleX = if (sourceSize.width > 0) targetSizePx.toFloat() / sourceSize.width else 1f
    val scaleY = if (sourceSize.height > 0) targetSizePx.toFloat() / sourceSize.height else 1f
    val strokeScale = (scaleX + scaleY) / 2f

    strokes.forEach { stroke ->
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = stroke.color.toArgb()
            style = AndroidPaint.Style.STROKE
            strokeWidth = stroke.strokeWidthPx * strokeScale
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
        }

        if (stroke.points.size == 1) {
            paint.style = AndroidPaint.Style.FILL
            val pt = stroke.points.first()
            canvas.drawCircle(pt.x * scaleX, pt.y * scaleY, (stroke.strokeWidthPx * strokeScale) / 2f, paint)
        } else if (stroke.points.size > 1) {
            val path = AndroidPath().apply {
                val first = stroke.points.first()
                moveTo(first.x * scaleX, first.y * scaleY)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val curr = stroke.points[i]
                    quadTo(
                        prev.x * scaleX,
                        prev.y * scaleY,
                        ((prev.x + curr.x) / 2f) * scaleX,
                        ((prev.y + curr.y) / 2f) * scaleY,
                    )
                }
                val last = stroke.points.last()
                lineTo(last.x * scaleX, last.y * scaleY)
            }
            canvas.drawPath(path, paint)
        }
    }
    return bitmap
}
