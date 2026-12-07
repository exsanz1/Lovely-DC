package com.ldrwidget.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ldrwidget.app.ui.theme.LdrMotion
import com.ldrwidget.app.ui.theme.LdrRadius
import com.ldrwidget.app.ui.theme.LdrSpacing
import com.ldrwidget.app.ui.theme.LdrTheme

/**
 * Cute signature mark: two dots joined by a gentle curved thread with a tiny heart resting on top.
 * When `paired` is false, the thread is dashed and the second dot is a hollow waiting ring.
 */
@Composable
fun TwoDotConnectionMark(
    modifier: Modifier = Modifier,
    paired: Boolean = true,
    width: Dp = 36.dp,
    dotSize: Dp = 6.dp,
) {
    val colors = LdrTheme.colors
    Canvas(modifier = modifier.size(width = width, height = dotSize + 10.dp)) {
        val r = dotSize.toPx() / 2f
        val baseY = size.height - r - 1.dp.toPx()
        val leftX = r + 1.dp.toPx()
        val rightX = size.width - r - 1.dp.toPx()
        val midX = size.width / 2f
        val archY = 2.dp.toPx()

        // Gentle arched thread connecting the two dots
        val threadPath = Path().apply {
            moveTo(leftX + r, baseY)
            quadraticTo(midX, archY, rightX - r, baseY)
        }
        drawPath(
            path = threadPath,
            color = colors.hairlineStrong,
            style = Stroke(
                width = 1.2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = if (paired) null else PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
            ),
        )

        // Left dot (you)
        drawCircle(
            color = colors.textPrimary,
            radius = r,
            center = Offset(leftX, baseY),
        )

        // Right dot (partner)
        if (paired) {
            drawCircle(
                color = colors.accent,
                radius = r,
                center = Offset(rightX, baseY),
            )
            // Tiny solid heart perched neatly at the center of the arc
            drawTinyHeart(
                center = Offset(midX, archY + 3.dp.toPx()),
                sizePx = (dotSize.toPx() * 1.15f).coerceAtLeast(5.dp.toPx()),
                color = colors.accent,
                filled = true,
            )
        } else {
            drawCircle(
                color = colors.accent,
                radius = r - 0.75.dp.toPx(),
                center = Offset(rightX, baseY),
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawTinyHeart(
                center = Offset(midX, archY + 3.dp.toPx()),
                sizePx = (dotSize.toPx() * 1.1f).coerceAtLeast(5.dp.toPx()),
                color = colors.accent,
                filled = false,
            )
        }
    }
}

/**
 * Handcrafted pastel washi-tape strip that gently pins the top edge of the Polaroid print.
 */
@Composable
fun WashiTapeStrip(
    modifier: Modifier = Modifier,
) {
    val colors = LdrTheme.colors
    Box(
        modifier = modifier
            .rotate(-2.5f)
            .size(width = 56.dp, height = 16.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.washiTape)
            .border(BorderStroke(0.5.dp, colors.hairline), RoundedCornerShape(3.dp)),
    )
}

/**
 * Cute subtle dashed divider used inside the couple pairing ticket card.
 */
@Composable
fun DashedTicketDivider(
    modifier: Modifier = Modifier,
) {
    val lineColor = LdrTheme.colors.hairlineStrong
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        drawLine(
            color = lineColor,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
        )
    }
}

/**
 * Cute minimalist hand-drawn love envelope & heart illustration for the empty photo frame.
 */
@Composable
fun CuteEmptyEnvelopeArt(
    modifier: Modifier = Modifier,
) {
    val colors = LdrTheme.colors
    Canvas(modifier = modifier.size(width = 96.dp, height = 72.dp)) {
        val envW = 64.dp.toPx()
        val envH = 44.dp.toPx()
        val left = (size.width - envW) / 2f
        val top = size.height - envH - 4.dp.toPx()

        // Envelope body
        drawRoundRect(
            color = colors.surface,
            topLeft = Offset(left, top),
            size = Size(envW, envH),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        )
        drawRoundRect(
            color = colors.hairlineStrong,
            topLeft = Offset(left, top),
            size = Size(envW, envH),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
            style = Stroke(width = 1.4.dp.toPx()),
        )

        // Envelope flap V-fold
        val flap = Path().apply {
            moveTo(left + 4.dp.toPx(), top + 4.dp.toPx())
            lineTo(left + envW / 2f, top + envH * 0.56f)
            lineTo(left + envW - 4.dp.toPx(), top + 4.dp.toPx())
        }
        drawPath(
            path = flap,
            color = colors.hairlineStrong,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Wax-seal heart on the flap tip
        drawTinyHeart(
            center = Offset(left + envW / 2f, top + envH * 0.54f),
            sizePx = 11.dp.toPx(),
            color = colors.accent,
            filled = true,
        )

        // Two tiny floating sparkle-hearts drifting up quietly
        drawTinyHeart(
            center = Offset(left + envW * 0.72f, top - 8.dp.toPx()),
            sizePx = 7.dp.toPx(),
            color = colors.accent.copy(alpha = 0.6f),
            filled = true,
        )
        drawTinyHeart(
            center = Offset(left + envW * 0.36f, top - 13.dp.toPx()),
            sizePx = 5.5.dp.toPx(),
            color = colors.accent.copy(alpha = 0.4f),
            filled = false,
        )
    }
}

private fun DrawScope.drawTinyHeart(
    center: Offset,
    sizePx: Float,
    color: Color,
    filled: Boolean,
) {
    val w = sizePx
    val h = sizePx * 0.92f
    val topY = center.y - h * 0.45f
    val path = Path().apply {
        moveTo(center.x, topY + h * 0.30f)
        cubicTo(
            center.x - w * 0.50f, topY - h * 0.15f,
            center.x - w * 0.65f, topY + h * 0.55f,
            center.x, topY + h,
        )
        cubicTo(
            center.x + w * 0.65f, topY + h * 0.55f,
            center.x + w * 0.50f, topY - h * 0.15f,
            center.x, topY + h * 0.30f,
        )
        close()
    }
    if (filled) {
        drawPath(path = path, color = color)
    } else {
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round),
        )
    }
}

/**
 * Subtle tactile press scale (0.98) using the single ease-out curve.
 */
fun Modifier.tactilePress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.98f else 1f,
        animationSpec = tween(durationMillis = LdrMotion.FAST_MS, easing = LdrMotion.easeOut),
        label = "tactileScale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun LdrPanel(
    modifier: Modifier = Modifier,
    padding: Dp = LdrSpacing.lg,
    backgroundColor: Color = LdrTheme.colors.surface,
    radius: Dp = LdrRadius.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LdrTheme.colors
    val shape = RoundedCornerShape(radius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor)
            .border(BorderStroke(1.dp, colors.hairline), shape)
            .padding(padding),
        content = content,
    )
}

@Composable
fun LdrPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 48.dp,
    containerColor: Color = LdrTheme.colors.primaryFill,
    contentColor: Color = LdrTheme.colors.onPrimaryFill,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(LdrRadius.control)
    val effectiveEnabled = enabled && !loading
    val bg = if (effectiveEnabled) containerColor else containerColor.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            .height(height)
            .tactilePress(interactionSource, effectiveEnabled)
            .clip(shape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = effectiveEnabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = LdrSpacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = contentColor,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@Composable
fun LdrSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 48.dp,
    containerColor: Color = LdrTheme.colors.raised,
    contentColor: Color = LdrTheme.colors.textPrimary,
    borderColor: Color = LdrTheme.colors.hairline,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(LdrRadius.control)
    val effectiveEnabled = enabled && !loading

    Box(
        modifier = modifier
            .height(height)
            .tactilePress(interactionSource, effectiveEnabled)
            .clip(shape)
            .background(if (effectiveEnabled) containerColor else containerColor.copy(alpha = 0.5f))
            .border(BorderStroke(1.dp, borderColor), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = effectiveEnabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = LdrSpacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        val fg = if (effectiveEnabled) contentColor else contentColor.copy(alpha = 0.45f)
        CompositionLocalProvider(LocalContentColor provides fg) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = fg,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@Composable
fun LdrTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = LdrTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        supportingText = supportingText,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(LdrRadius.control),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.hairlineStrong,
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.background,
            focusedLabelColor = colors.accent,
            unfocusedLabelColor = colors.textMuted,
            cursorColor = colors.accent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}
