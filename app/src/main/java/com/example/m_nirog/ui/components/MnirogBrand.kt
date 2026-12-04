package com.example.m_nirog.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.m_nirog.ui.design.NirogTokens

@Composable
fun MNirogLogoMark(
    size: Dp = 36.dp,
    tileBackground: Color = NirogTokens.MintSurface,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(tileBackground),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.72f)) {
            val w = this.size.width
            val h = this.size.height
            val outer = Path().apply {
                moveTo(w * 0.50f, h * 0.06f)
                cubicTo(w * 0.24f, h * 0.34f, w * 0.14f, h * 0.52f, w * 0.14f, h * 0.66f)
                cubicTo(w * 0.14f, h * 0.85f, w * 0.30f, h * 0.95f, w * 0.50f, h * 0.95f)
                cubicTo(w * 0.70f, h * 0.95f, w * 0.86f, h * 0.85f, w * 0.86f, h * 0.66f)
                cubicTo(w * 0.86f, h * 0.52f, w * 0.76f, h * 0.34f, w * 0.50f, h * 0.06f)
                close()
            }
            drawPath(outer, color = NirogTokens.Primary)

            val inner = Path().apply {
                moveTo(w * 0.50f, h * 0.22f)
                cubicTo(w * 0.38f, h * 0.40f, w * 0.31f, h * 0.53f, w * 0.31f, h * 0.65f)
                cubicTo(w * 0.31f, h * 0.76f, w * 0.39f, h * 0.83f, w * 0.50f, h * 0.85f)
                cubicTo(w * 0.43f, h * 0.74f, w * 0.43f, h * 0.52f, w * 0.50f, h * 0.22f)
                close()
            }
            drawPath(inner, color = NirogTokens.TealLight)

            val vein = Path().apply {
                moveTo(w * 0.50f, h * 0.38f)
                cubicTo(w * 0.52f, h * 0.52f, w * 0.52f, h * 0.68f, w * 0.50f, h * 0.84f)
            }
            drawPath(
                vein,
                color = NirogTokens.MintSurface,
                style = Stroke(width = w * 0.065f, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun MNirogBrandHeader(
    subtitle: String? = null,
    logoSize: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MNirogLogoMark(size = logoSize)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "M-Nirog",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = NirogTokens.DeepText,
            )
            Text(
                text = subtitle ?: "एम-निरोग",
                fontSize = 12.sp,
                color = NirogTokens.SecondaryText,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
fun HimalayanRidgeBackdrop(
    modifier: Modifier = Modifier,
    backRidgeColor: Color = Color(0xFFD9EFE9),
    frontRidgeColor: Color = Color(0xFFC5E6DF),
    animateAmbient: Boolean = false,
) {
    val runAmbient = animateAmbient && rememberAnimationsEnabled()
    val drift: Float
    val glow: Float
    if (runAmbient) {
        val transition = rememberInfiniteTransition(label = "himalayanAmbient")
        drift = transition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ridgeDrift",
        ).value
        glow = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ridgeGlow",
        ).value
    } else {
        drift = 0f
        glow = 0f
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (runAmbient) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        NirogTokens.TealLight.copy(alpha = 0.05f + 0.05f * glow),
                    ),
                ),
            )
        }
        val dxBack = w * 0.025f * drift
        val dyBack = -h * 0.03f * drift
        val back = Path().apply {
            moveTo(-w * 0.08f, h)
            lineTo(-w * 0.08f, h * 0.64f + dyBack)
            lineTo(w * 0.18f + dxBack, h * 0.34f + dyBack)
            lineTo(w * 0.36f + dxBack, h * 0.58f + dyBack)
            lineTo(w * 0.58f + dxBack, h * 0.22f + dyBack)
            lineTo(w * 0.80f + dxBack, h * 0.52f + dyBack)
            lineTo(w * 1.08f, h * 0.30f + dyBack)
            lineTo(w * 1.08f, h)
            close()
        }
        drawPath(back, color = backRidgeColor)

        val dxFront = -w * 0.035f * drift
        val dyFront = h * 0.025f * drift
        val front = Path().apply {
            moveTo(-w * 0.08f, h)
            lineTo(-w * 0.08f, h * 0.80f + dyFront)
            lineTo(w * 0.28f + dxFront, h * 0.50f + dyFront)
            lineTo(w * 0.46f + dxFront, h * 0.70f + dyFront)
            lineTo(w * 0.74f + dxFront, h * 0.38f + dyFront)
            lineTo(w * 1.08f, h * 0.68f + dyFront)
            lineTo(w * 1.08f, h)
            close()
        }
        drawPath(front, color = frontRidgeColor)
    }
}

object NirogIcons {
    private val stroke = SolidColor(Color.Black)

    val MedicalBag: ImageVector by lazy {
        vec("MedicalBag") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 7f); lineTo(9f, 5f); curveTo(9f, 4f, 9.8f, 3.5f, 11f, 3.5f)
                lineTo(13f, 3.5f); curveTo(14.2f, 3.5f, 15f, 4f, 15f, 5f); lineTo(15f, 7f)
                moveTo(4f, 7f); lineTo(20f, 7f); curveTo(20.6f, 7f, 21f, 7.4f, 21f, 8f)
                lineTo(21f, 19f); curveTo(21f, 19.6f, 20.6f, 20f, 20f, 20f)
                lineTo(4f, 20f); curveTo(3.4f, 20f, 3f, 19.6f, 3f, 19f)
                lineTo(3f, 8f); curveTo(3f, 7.4f, 3.4f, 7f, 4f, 7f)
                moveTo(12f, 10.5f); lineTo(12f, 16.5f)
                moveTo(9f, 13.5f); lineTo(15f, 13.5f)
            }
        }
    }

    val Calendar: ImageVector by lazy {
        vec("Calendar") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 20f); lineTo(4f, 20f); close()
                moveTo(8f, 3f); lineTo(8f, 6f)
                moveTo(16f, 3f); lineTo(16f, 6f)
                moveTo(4f, 10f); lineTo(20f, 10f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        vec("Bell") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 10f); curveTo(6f, 6.7f, 8.7f, 4f, 12f, 4f)
                curveTo(15.3f, 4f, 18f, 6.7f, 18f, 10f)
                lineTo(18f, 14.5f); lineTo(20f, 17f); lineTo(4f, 17f); lineTo(6f, 14.5f); close()
                moveTo(9.8f, 17f); curveTo(10.1f, 18.8f, 10.9f, 20f, 12f, 20f)
                curveTo(13.1f, 20f, 13.9f, 18.8f, 14.2f, 17f)
            }
        }
    }

    val Person: ImageVector by lazy {
        vec("Person") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f); curveTo(14.2f, 4f, 16f, 5.8f, 16f, 8f)
                curveTo(16f, 10.2f, 14.2f, 12f, 12f, 12f)
                curveTo(9.8f, 12f, 8f, 10.2f, 8f, 8f)
                curveTo(8f, 5.8f, 9.8f, 4f, 12f, 4f)
                moveTo(4.5f, 20f); curveTo(4.5f, 16.4f, 7.8f, 14.5f, 12f, 14.5f)
                curveTo(16.2f, 14.5f, 19.5f, 16.4f, 19.5f, 20f)
            }
        }
    }

    val HomeVisit: ImageVector by lazy {
        vec("HomeVisit") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 10.5f); lineTo(12f, 3.5f); lineTo(21f, 10.5f)
                moveTo(5.5f, 9.5f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9.5f)
                moveTo(10f, 20f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
            }
        }
    }

    val LabFlask: ImageVector by lazy {
        vec("LabFlask") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 3f); lineTo(15f, 3f)
                moveTo(10f, 3f); lineTo(10f, 9f); lineTo(5.2f, 17.5f)
                curveTo(4.6f, 18.6f, 5.4f, 20f, 6.7f, 20f); lineTo(17.3f, 20f)
                curveTo(18.6f, 20f, 19.4f, 18.6f, 18.8f, 17.5f); lineTo(14f, 9f); lineTo(14f, 3f)
                moveTo(7.5f, 15f); lineTo(16.5f, 15f)
            }
        }
    }

    val DocumentScan: ImageVector by lazy {
        vec("DocumentScan") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 3f); lineTo(14f, 3f); lineTo(18f, 7f); lineTo(18f, 21f); lineTo(6f, 21f); close()
                moveTo(14f, 3f); lineTo(14f, 7f); lineTo(18f, 7f)
                moveTo(9f, 12f); lineTo(15f, 12f)
                moveTo(9f, 16f); lineTo(15f, 16f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        vec("ArrowBack") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19f, 12f); lineTo(5f, 12f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        vec("ChevronRight") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        vec("Edit") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 20f); lineTo(8.5f, 19f); lineTo(19f, 8.5f); lineTo(15.5f, 5f); lineTo(5f, 15.5f); close()
                moveTo(13.5f, 7f); lineTo(17f, 10.5f)
            }
        }
    }

    val Phone: ImageVector by lazy {
        vec("Phone") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5.5f, 4f); lineTo(9f, 4f); lineTo(10.5f, 8f); lineTo(8.3f, 9.7f)
                curveTo(9.4f, 12.1f, 11.9f, 14.6f, 14.3f, 15.7f)
                lineTo(16f, 13.5f); lineTo(20f, 15f); lineTo(20f, 18.5f)
                curveTo(20f, 19.6f, 19.1f, 20.5f, 18f, 20.4f)
                curveTo(10.6f, 19.7f, 4.3f, 13.4f, 3.6f, 6f)
                curveTo(3.5f, 4.9f, 4.4f, 4f, 5.5f, 4f)
            }
        }
    }

    val LockShield: ImageVector by lazy {
        vec("LockShield") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(19f, 6f); lineTo(19f, 11.5f)
                curveTo(19f, 15.8f, 16f, 19.3f, 12f, 21f)
                curveTo(8f, 19.3f, 5f, 15.8f, 5f, 11.5f); lineTo(5f, 6f); close()
                moveTo(9.5f, 12f); lineTo(11.3f, 13.8f); lineTo(15f, 9.8f)
            }
        }
    }

    val Info: ImageVector by lazy {
        vec("Info") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); curveTo(17f, 3f, 21f, 7f, 21f, 12f)
                curveTo(21f, 17f, 17f, 21f, 12f, 21f); curveTo(7f, 21f, 3f, 17f, 3f, 12f)
                curveTo(3f, 7f, 7f, 3f, 12f, 3f)
                moveTo(12f, 11f); lineTo(12f, 16f)
                moveTo(12f, 8f); lineTo(12f, 8.4f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        vec("CheckCircle") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); curveTo(17f, 3f, 21f, 7f, 21f, 12f)
                curveTo(21f, 17f, 17f, 21f, 12f, 21f); curveTo(7f, 21f, 3f, 17f, 3f, 12f)
                curveTo(3f, 7f, 7f, 3f, 12f, 3f)
                moveTo(8.5f, 12.5f); lineTo(11f, 15f); lineTo(15.8f, 9.5f)
            }
        }
    }

    val CheckMark: ImageVector by lazy {
        vec("CheckMark") {
            path(stroke = stroke, strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5.5f, 12.5f); lineTo(10f, 17f); lineTo(18.5f, 7.5f)
            }
        }
    }

    val Warning: ImageVector by lazy {
        vec("Warning") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f); lineTo(21f, 19.5f); lineTo(3f, 19.5f); close()
                moveTo(12f, 10f); lineTo(12f, 14f)
                moveTo(12f, 16.8f); lineTo(12f, 17.2f)
            }
        }
    }

    val Receipt: ImageVector by lazy {
        vec("Receipt") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f); lineTo(16f, 19f)
                lineTo(12f, 21f); lineTo(8f, 19f); lineTo(5f, 21f); close()
                moveTo(8.5f, 8.5f); lineTo(15.5f, 8.5f)
                moveTo(8.5f, 12.5f); lineTo(14f, 12.5f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        vec("Trash") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 19.5f); lineTo(16.5f, 19.5f); lineTo(17.5f, 7f)
                moveTo(10.5f, 11f); lineTo(10.5f, 16f)
                moveTo(13.5f, 11f); lineTo(13.5f, 16f)
            }
        }
    }

    private fun vec(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()
}

enum class SpotArtKind {
    PAYMENT_FAILED,
    PICKUP_MISSED,
    SAMPLE_NEEDED,
    REPORT_READY,
}

@Composable
fun ClinicalSpotIllustration(
    kind: SpotArtKind,
    modifier: Modifier = Modifier,
) {
    val (bgColor, accentColor) = when (kind) {
        SpotArtKind.PAYMENT_FAILED -> NirogTokens.WarningContainer to NirogTokens.Warning
        SpotArtKind.PICKUP_MISSED -> NirogTokens.WarningContainer to NirogTokens.Warning
        SpotArtKind.SAMPLE_NEEDED -> NirogTokens.MarigoldContainer to NirogTokens.Marigold
        SpotArtKind.REPORT_READY -> NirogTokens.SuccessContainer to NirogTokens.Success
    }
    Canvas(modifier = modifier.size(72.dp)) {
        val w = size.width
        val h = size.height
        drawCircle(color = bgColor, radius = w * 0.48f, center = Offset(w * 0.5f, h * 0.5f))
        drawCircle(color = Color.White, radius = w * 0.34f, center = Offset(w * 0.5f, h * 0.5f))
        when (kind) {
            SpotArtKind.PAYMENT_FAILED -> {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.16f),
                    topLeft = Offset(w * 0.28f, h * 0.36f),
                    size = Size(w * 0.44f, h * 0.28f),
                    cornerRadius = CornerRadius(8f, 8f),
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(w * 0.28f, h * 0.36f),
                    size = Size(w * 0.44f, h * 0.28f),
                    cornerRadius = CornerRadius(8f, 8f),
                    style = Stroke(width = 3.5f),
                )
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.28f, h * 0.45f),
                    end = Offset(w * 0.72f, h * 0.45f),
                    strokeWidth = 3.5f,
                )
            }
            SpotArtKind.PICKUP_MISSED -> {
                drawCircle(
                    color = accentColor,
                    radius = w * 0.19f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = 4f),
                )
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.5f, h * 0.5f),
                    end = Offset(w * 0.5f, h * 0.38f),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.5f, h * 0.5f),
                    end = Offset(w * 0.60f, h * 0.55f),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round,
                )
            }
            SpotArtKind.SAMPLE_NEEDED -> {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(w * 0.42f, h * 0.31f),
                    size = Size(w * 0.16f, h * 0.38f),
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 3.8f),
                )
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.38f, h * 0.31f),
                    end = Offset(w * 0.62f, h * 0.31f),
                    strokeWidth = 4.2f,
                    cap = StrokeCap.Round,
                )
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.28f),
                    topLeft = Offset(w * 0.44f, h * 0.50f),
                    size = Size(w * 0.12f, h * 0.17f),
                    cornerRadius = CornerRadius(8f, 8f),
                )
            }
            SpotArtKind.REPORT_READY -> {
                val p = Path().apply {
                    moveTo(w * 0.34f, h * 0.51f)
                    lineTo(w * 0.45f, h * 0.62f)
                    lineTo(w * 0.67f, h * 0.39f)
                }
                drawPath(
                    path = p,
                    color = accentColor,
                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}
