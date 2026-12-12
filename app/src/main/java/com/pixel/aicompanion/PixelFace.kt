package com.pixel.aicompanion

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke

enum class PixelExpression(val label: String) {
    NEUTRAL("Neutral"),
    HAPPY("Happy"),
    CURIOUS("Curious"),
    SURPRISED("Surprised"),
    SAD("Sad"),
    CONFUSED("Confused"),
    THINKING("Thinking"),
    SLEEPY("Sleepy"),
    SPEAKING("Speaking")
}

@Composable
fun PixelFace(expression: PixelExpression, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pixelFace")
    val blink by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(110, delayMillis = 2800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blink"
    )
    val speakingMouth by transition.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(180),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speakingMouth"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val white = Color.White
        val eyeWidth = w * 0.17f
        val normalEyeHeight = h * 0.28f
        val eyeHeight = normalEyeHeight * blink.coerceAtLeast(0.06f)
        val leftX = w * 0.29f
        val rightX = w * 0.71f
        val eyeY = when (expression) {
            PixelExpression.SLEEPY -> h * 0.43f
            PixelExpression.SURPRISED -> h * 0.34f
            else -> h * 0.38f
        }

        val pupilSize = eyeWidth * 0.34f
        val pupilShift = when (expression) {
            PixelExpression.CURIOUS -> Offset(w * 0.025f, -h * 0.015f)
            PixelExpression.THINKING -> Offset(w * 0.035f, -h * 0.07f)
            PixelExpression.CONFUSED -> Offset(-w * 0.02f, 0f)
            PixelExpression.SAD -> Offset(0f, h * 0.025f)
            else -> Offset.Zero
        }
        val pupilY = if (expression == PixelExpression.SLEEPY) h * 0.025f else 0f

        drawRect(white, Offset(leftX - eyeWidth / 2, eyeY - eyeHeight / 2), Size(eyeWidth, eyeHeight))
        drawRect(white, Offset(rightX - eyeWidth / 2, eyeY - eyeHeight / 2), Size(eyeWidth, eyeHeight))

        drawRect(
            Color.Black,
            Offset(leftX - pupilSize / 2 + pupilShift.x, eyeY - pupilSize / 2 + pupilShift.y + pupilY),
            Size(pupilSize, pupilSize)
        )
        drawRect(
            Color.Black,
            Offset(rightX - pupilSize / 2 + pupilShift.x, eyeY - pupilSize / 2 + pupilShift.y + pupilY),
            Size(pupilSize, pupilSize)
        )

        val browY = eyeY - normalEyeHeight * 0.78f
        val browThickness = h * 0.035f
        when (expression) {
            PixelExpression.CURIOUS, PixelExpression.CONFUSED -> {
                drawLine(white, Offset(leftX - eyeWidth * 0.55f, browY), Offset(leftX + eyeWidth * 0.55f, browY - h * 0.07f), browThickness)
                drawLine(white, Offset(rightX - eyeWidth * 0.55f, browY - h * 0.035f), Offset(rightX + eyeWidth * 0.55f, browY - h * 0.035f), browThickness)
            }
            PixelExpression.SAD -> {
                drawLine(white, Offset(leftX - eyeWidth * 0.55f, browY - h * 0.04f), Offset(leftX + eyeWidth * 0.55f, browY + h * 0.025f), browThickness)
                drawLine(white, Offset(rightX - eyeWidth * 0.55f, browY + h * 0.025f), Offset(rightX + eyeWidth * 0.55f, browY - h * 0.04f), browThickness)
            }
            PixelExpression.SURPRISED -> {
                drawLine(white, Offset(leftX - eyeWidth * 0.5f, browY - h * 0.08f), Offset(leftX + eyeWidth * 0.5f, browY - h * 0.08f), browThickness)
                drawLine(white, Offset(rightX - eyeWidth * 0.5f, browY - h * 0.08f), Offset(rightX + eyeWidth * 0.5f, browY - h * 0.08f), browThickness)
            }
            PixelExpression.SLEEPY -> Unit
            else -> Unit
        }

        val mouthCenterX = w / 2f
        val mouthY = h * 0.79f
        val mouthHalfWidth = w * 0.085f
        val mouthThickness = h * 0.035f
        when (expression) {
            PixelExpression.HAPPY -> {
                val path = Path().apply {
                    moveTo(mouthCenterX - mouthHalfWidth, mouthY - h * 0.025f)
                    lineTo(mouthCenterX - mouthHalfWidth * 0.5f, mouthY + h * 0.045f)
                    lineTo(mouthCenterX, mouthY + h * 0.06f)
                    lineTo(mouthCenterX + mouthHalfWidth * 0.5f, mouthY + h * 0.045f)
                    lineTo(mouthCenterX + mouthHalfWidth, mouthY - h * 0.025f)
                }
                drawPath(path, white, style = Stroke(width = mouthThickness, cap = androidx.compose.ui.graphics.StrokeCap.Square))
            }
            PixelExpression.SAD -> {
                val path = Path().apply {
                    moveTo(mouthCenterX - mouthHalfWidth, mouthY + h * 0.035f)
                    lineTo(mouthCenterX - mouthHalfWidth * 0.5f, mouthY - h * 0.025f)
                    lineTo(mouthCenterX, mouthY - h * 0.04f)
                    lineTo(mouthCenterX + mouthHalfWidth * 0.5f, mouthY - h * 0.025f)
                    lineTo(mouthCenterX + mouthHalfWidth, mouthY + h * 0.035f)
                }
                drawPath(path, white, style = Stroke(width = mouthThickness))
            }
            PixelExpression.SURPRISED -> {
                val mouthSize = w * 0.075f
                drawRect(white, Offset(mouthCenterX - mouthSize / 2, mouthY - mouthSize / 2), Size(mouthSize, mouthSize), style = Stroke(width = mouthThickness))
            }
            PixelExpression.SPEAKING -> {
                val mouthHeight = h * (0.04f + speakingMouth * 0.12f)
                drawRect(white, Offset(mouthCenterX - mouthHalfWidth, mouthY - mouthHeight / 2), Size(mouthHalfWidth * 2, mouthHeight))
            }
            PixelExpression.SLEEPY -> {
                drawLine(white, Offset(mouthCenterX - mouthHalfWidth * 0.65f, mouthY), Offset(mouthCenterX + mouthHalfWidth * 0.65f, mouthY), mouthThickness)
            }
            PixelExpression.CONFUSED -> {
                drawLine(white, Offset(mouthCenterX - mouthHalfWidth, mouthY), Offset(mouthCenterX + mouthHalfWidth * 0.2f, mouthY - h * 0.025f), mouthThickness)
                drawLine(white, Offset(mouthCenterX + mouthHalfWidth * 0.2f, mouthY - h * 0.025f), Offset(mouthCenterX + mouthHalfWidth, mouthY + h * 0.015f), mouthThickness)
            }
            else -> {
                drawLine(white, Offset(mouthCenterX - mouthHalfWidth, mouthY), Offset(mouthCenterX + mouthHalfWidth, mouthY), mouthThickness)
            }
        }
    }
}
