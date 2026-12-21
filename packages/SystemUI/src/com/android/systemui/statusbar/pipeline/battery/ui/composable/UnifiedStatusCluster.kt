/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.statusbar.pipeline.battery.ui.composable

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import com.android.systemui.common.ui.compose.load
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.henshin.statusbar.UnifiedCenterGlyph
import com.android.systemui.henshin.statusbar.UnifiedClusterMode
import com.android.systemui.henshin.statusbar.UnifiedStatusSnapshot
import com.android.systemui.statusbar.phone.domain.interactor.IsAreaDark
import com.android.systemui.statusbar.pipeline.battery.shared.ui.BatteryColors
import com.android.systemui.statusbar.pipeline.battery.shared.ui.BatteryGlyph
import com.android.systemui.statusbar.pipeline.battery.ui.viewmodel.BatteryViewModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders the unified status+battery cluster in one of three user-selectable shapes:
 * - [UnifiedClusterMode.IosRing] (A): crisp monochrome 240° arc + center Wi-Fi/label + 4 dots.
 * - [UnifiedClusterMode.HenshinHalo] (B): glass disc + emerald-to-cyan arc + glowing 4 dots.
 * - [UnifiedClusterMode.DuoPill] (C): horizontal glass capsule with Wi-Fi/label, 4 dots, and ring %.
 *
 * When charging, Wi-Fi / cellular labels stay visible while the battery arc turns green and a tiny
 * lightning bolt badge renders at the outer upper-right shoulder of the battery ring.
 */
@Composable
fun UnifiedStatusCluster(
    mode: UnifiedClusterMode,
    viewModel: BatteryViewModel,
    snapshot: UnifiedStatusSnapshot,
    isDarkProvider: () -> IsAreaDark,
    showPercent: Boolean,
    modifier: Modifier = Modifier,
) {
    var bounds by remember { mutableStateOf(Rect()) }
    val level = (viewModel.level ?: 0).coerceIn(0, 100)
    val attribution = viewModel.attribution
    val isCharging = attribution == BatteryGlyph.Bolt || attribution == BatteryGlyph.Defend
    val isPowerSave = attribution == BatteryGlyph.Plus
    val isCritical = !isCharging && !isPowerSave && level <= 20
    val contentDesc = viewModel.contentDescription.load() ?: ""

    val textStyle =
        with(LocalDensity.current) {
            BatteryViewModel.getStatusBarBatteryTextStyle(LocalContext.current).copy(
                fontWeight = FontWeight(600),
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle =
                    LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    ),
            )
        }

    val isDark = isDarkProvider().isDarkTheme(bounds)
    val ink = if (isDark) Color.White else Color.Black
    val textColorProducer = {
        if (isDarkProvider().isDarkTheme(bounds)) BatteryColors.DarkTheme.Default.fill
        else BatteryColors.LightTheme.Default.fill
    }

    Row(
        modifier =
            modifier.wrapContentWidth().onLayoutRectChanged { relativeLayoutBounds ->
                bounds =
                    with(relativeLayoutBounds.boundsInScreen) { Rect(left, top, right, bottom) }
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showPercent && mode != UnifiedClusterMode.DuoPill) {
            viewModel.batteryPercent?.let { pct ->
                BasicText(
                    text = pct,
                    color = textColorProducer,
                    style = textStyle,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }

        val widthDp =
            when (mode) {
                UnifiedClusterMode.DuoPill -> if (isCharging) 59.dp else 56.dp
                else -> if (isCharging) 25.dp else 22.dp
            }
        val heightDp =
            when (mode) {
                UnifiedClusterMode.DuoPill -> 23.dp
                else -> 22.dp
            }

        Canvas(
            modifier =
                Modifier.width(widthDp).height(heightDp).sysuiResTag(BatteryViewModel.TEST_TAG),
            contentDescription = contentDesc,
        ) {
            when (mode) {
                UnifiedClusterMode.IosRing ->
                    drawUnifiedOrb(
                        isHalo = false,
                        isDark = isDark,
                        ink = ink,
                        level = level,
                        isCharging = isCharging,
                        isPowerSave = isPowerSave,
                        isCritical = isCritical,
                        snapshot = snapshot,
                    )
                UnifiedClusterMode.HenshinHalo ->
                    drawUnifiedOrb(
                        isHalo = true,
                        isDark = isDark,
                        ink = ink,
                        level = level,
                        isCharging = isCharging,
                        isPowerSave = isPowerSave,
                        isCritical = isCritical,
                        snapshot = snapshot,
                    )
                UnifiedClusterMode.DuoPill ->
                    drawUnifiedPill(
                        isDark = isDark,
                        ink = ink,
                        level = level,
                        isCharging = isCharging,
                        isPowerSave = isPowerSave,
                        isCritical = isCritical,
                        snapshot = snapshot,
                    )
                UnifiedClusterMode.Off -> Unit
            }
        }
    }
}

private fun DrawScope.drawUnifiedOrb(
    isHalo: Boolean,
    isDark: Boolean,
    ink: Color,
    level: Int,
    isCharging: Boolean,
    isPowerSave: Boolean,
    isCritical: Boolean,
    snapshot: UnifiedStatusSnapshot,
) {
    val vw = if (isCharging) 25f else 22f
    val vh = 22f
    val sx = size.width / vw
    val sy = size.height / vh

    val cx = 11f
    val cy = 11f
    val radius = if (isHalo) 8.45f else 8.7f
    val strokeW = if (isHalo) 2.35f else 1.95f
    val bgPlate = if (isDark) Color.Black else Color.White

    val stateAccent =
        when {
            isCharging -> if (isDark) Color(0xFF34D399) else Color(0xFF16A34A)
            isPowerSave -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
            isCritical -> if (isDark) Color(0xFFFB7185) else Color(0xFFDC2626)
            isHalo -> if (isDark) Color(0xFF22D3EE) else Color(0xFF0891B2)
            else -> ink
        }

    val arcBrush =
        when {
            isCharging ->
                Brush.linearGradient(
                    listOf(Color(0xFF16A34A), Color(0xFF34D399)),
                    start = Offset(cx - radius, cy),
                    end = Offset(cx + radius, cy),
                )
            isPowerSave ->
                Brush.linearGradient(
                    listOf(Color(0xFFF59E0B), Color(0xFFFACC15)),
                    start = Offset(cx - radius, cy),
                    end = Offset(cx + radius, cy),
                )
            isCritical ->
                Brush.linearGradient(
                    listOf(Color(0xFFEF4444), Color(0xFFFB7185)),
                    start = Offset(cx - radius, cy),
                    end = Offset(cx + radius, cy),
                )
            isHalo && isDark ->
                Brush.linearGradient(
                    listOf(Color(0xFF10B981), Color(0xFF06B6D4), Color(0xFF22D3EE)),
                    start = Offset(cx - radius, cy),
                    end = Offset(cx + radius, cy),
                )
            isHalo ->
                Brush.linearGradient(
                    listOf(Color(0xFF059669), Color(0xFF0891B2)),
                    start = Offset(cx - radius, cy),
                    end = Offset(cx + radius, cy),
                )
            else ->
                Brush.linearGradient(
                    listOf(ink, ink),
                    start = Offset.Zero,
                    end = Offset(1f, 1f),
                )
        }

    withTransform({ scale(sx, sy, pivot = Offset.Zero) }) {
        // Subtle circular glass disc bed for HenshinOS Fluid Halo.
        if (isHalo) {
            drawCircle(
                color = ink.copy(alpha = if (isDark) 0.14f else 0.07f),
                radius = 10.6f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = ink.copy(alpha = if (isDark) 0.22f else 0.12f),
                radius = 10.35f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.5f),
            )
        }

        // Outer 240° battery arc (track + filled portion).
        val arcTopLeft = Offset(cx - radius, cy - radius)
        val arcSize = Size(radius * 2f, radius * 2f)
        drawArc(
            color = ink.copy(alpha = if (isDark) 0.24f else 0.18f),
            startAngle = UnifiedStatusSnapshot.ARC_START_DEG,
            sweepAngle = UnifiedStatusSnapshot.ARC_SWEEP_DEG,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
        )
        val sweep = UnifiedStatusSnapshot.arcSweepDeg(level)
        if (sweep > 0f) {
            drawArc(
                brush = arcBrush,
                startAngle = UnifiedStatusSnapshot.ARC_START_DEG,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
        }

        // Bottom 4 curved cellular signal dots (left-to-right across the bottom gap).
        val dotAnglesDeg = floatArrayOf(115f, 98.5f, 81.5f, 65f)
        val dotRadius = if (isHalo) 1.12f else 1.0f
        val dotRingR = radius
        val emptyDots = snapshot.showEmptyDots()
        for (i in 0 until 4) {
            val rad = dotAnglesDeg[i] * PI.toFloat() / 180f
            val dx = cx + dotRingR * cos(rad)
            val dy = cy + dotRingR * sin(rad)
            if (emptyDots) {
                drawCircle(
                    color = ink.copy(alpha = 0.62f),
                    radius = dotRadius,
                    center = Offset(dx, dy),
                    style = Stroke(width = 0.45f),
                )
            } else {
                val lit =
                    if (snapshot.carrierChange) i == 0
                    else i < snapshot.filledBars.coerceIn(0, 4)
                val dotColor =
                    when {
                        lit && isHalo -> stateAccent
                        lit -> ink
                        else -> ink.copy(alpha = 0.28f)
                    }
                drawCircle(color = dotColor, radius = dotRadius, center = Offset(dx, dy))
            }
        }

        // Center glyph (Wi-Fi or cellular label or SOS — stays visible even while charging).
        when (val glyph = snapshot.centerGlyph()) {
            is UnifiedCenterGlyph.Wifi ->
                drawMiniWifi(
                    cx = cx,
                    cy = cy + 2.75f,
                    scale = if (isHalo) 1.02f else 0.96f,
                    level = glyph.level,
                    noInternet = glyph.noInternet,
                    ink = ink,
                    thick = isHalo,
                )
            is UnifiedCenterGlyph.CellularLabel ->
                drawCenteredBoldText(
                    text = glyph.label,
                    cx = cx,
                    cy = cy - 0.1f,
                    textSize = if (glyph.label.length >= 3) 4.9f else 6.1f,
                    color = ink,
                )
            UnifiedCenterGlyph.Sos ->
                drawCenteredBoldText(
                    text = "SOS",
                    cx = cx,
                    cy = cy - 0.1f,
                    textSize = 4.9f,
                    color = ink,
                )
            UnifiedCenterGlyph.None ->
                drawRoundRect(
                    color = ink.copy(alpha = 0.4f),
                    topLeft = Offset(cx - 2.2f, cy - 0.6f),
                    size = Size(4.4f, 1.2f),
                    cornerRadius = CornerRadius(0.6f),
                )
        }

        // Tiny charging lightning bolt at outer upper-right shoulder so Wi-Fi/5G stay visible.
        if (isCharging) {
            drawTinyBoltBadge(
                cx = 21.1f,
                cy = 5.4f,
                boltColor = if (isDark) Color(0xFF34D399) else Color(0xFF16A34A),
                haloColor = bgPlate,
            )
        }
    }
}

private fun DrawScope.drawUnifiedPill(
    isDark: Boolean,
    ink: Color,
    level: Int,
    isCharging: Boolean,
    isPowerSave: Boolean,
    isCritical: Boolean,
    snapshot: UnifiedStatusSnapshot,
) {
    val vw = if (isCharging) 59f else 56f
    val vh = 23f
    val sx = size.width / vw
    val sy = size.height / vh
    val bgPlate = if (isDark) Color(0xFF12161C) else Color(0xFFF4F6FA)

    val ringBrush =
        when {
            isCharging ->
                Brush.linearGradient(
                    listOf(Color(0xFF16A34A), Color(0xFF34D399)),
                    start = Offset.Zero,
                    end = Offset(vw, vh),
                )
            isPowerSave ->
                Brush.linearGradient(
                    listOf(Color(0xFFF59E0B), Color(0xFFFACC15)),
                    start = Offset.Zero,
                    end = Offset(vw, vh),
                )
            isCritical ->
                Brush.linearGradient(
                    listOf(Color(0xFFEF4444), Color(0xFFFB7185)),
                    start = Offset.Zero,
                    end = Offset(vw, vh),
                )
            isDark ->
                Brush.linearGradient(
                    listOf(Color(0xFF10B981), Color(0xFF06B6D4), Color(0xFF22D3EE)),
                    start = Offset.Zero,
                    end = Offset(vw, vh),
                )
            else ->
                Brush.linearGradient(
                    listOf(Color(0xFF059669), Color(0xFF0891B2)),
                    start = Offset.Zero,
                    end = Offset(vw, vh),
                )
        }

    withTransform({ scale(sx, sy, pivot = Offset.Zero) }) {
        // Capsule bed + crisp translucent glass rim (constant width avoids jump on charge).
        val pillW = 54.0f
        drawRoundRect(
            color = ink.copy(alpha = if (isDark) 0.14f else 0.07f),
            topLeft = Offset(0.5f, 0.9f),
            size = Size(pillW, vh - 1.8f),
            cornerRadius = CornerRadius((vh - 1.8f) / 2f),
        )
        drawRoundRect(
            color = ink.copy(alpha = if (isDark) 0.24f else 0.14f),
            topLeft = Offset(0.5f, 0.9f),
            size = Size(pillW, vh - 1.8f),
            cornerRadius = CornerRadius((vh - 1.8f) / 2f),
            style = Stroke(width = 0.75f),
        )

        // Left: Wi-Fi or cellular label / SOS.
        when (val glyph = snapshot.centerGlyph()) {
            is UnifiedCenterGlyph.Wifi ->
                drawMiniWifi(
                    cx = 10.6f,
                    cy = 15.1f,
                    scale = 1.18f,
                    level = glyph.level,
                    noInternet = glyph.noInternet,
                    ink = ink,
                    thick = true,
                )
            is UnifiedCenterGlyph.CellularLabel ->
                drawCenteredBoldText(
                    text = glyph.label,
                    cx = 10.6f,
                    cy = vh / 2f,
                    textSize = if (glyph.label.length >= 3) 6.0f else 7.4f,
                    color = ink,
                )
            UnifiedCenterGlyph.Sos ->
                drawCenteredBoldText(
                    text = "SOS",
                    cx = 10.6f,
                    cy = vh / 2f,
                    textSize = 6.0f,
                    color = ink,
                )
            UnifiedCenterGlyph.None -> Unit
        }

        // Middle: 4 compact rounded signal dots.
        val emptyDots = snapshot.showEmptyDots()
        val startX = 20.0f
        val dotGap = 3.8f
        for (i in 0 until 4) {
            val dx = startX + i * dotGap
            val dy = vh / 2f
            if (emptyDots) {
                drawCircle(
                    color = ink.copy(alpha = 0.58f),
                    radius = 1.32f,
                    center = Offset(dx, dy),
                    style = Stroke(width = 0.55f),
                )
            } else {
                val lit =
                    if (snapshot.carrierChange) i == 0
                    else i < snapshot.filledBars.coerceIn(0, 4)
                drawCircle(
                    color = if (lit) ink else ink.copy(alpha = 0.25f),
                    radius = 1.42f,
                    center = Offset(dx, dy),
                )
            }
        }

        // Right: mini circular battery ring with numeric percent inside.
        val rcx = 44.2f
        val rcy = vh / 2f
        val rr = 7.8f
        drawCircle(
            color = ink.copy(alpha = 0.20f),
            radius = rr,
            center = Offset(rcx, rcy),
            style = Stroke(width = 1.95f),
        )
        drawArc(
            brush = ringBrush,
            startAngle = -90f,
            sweepAngle = 360f * (level / 100f),
            useCenter = false,
            topLeft = Offset(rcx - rr, rcy - rr),
            size = Size(rr * 2f, rr * 2f),
            style = Stroke(width = 1.95f, cap = StrokeCap.Round),
        )
        drawCenteredBoldText(
            text = level.toString(),
            cx = rcx,
            cy = rcy,
            textSize = if (level >= 100) 5.6f else 6.9f,
            color = ink,
        )

        if (isCharging) {
            drawTinyBoltBadge(
                cx = 53.8f,
                cy = 5.2f,
                boltColor = if (isDark) Color(0xFF34D399) else Color(0xFF16A34A),
                haloColor = bgPlate,
            )
        }
    }
}

private fun DrawScope.drawMiniWifi(
    cx: Float,
    cy: Float,
    scale: Float,
    level: Int,
    noInternet: Boolean,
    ink: Color,
    thick: Boolean,
) {
    val active = level.coerceIn(0, 4)
    val strokeW = if (thick) 1.15f else 0.92f
    val dimAlpha = if (noInternet) 0.45f else 0.24f
    val radii = floatArrayOf(6.1f, 4.2f, 2.35f)
    for (i in radii.indices) {
        val r = radii[i] * scale
        val threshold = 4 - i
        val lit = active >= threshold
        drawArc(
            color = ink.copy(alpha = if (lit) (if (noInternet) 0.72f else 1f) else dimAlpha),
            startAngle = -133f,
            sweepAngle = 86f,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = strokeW * scale, cap = StrokeCap.Round),
        )
    }
    drawCircle(
        color = ink.copy(alpha = if (active >= 1) (if (noInternet) 0.72f else 1f) else dimAlpha),
        radius = (if (thick) 0.92f else 0.78f) * scale,
        center = Offset(cx, cy),
    )
}

private fun DrawScope.drawTinyBoltBadge(
    cx: Float,
    cy: Float,
    boltColor: Color,
    haloColor: Color,
) {
    val path =
        Path().apply {
            moveTo(cx + 0.7f, cy - 3.3f)
            lineTo(cx - 2.1f, cy + 0.25f)
            lineTo(cx + 0.0f, cy + 0.25f)
            lineTo(cx - 0.7f, cy + 3.3f)
            lineTo(cx + 2.1f, cy - 0.25f)
            lineTo(cx + 0.0f, cy - 0.25f)
            close()
        }
    drawPath(path, color = haloColor, style = Stroke(width = 1.6f, cap = StrokeCap.Round))
    drawPath(path, color = boltColor)
}

private val boldTypeface: Typeface = Typeface.create(Typeface.DEFAULT, 700, false)

private fun DrawScope.drawCenteredBoldText(
    text: String,
    cx: Float,
    cy: Float,
    textSize: Float,
    color: Color,
) {
    drawIntoCanvas { canvas ->
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                typeface = boldTypeface
                textAlign = Paint.Align.CENTER
                this.textSize = textSize
                letterSpacing = -0.02f
                this.color = color.toArgb()
            }
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val baseline = cy - bounds.exactCenterY()
        canvas.nativeCanvas.drawText(text, cx, baseline, paint)
    }
}
