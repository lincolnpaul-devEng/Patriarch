package com.campus.network.feature.hub.market

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser

private fun cachedPath(pathData: String): Path =
    PathParser().parsePathString(pathData).toPath()

private inline fun DrawScope.scaledSvg(
    viewBoxWidth: Float,
    viewBoxHeight: Float,
    block: DrawScope.() -> Unit
) {
    scale(
        scaleX = size.width / viewBoxWidth,
        scaleY = size.height / viewBoxHeight,
        pivot = Offset.Zero
    ) {
        block()
    }
}

private fun DrawScope.drawOvalCentered(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    color: Color,
    alpha: Float = 1f
) {
    drawOval(
        color = color.copy(alpha = color.alpha * alpha),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f)
    )
}

private fun DrawScope.drawStrokedLabel(
    text: String,
    x: Float,
    y: Float,
    textSize: Float,
    fillColor: Color,
    strokeColor: Color? = null,
    strokeWidth: Float = 0f,
    align: Paint.Align = Paint.Align.CENTER
) {
    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            this.textSize = textSize
            textAlign = align
        }
        if (strokeColor != null && strokeWidth > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = strokeWidth
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = strokeColor.toArgb()
            canvas.nativeCanvas.drawText(text, x, y, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = fillColor.toArgb()
        canvas.nativeCanvas.drawText(text, x, y, paint)
    }
}

// Pre-parsed SVG paths from gojek_style_home_mockup (1).html
private val PathSearchStem = cachedPath("M15.5 15.5 21 21")
private val PathJoinStar = cachedPath("M12 2.3l2.9 6.1 6.6.8-4.9 4.6 1.3 6.6L12 17.1 6.1 20.4l1.3-6.6L2.5 9.2l6.6-.8z")
private val PathProfileBody = cachedPath("M1.6 17.6c0-3.4 2.9-5.2 8.4-5.2s8.4 1.8 8.4 5.2c0 1.1-.8 1.6-1.8 1.6H3.4c-1 0-1.8-.5-1.8-1.6z")

// Hero banner paths (355 x 139)
private val PathHeroScooterBody = cachedPath("M226 64l24-4 10 18 4 18-30 4-12-14z")
private val PathHeroScooterSeat = cachedPath("M232 52l18 0 6 12-22 2z")
private val PathHeroRiderJacket = cachedPath("M232 66l8-26 12-2 6 8-6 6-6 4-4 14z")
private val PathHeroRiderHelmet = cachedPath("M233 33a7.5 7.5 0 0 1 15 0z")
private val PathHeroRiderArm = cachedPath("M252 44l16 2")
private val PathHeroPersonHair = cachedPath("M293 17a5.5 5.5 0 0 1 11 0 5.5 5.5 0 0 0-11 0z")
private val PathHeroPersonShirt = cachedPath("M290 28l18-2 4 26-6 6-14-6z")
private val PathHeroPersonArm = cachedPath("M290 30l-14 6")
private val PathHeroPersonLegs = cachedPath("M304 52l-4 30h6l5-26zM294 52l-3 28h6l2-26z")
private val PathHeroPersonBag = cachedPath("M302 56l12 8-4 8-12-6z")
private val PathHeroPersonShoes = cachedPath("M288 82l-4 4h8zM303 82l-3 4h9z")
private val PathHeroCupOuter = cachedPath("M196 92h16l-2 30c0 2-2 4-4 4h-4c-2 0-4-2-4-4z")
private val PathHeroCupTea = cachedPath("M196.8 100h14.4l-.9 24c0 2-2 3-4 3h-4c-2 0-4-1-4-3z")
private val PathHeroBucketBody = cachedPath("M214 100h38l-4 28c-.3 2-2 3-4 3h-22c-2 0-3.7 1-4-3z")
private val PathHeroCarShell = cachedPath("M282 98l8-22c3-8 12-12 22-14l40-8 20 4v68l-40 10-42 2z")
private val PathHeroCarWindow = cachedPath("M296 80l14-14 40-8v18l-40 12z")
private val PathHeroCarLower = cachedPath("M286 108l30 6 30-2 14 8-10 18h-62z")
private val PathHeroCarHood = cachedPath("M286 108c10 2 30 4 36 3l-2 10-34-4z")

// Wallet & UI glyphs
private val PathWalletUpArrow = cachedPath("M10 15V5M5.5 9.3 10 4.8l4.5 4.5")
private val PathWalletPlus = cachedPath("M10 5v10M5 10h10")
private val PathRightArrow15 = cachedPath("M2 7.5h11M8.5 3l4.5 4.5L8.5 12")
private val PathRightArrow17 = cachedPath("M2 8.5h12M9.5 4l4.5 4.5L9.5 13")
private val PathBackArrow20 = cachedPath("M15 10H4M9 5l-5 5 5 5")

// Service tiles
private val PathSvcBodaFairing = cachedPath("M12 46c4-8 10-8 14-4l6-14 8 2-4 14 2 8c-8 2-18 2-26-1z")
private val PathSvcBodaSeat = cachedPath("M26 28l-2-10 10-2 3 8z")
private val PathSvcBodaHelmet = cachedPath("M20 9a6 6 0 0 1 12 0z")
private val PathSvcBodaPack = cachedPath("M22 20l14-2 6 4-2 4-12 0z")
private val PathSvcBodaLeg = cachedPath("M26 34l-4 14")
private val PathSvcBodaArm = cachedPath("M40 21l4 2")

private val PathSvcCarBody = cachedPath("M3 28l5-10c2-4 6-6 12-7l14-2c6 0 10 2 12 5l6 7 2 8-2 6H6z")
private val PathSvcCarGlass = cachedPath("M12 22l5-7 12-2v10zM32 13l8 2 6 8H32z")
private val PathSvcCarTrim = cachedPath("M3 30h50v6H5z")

private val PathSvcFork = cachedPath("M6 4h5v14c0 3 2 4 4 4s4-1 4-4V4h5v14c0 4-2 7-6 8v16c0 2-1 4-3 4s-3-2-3-4V26c-4-1-6-4-6-8z")
private val PathSvcSpoon = cachedPath("M40 4c-5 0-9 8-9 16 0 5 2 7 5 8v14c0 2 1 3 2.5 3s2.5-1 2.5-3V28c3-1 5-3 5-8 0-8-2-16-6-16z")

private val PathSvcBoxBase = cachedPath("M4 14l20-8 22 8v22l-22 10L4 36z")
private val PathSvcBoxTop = cachedPath("M4 14l20 8 22-8-22-8z")
private val PathSvcBoxLeft = cachedPath("M24 22v24L4 36V14z")
private val PathSvcBoxRight = cachedPath("M24 22v24l22-10V14z")
private val PathSvcBoxTape = cachedPath("M14 11l10 4v6l-6 2v-5l-4-2z")
private val PathSvcBoxArrow = cachedPath("M34 26v12M29 32l5-6 5 6")

private val PathSvcMartHandle = cachedPath("M12 14l6-9h14l6 9")
private val PathSvcMartBag = cachedPath("M2 14h46l-4 26c-.4 2-2 4-4 4H10c-2 0-3.6-2-4-4z")
private val PathSvcMartRibs = cachedPath("M14 20l1 20M25 20v20M36 20l-1 20")

private val PathSvcBillPaper = cachedPath("M8 4c6-3 20 0 26 0v36c-6 0-14 6-26 8z")
private val PathSvcBillRoll = cachedPath("M8 4c-3 0-3 6 0 6s3-6 0-6z")
private val PathSvcBillLines = cachedPath("M14 18h14M14 25h14M14 32h8")
private val PathSvcBillBolt = cachedPath("M36 28l8-4-4 10 6 0-12 16 3-11-6 0z")

private val PathSvcBusTop = cachedPath("M10 6c10-1 18 0 22 4v22H10z")
private val PathSvcBusSide = cachedPath("M36 10l16 4v20l-16 2z")
private val PathSvcBusUpperWin = cachedPath("M14 12h16v10H14zM38 14h10v8H38z")
private val PathSvcBusLower = cachedPath("M2 28l28-2 8 4v16l-8 2-28-2z")
private val PathSvcBusWin = cachedPath("M6 31h22v8H6z")

// Plus banner & featured cards
private val PathCloudLeft = cachedPath("M0 52V30c10-10 30-8 40 4 6-8 20-4 28 6 3 4 4 8 4 12z")
private val PathCloudRight = cachedPath("M361 52V28c-10-10-30-8-40 4-8-8-22-2-28 8-3 4-4 8-4 12z")
private val PathTicketBody = cachedPath("M3 4h17l3 3v26l-3 3H3z")
private val PathTicketPercent = cachedPath("M8 18l9-5M8 24l9-5")

private val PathFeatCap = cachedPath("M18 12l12-7 14 7-14 6z")
private val PathFeatBowlEars = cachedPath("M28 18l5-6 4 6zM38 18l5-6 3 7z")
private val PathFeatBowlBase = cachedPath("M24 36l24 0-4 14H28z")

// Game badge + flash bar
private val PathScallopMedallion = cachedPath(
    "M33.5 1l5 3.5 6-1.2 3 5.2 6 1.6.7 6 4.6 4.2-2.2 5.6 2.2 5.6-4.6 4.2-.7 6-6 1.6-3 5.2-6-1.2-5 3.5-5-3.5-6 1.2-3-5.2-6-1.6-.7-6L1.7 38.5 4 33l-2.3-5.6 4.6-4.2.7-6 6-1.6 3-5.2 6 1.2z"
)
private val PathBunnyHand = cachedPath("M46 14l6-6 5 3-2 8-8 2z")

private val PathFlashPolyBack = cachedPath("M290 82 L318 24 L393 0 V82z")
private val PathFlashPolyFront = cachedPath("M322 82 L352 22 L393 10 V82z")
private val PathFlashBolt = cachedPath("M24 41.5 L36 22 H46 L40 38 H50 L33 62 L37 46 H26z")

@Composable
internal fun SearchMagnifierArt(
    tint: Color = Color(0xFF3B3B3B),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        scaledSvg(24f, 24f) {
            drawCircle(
                color = tint,
                radius = 7f,
                center = Offset(10f, 10f),
                style = Stroke(width = 2.3f)
            )
            drawPath(
                path = PathSearchStem,
                color = tint,
                style = Stroke(width = 2.3f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
internal fun StarMascotArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(24f, 24f) {
            drawPath(path = PathJoinStar, color = Color(0xFFFFD23A))
            drawPath(
                path = PathJoinStar,
                color = MarketJoinText,
                style = Stroke(width = 2f, join = StrokeJoin.Round)
            )
            drawCircle(color = MarketJoinText, radius = 1.1f, center = Offset(9.7f, 11f))
            drawCircle(color = MarketJoinText, radius = 1.1f, center = Offset(14.3f, 11f))
        }
    }
}

@Composable
internal fun ProfileGlyphArt(
    tint: Color = Color(0xFF014784),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        scaledSvg(20f, 20f) {
            drawCircle(color = tint, radius = 4.1f, center = Offset(10f, 5.2f))
            drawPath(path = PathProfileBody, color = tint)
        }
    }
}

@Composable
internal fun BackArrowArt(
    tint: Color = Color(0xFF0B0612),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        scaledSvg(20f, 20f) {
            drawPath(
                path = PathBackArrow20,
                color = tint,
                style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
internal fun HeroBannerArt(modifier: Modifier = Modifier, bucketLabel: String = "soko") {
    Canvas(modifier = modifier) {
        scaledSvg(355f, 139f) {
            drawOvalCentered(265f, 108f, 48f, 9f, Color(0xFF5BBF46), alpha = 0.55f)

            // Scooter & rider
            drawCircle(color = Color(0xFF222222), radius = 12f, center = Offset(243f, 94f))
            drawCircle(color = Color(0xFF777777), radius = 5f, center = Offset(243f, 94f))
            drawPath(PathHeroScooterBody, Color(0xFF3B3F44))
            drawPath(PathHeroScooterSeat, Color(0xFF2B2F33))
            drawCircle(color = Color(0xFF222222), radius = 11f, center = Offset(224f, 86f))
            drawCircle(color = Color(0xFF888888), radius = 4.5f, center = Offset(224f, 86f))
            drawPath(PathHeroRiderJacket, Color(0xFF2FA83A))
            drawCircle(color = Color(0xFF2F2F2F), radius = 7.5f, center = Offset(240f, 33f))
            drawPath(PathHeroRiderHelmet, Color(0xFF3CC045))
            drawPath(
                path = PathHeroRiderArm,
                color = Color(0xFF2FA83A),
                style = Stroke(width = 6f, cap = StrokeCap.Round)
            )
            drawOvalCentered(272f, 42f, 6f, 5f, Color(0xFF2B2B2B))

            // Person in white shirt
            drawCircle(color = Color(0xFF5A3A28), radius = 5.4f, center = Offset(298f, 19f))
            drawPath(PathHeroPersonHair, Color(0xFF2B1A10))
            drawPath(PathHeroPersonShirt, Color(0xFFF2F2F4))
            drawPath(
                path = PathHeroPersonArm,
                color = Color(0xFFF2F2F4),
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
            drawPath(PathHeroPersonLegs, Color(0xFF3A3A34))
            drawPath(PathHeroPersonBag, Color(0xFFA8572C))
            drawPath(PathHeroPersonShoes, Color(0xFF8A3A22))

            // Iced drink cup
            drawPath(PathHeroCupOuter, Color(0xFFE8DCCD))
            drawPath(PathHeroCupTea, Color(0xFF9A6A4A).copy(alpha = 0.85f))
            drawCircle(color = Color(0xFF2B1A10), radius = 2f, center = Offset(201f, 120f))
            drawCircle(color = Color(0xFF2B1A10), radius = 2f, center = Offset(206f, 122f))
            rotate(degrees = -8f, pivot = Offset(204f, 88f)) {
                drawRoundRect(
                    color = Color(0xFFC9A88A),
                    topLeft = Offset(203f, 78f),
                    size = Size(3f, 20f),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }

            // Red food bucket
            drawCircle(color = Color(0xFFD8982A), radius = 5f, center = Offset(224f, 96f))
            drawCircle(color = Color(0xFFE5A93B), radius = 6f, center = Offset(232f, 92f))
            drawCircle(color = Color(0xFFD8982A), radius = 5.5f, center = Offset(240f, 96f))
            drawCircle(color = Color(0xFFE5A93B), radius = 5f, center = Offset(218f, 100f))
            drawCircle(color = Color(0xFFE5A93B), radius = 4.5f, center = Offset(246f, 100f))
            drawPath(PathHeroBucketBody, Color(0xFFE8372C))
            drawCircle(
                color = Color.White,
                radius = 4.5f,
                center = Offset(226f, 114f),
                style = Stroke(width = 1.6f)
            )
            drawStrokedLabel(
                text = bucketLabel,
                x = 233f,
                y = 117f,
                textSize = 8f,
                fillColor = Color.White,
                align = Paint.Align.LEFT
            )

            // Sauce cup
            drawOvalCentered(256f, 125f, 8f, 4f, Color(0xFFF2F2F2))
            drawOvalCentered(256f, 124f, 6f, 2.3f, Color(0xFFD6372B))

            // Grey car clipped at right
            drawPath(PathHeroCarShell, Color(0xFFA9ACAD))
            drawPath(PathHeroCarWindow, Color(0xFF53606B))
            drawPath(PathHeroCarLower, Color(0xFF8F9293))
            drawPath(PathHeroCarHood, Color(0xFFE8E8E8))
            drawCircle(color = Color(0xFFF4E9A8), radius = 5f, center = Offset(300f, 104f))
            drawRect(color = Color(0xFF464A4D), topLeft = Offset(293f, 119f), size = Size(26f, 6f))
            drawCircle(color = Color(0xFF2A2A2A), radius = 15f, center = Offset(345f, 132f))
            drawCircle(color = Color(0xFFCFD2D3), radius = 7f, center = Offset(345f, 132f))
        }
    }
}

@Composable
internal fun WalletBlueGlyph(
    tint: Color = Color(0xFF2658B7),
    dotColor: Color = Color(0xFFE0EDFA),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        scaledSvg(17f, 15f) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(0f, 1f),
                size = Size(17f, 14f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(1.5f, 0f),
                size = Size(12f, 4f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawCircle(color = dotColor, radius = 1.3f, center = Offset(12.5f, 9f))
        }
    }
}

@Composable
internal fun WalletUpArrowGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(20f, 20f) {
            drawPath(
                path = PathWalletUpArrow,
                color = Color.White,
                style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
internal fun WalletPlusGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(20f, 20f) {
            drawPath(
                path = PathWalletPlus,
                color = Color.White,
                style = Stroke(width = 2f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
internal fun WalletDotsGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(21f, 21f) {
            drawCircle(color = Color.White, radius = 1.6f, center = Offset(5.7f, 10.5f))
            drawCircle(color = Color.White, radius = 1.6f, center = Offset(10.5f, 10.5f))
            drawCircle(color = Color.White, radius = 1.6f, center = Offset(15.3f, 10.5f))
        }
    }
}

@Composable
internal fun ServiceBodaArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(48f, 64f) {
            drawCircle(color = Color(0xFF1C1C1C), radius = 5.5f, center = Offset(16f, 56f))
            drawCircle(color = Color(0xFF1C1C1C), radius = 5.5f, center = Offset(38f, 51f))
            drawPath(PathSvcBodaFairing, Color(0xFF2FB236))
            drawPath(PathSvcBodaSeat, Color(0xFF46C04C))
            drawCircle(color = Color(0xFF222222), radius = 6f, center = Offset(26f, 9f))
            drawPath(PathSvcBodaHelmet, Color(0xFF2FB236))
            drawPath(PathSvcBodaPack, Color(0xFF3A8D3F))
            drawPath(
                path = PathSvcBodaLeg,
                color = Color(0xFF2B2B2B),
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
            drawPath(
                path = PathSvcBodaArm,
                color = Color(0xFF2FB236),
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
internal fun ServiceCarArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(56f, 44f) {
            drawPath(PathSvcCarBody, Color(0xFF2DA13A))
            drawPath(PathSvcCarGlass, Color(0xFF0F1A10))
            drawPath(PathSvcCarTrim, Color(0xFF1F7A2A))
            drawCircle(color = Color(0xFF1C1C1C), radius = 6f, center = Offset(15f, 36f))
            drawCircle(color = Color(0xFF1C1C1C), radius = 6f, center = Offset(42f, 36f))
            drawCircle(color = Color(0xFFF5EE7A), radius = 3f, center = Offset(52f, 29f))
        }
    }
}

@Composable
internal fun ServiceFoodArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(50f, 52f) {
            translate(4f, -2f) { drawPath(PathSvcFork, Color(0xFFE5312B)) }
            translate(-2f, 0f) { drawPath(PathSvcSpoon, Color(0xFFE5312B)) }
        }
    }
}

@Composable
internal fun ServiceBoxArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(50f, 52f) {
            drawPath(PathSvcBoxBase, Color(0xFF2FA83A))
            drawPath(PathSvcBoxTop, Color(0xFF58C35A))
            drawPath(PathSvcBoxLeft, Color(0xFF33B043))
            drawPath(PathSvcBoxRight, Color(0xFF1F8F2E))
            drawPath(PathSvcBoxTape, Color.White.copy(alpha = 0.9f))
            drawPath(
                path = PathSvcBoxArrow,
                color = Color.White,
                style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
internal fun ServiceMartArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(50f, 46f) {
            drawPath(
                path = PathSvcMartHandle,
                color = Color(0xFF6B6B6B),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )
            drawPath(PathSvcMartBag, Color(0xFFE8302C))
            drawPath(
                path = PathSvcMartRibs,
                color = Color(0xFFB81F1F),
                style = Stroke(width = 2f)
            )
        }
    }
}

@Composable
internal fun ServiceBillArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(48f, 52f) {
            drawPath(PathSvcBillPaper, Color(0xFF2AA7DC))
            drawPath(PathSvcBillRoll, Color(0xFF7FD0EF))
            drawPath(
                path = PathSvcBillLines,
                color = Color(0xFFD9F3FC),
                style = Stroke(width = 2.5f, cap = StrokeCap.Round)
            )
            translate(0f, 4f) { drawPath(PathSvcBillBolt, Color(0xFF17A0E0)) }
        }
    }
}

@Composable
internal fun ServiceBusArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(56f, 52f) {
            drawPath(PathSvcBusTop, Color(0xFF3AA84A))
            drawPath(PathSvcBusSide, Color(0xFF2F8F3A))
            drawPath(PathSvcBusUpperWin, Color(0xFF12261A))
            drawPath(PathSvcBusLower, Color(0xFF34B83E))
            drawPath(PathSvcBusWin, Color(0xFF0F2013))
            drawCircle(color = Color(0xFF222222), radius = 4f, center = Offset(12f, 46f))
            drawCircle(color = Color(0xFF222222), radius = 4f, center = Offset(30f, 46f))
            drawCircle(color = Color(0xFFF0D030), radius = 3f, center = Offset(50f, 36f))
        }
    }
}

@Composable
internal fun ServiceMoreDotsArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(40f, 40f) {
            val dotColor = Color(0xFF454545)
            drawCircle(color = dotColor, radius = 4.6f, center = Offset(14.5f, 14.5f))
            drawCircle(color = dotColor, radius = 4.6f, center = Offset(25.5f, 14.5f))
            drawCircle(color = dotColor, radius = 4.6f, center = Offset(14.5f, 25.5f))
            drawCircle(color = dotColor, radius = 4.6f, center = Offset(25.5f, 25.5f))
        }
    }
}

@Composable
internal fun PlusBannerCloudsArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(361f, 52f) {
            val cloudColor = Color(0xFFDFF74A).copy(alpha = 0.8f)
            drawPath(PathCloudLeft, cloudColor)
            drawPath(PathCloudRight, cloudColor)
        }
    }
}

@Composable
internal fun PlusBannerTicketArt(degrees: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(26f, 40f) {
            rotate(degrees = degrees, pivot = Offset(13f, 20f)) {
                drawPath(PathTicketBody, Color(0xFF11A24A))
                drawPath(
                    path = PathTicketPercent,
                    color = Color.White,
                    style = Stroke(width = 2f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
internal fun WhiteRightArrowArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(15f, 15f) {
            drawPath(
                path = PathRightArrow15,
                color = Color.White,
                style = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
internal fun RightArrowArt(
    tint: Color = Color(0xFF014784),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        scaledSvg(17f, 17f) {
            drawPath(
                path = PathRightArrow17,
                color = tint,
                style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
internal fun FeaturedLaptopMascotArt(badgeText: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(70f, 50f) {
            drawCircle(color = Color(0xFFF4F4F4), radius = 13f, center = Offset(30f, 22f))
            drawCircle(
                color = Color(0xFFDDDDDD),
                radius = 13f,
                center = Offset(30f, 22f),
                style = Stroke(width = 1f)
            )
            drawPath(PathFeatCap, Color(0xFF222222))
            drawCircle(color = Color(0xFF222222), radius = 2f, center = Offset(25f, 22f))
            drawCircle(color = Color(0xFF222222), radius = 2f, center = Offset(35f, 22f))
            drawRoundRect(
                color = Color(0xFF6A5BE0),
                topLeft = Offset(38f, 20f),
                size = Size(24f, 16f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawCircle(color = Color(0xFFF0B429), radius = 5f, center = Offset(8f, 22f))
            drawCircle(color = Color(0xFFF0B429), radius = 4f, center = Offset(62f, 10f))
            drawRoundRect(
                color = Color(0xFF18A33A),
                topLeft = Offset(4f, 40f),
                size = Size(64f, 12f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawStrokedLabel(
                text = badgeText,
                x = 36f,
                y = 49f,
                textSize = 9f,
                fillColor = Color.White,
                align = Paint.Align.CENTER
            )
        }
    }
}

@Composable
internal fun FeaturedSavingsArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(40f, 40f) {
            drawOvalCentered(20f, 26f, 14f, 10f, Color(0xFFB8491C))
            drawCircle(color = Color(0xFFD44F1C), radius = 6f, center = Offset(12f, 14f))
            drawCircle(color = Color(0xFFF0B429), radius = 4f, center = Offset(30f, 6f))
        }
    }
}

@Composable
internal fun FeaturedFoodBowlArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(70f, 46f) {
            drawOvalCentered(14f, 28f, 9f, 6f, Color(0xFF4CAF50))
            drawCircle(color = Color(0xFFF1F1F1), radius = 11f, center = Offset(36f, 26f))
            drawPath(PathFeatBowlEars, Color(0xFFF1F1F1))
            drawPath(PathFeatBowlBase, Color(0xFFE8302C))
            drawCircle(color = Color(0xFFF3A030), radius = 6f, center = Offset(60f, 38f))
        }
    }
}

@Composable
internal fun FeaturedGroupHotpotArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(56f, 46f) {
            drawOvalCentered(28f, 30f, 22f, 11f, Color(0xFFF1DDD0))
            drawCircle(color = Color(0xFFE55B2A), radius = 9f, center = Offset(20f, 18f))
            drawCircle(color = Color(0xFF5BBF4A), radius = 8f, center = Offset(34f, 14f))
            drawOvalCentered(28f, 34f, 22f, 8f, Color(0xFFE8302C))
        }
    }
}

@Composable
internal fun FloatingSellBadgeArt(
    topWord: String,
    bottomWord: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        scaledSvg(67f, 64f) {
            scale(scaleX = 1f, scaleY = 0.94f, pivot = Offset.Zero) {
                drawPath(PathScallopMedallion, Color(0xFFF7A81B))
            }
            drawRoundRect(
                color = Color(0xFF1F6FA8),
                topLeft = Offset(14f, 6f),
                size = Size(32f, 38f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            val blockColor = Color(0xFF6FD3F0)
            drawRoundRect(blockColor, Offset(18f, 9f), Size(8f, 6f), CornerRadius(1f, 1f))
            drawRoundRect(blockColor, Offset(27f, 9f), Size(8f, 6f), CornerRadius(1f, 1f))
            drawRoundRect(blockColor, Offset(36f, 9f), Size(7f, 6f), CornerRadius(1f, 1f))
            drawRoundRect(blockColor, Offset(27f, 16f), Size(8f, 6f), CornerRadius(1f, 1f))

            drawPath(PathBunnyHand, Color(0xFFF8C9DC))
            drawStrokedLabel(
                text = topWord,
                x = 33f,
                y = 44f,
                textSize = 10.5f,
                fillColor = Color.White,
                strokeColor = Color(0xFF11662D),
                strokeWidth = 2.2f
            )
            drawRoundRect(
                color = Color(0xFF1C9A3C),
                topLeft = Offset(15f, 46f),
                size = Size(38f, 13f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawStrokedLabel(
                text = bottomWord,
                x = 34f,
                y = 57f,
                textSize = 11.5f,
                fillColor = Color.White,
                strokeColor = Color(0xFF0F5A22),
                strokeWidth = 1.5f
            )
        }
    }
}

@Composable
internal fun FlashBarBackgroundArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        scaledSvg(393f, 82f) {
            drawPath(PathFlashPolyBack, Color(0xFFFF4D32).copy(alpha = 0.22f))
            drawPath(PathFlashPolyFront, Color(0xFFFF4D32).copy(alpha = 0.42f))
            drawLine(
                color = Color.White.copy(alpha = 0.45f),
                start = Offset(255f, 82f),
                end = Offset(278f, 0f),
                strokeWidth = 1.2f
            )
            translate(-2f, -1f) {
                drawPath(
                    path = PathFlashBolt,
                    color = Color(0xFFFF4D32),
                    style = Stroke(width = 1.8f, join = StrokeJoin.Round)
                )
            }
        }
    }
}
