package com.duquxian.toolbox.led

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import java.time.LocalDateTime
import kotlin.math.max

class LedMarqueeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val messageTypeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val clockTypeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val handler = Handler(Looper.getMainLooper())

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.LEFT
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * BORDER_STROKE_DP
    }

    private var mode = LedMode.MESSAGE
    private var message = ""
    private var config = LedDisplayConfig()
    private var attached = false
    private var viewWidth = 0
    private var viewHeight = 0
    private var cutoutLeft = 0
    private var cutoutTop = 0
    private var cutoutRight = 0
    private var cutoutBottom = 0

    private var frameLeft = 0f
    private var frameTop = 0f
    private var frameRight = 0f
    private var frameBottom = 0f
    private var contentLeft = 0f
    private var contentTop = 0f
    private var contentRight = 0f
    private var contentBottom = 0f

    private var formattedLines: List<String> = emptyList()
    private var lineWidths: List<Float> = emptyList()
    private var contentWidthPx = 0f
    private var textSizePx = 0f
    private var lineHeightPx = 0f
    private var lineGapPx = 0f
    private var firstBaselineOffset = 0f
    private var scrollStartMs = 0L

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!attached || config.motion != LedMotion.SCROLL) return
            invalidate()
            postOnAnimation(this)
        }
    }

    private val clockRunnable = object : Runnable {
        override fun run() {
            if (!attached || mode == LedMode.MESSAGE) return
            refreshLiveContent()
            handler.postDelayed(this, millisUntilNextSecond())
        }
    }

    fun display(
        mode: LedMode,
        message: String = "",
        config: LedDisplayConfig = LedDisplayConfig(),
    ) {
        removeCallbacks(frameRunnable)
        handler.removeCallbacks(clockRunnable)
        this.mode = mode
        this.message = LedDisplayFormatter.normalizeMessage(message)
        this.config = config
        formattedLines = emptyList()
        applyColors()
        if (viewWidth > 0 && viewHeight > 0) {
            rebuildLayout()
        }
        if (attached) {
            startScheduling(resetScroll = false)
        }
        invalidate()
    }

    fun setCutoutInsets(left: Int, top: Int, right: Int, bottom: Int) {
        if (left == cutoutLeft && top == cutoutTop && right == cutoutRight && bottom == cutoutBottom) {
            return
        }
        cutoutLeft = left
        cutoutTop = top
        cutoutRight = right
        cutoutBottom = bottom
        if (viewWidth > 0 && viewHeight > 0) {
            rebuildLayout()
            if (attached) {
                startScheduling(resetScroll = false)
            }
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        if (viewWidth > 0 && viewHeight > 0) {
            rebuildLayout()
        }
        startScheduling(resetScroll = false)
    }

    override fun onDetachedFromWindow() {
        attached = false
        removeCallbacks(frameRunnable)
        handler.removeCallbacks(clockRunnable)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (width <= 0 || height <= 0) return
        viewWidth = width
        viewHeight = height
        rebuildLayout()
        if (attached) {
            startScheduling(resetScroll = false)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        if (formattedLines.isEmpty() || textSizePx <= 0f || contentWidthPx <= 0f) {
            drawBorder(canvas)
            return
        }
        if (contentRight <= contentLeft || contentBottom <= contentTop) return

        canvas.save()
        canvas.clipRect(frameLeft, frameTop, frameRight, frameBottom)
        when (config.motion) {
            LedMotion.SCROLL -> drawScrollingContent(canvas)
            LedMotion.STATIC -> drawStaticContent(canvas)
        }
        canvas.restore()
        drawBorder(canvas)
    }

    private fun drawScrollingContent(canvas: Canvas) {
        val availableHeight = contentBottom - contentTop
        val gapPx = availableHeight * REPEAT_GAP_HEIGHT_RATIO
        val periodPx = contentWidthPx + gapPx
        if (periodPx <= 0f) return
        val elapsedMs = SystemClock.uptimeMillis() - scrollStartMs
        val speedPxPerSecond = density * BASE_SCROLL_SPEED_DP_PER_SECOND * config.speed.multiplier
        val shiftPx = LedScrollMath.shiftPx(elapsedMs, speedPxPerSecond, periodPx)
        val viewportWidth = contentRight - contentLeft
        val startX = contentRight - shiftPx
        val firstBaseline = contentTop + firstBaselineOffset
        for (copy in LedScrollMath.copyRange(viewportWidth, shiftPx, periodPx)) {
            val originX = startX + copy * periodPx
            formattedLines.forEachIndexed { index, line ->
                val lineX = originX + (contentWidthPx - lineWidths[index]) / 2f
                val baseline = firstBaseline + index * (lineHeightPx + lineGapPx)
                canvas.drawText(line, lineX, baseline, textPaint)
            }
        }
    }

    private fun drawStaticContent(canvas: Canvas) {
        val availableWidth = contentRight - contentLeft
        val firstBaseline = contentTop + firstBaselineOffset
        formattedLines.forEachIndexed { index, line ->
            val lineX = contentLeft + (availableWidth - lineWidths[index]) / 2f
            val baseline = firstBaseline + index * (lineHeightPx + lineGapPx)
            canvas.drawText(line, lineX, baseline, textPaint)
        }
    }

    private fun drawBorder(canvas: Canvas) {
        if (!config.borderEnabled || frameRight <= frameLeft || frameBottom <= frameTop) return
        val radius = density * BORDER_CORNER_RADIUS_DP
        canvas.drawRoundRect(
            frameLeft,
            frameTop,
            frameRight,
            frameBottom,
            radius,
            radius,
            borderPaint,
        )
    }

    private fun startScheduling(resetScroll: Boolean) {
        removeCallbacks(frameRunnable)
        handler.removeCallbacks(clockRunnable)
        if (!attached) return
        if (config.motion == LedMotion.SCROLL) {
            if (resetScroll) {
                scrollStartMs = SystemClock.uptimeMillis()
            }
            postOnAnimation(frameRunnable)
        }
        if (mode != LedMode.MESSAGE) {
            handler.postDelayed(clockRunnable, millisUntilNextSecond())
        }
    }

    private fun millisUntilNextSecond(): Long {
        return SECOND_MS - SystemClock.uptimeMillis() % SECOND_MS
    }

    private fun applyColors() {
        borderPaint.color = LedColorRendering.colorsFor(config.color.rgb).bodyArgb
    }

    private fun rebuildLayout() {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val edge = density * EDGE_PADDING_DP
        frameLeft = cutoutLeft + edge
        frameTop = cutoutTop + edge
        frameRight = viewWidth - cutoutRight - edge
        frameBottom = viewHeight - cutoutBottom - edge
        val borderInset = if (config.borderEnabled) {
            density * BORDER_GAP_DP + borderPaint.strokeWidth / 2f
        } else {
            0f
        }
        contentLeft = frameLeft + borderInset
        contentTop = frameTop + borderInset
        contentRight = frameRight - borderInset
        contentBottom = frameBottom - borderInset
        refreshFormattedLines(resetScroll = true)
    }

    private fun refreshFormattedLines(resetScroll: Boolean) {
        formattedLines = when (mode) {
            LedMode.MESSAGE -> listOf(message).filter(String::isNotEmpty)
            else -> LedDisplayFormatter.frame(mode, message, LocalDateTime.now()).lines
        }
        updateTypography(resetScroll = resetScroll)
    }

    private fun refreshLiveContent() {
        if (mode == LedMode.MESSAGE) return
        val lines = LedDisplayFormatter.frame(mode, message, LocalDateTime.now()).lines
        if (lines == formattedLines) return
        formattedLines = lines
        updateTypography(resetScroll = false)
    }

    private fun updateTypography(resetScroll: Boolean) {
        val colors = LedColorRendering.colorsFor(config.color.rgb)
        borderPaint.color = colors.bodyArgb
        val availableWidth = contentRight - contentLeft
        val availableHeight = contentBottom - contentTop
        if (formattedLines.isEmpty() || availableWidth <= 0f || availableHeight <= 0f) {
            lineWidths = emptyList()
            contentWidthPx = 0f
            textSizePx = 0f
            lineHeightPx = 0f
            lineGapPx = 0f
            firstBaselineOffset = 0f
            invalidate()
            return
        }

        val isMessage = mode == LedMode.MESSAGE
        val typeface = if (isMessage) messageTypeface else clockTypeface
        val probePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = PROBE_TEXT_SIZE
        }
        val probeMetrics = probePaint.fontMetrics
        val metricHeightRatio = (probeMetrics.descent - probeMetrics.ascent) / PROBE_TEXT_SIZE
        val widestAtProbe = formattedLines.maxOf { probePaint.measureText(it) }
        val progress = densityProgress()
        val sizeScale = MIN_SIZE_SCALE + SIZE_SCALE_RANGE * progress
        val baseRatio = when (mode) {
            LedMode.MESSAGE -> MESSAGE_SIZE_RATIO
            LedMode.TIME -> TIME_SIZE_RATIO
            LedMode.DATE_TIME -> DATE_TIME_SIZE_RATIO
        }
        var textSize = availableHeight * baseRatio * sizeScale
        if (config.motion == LedMotion.STATIC && widestAtProbe > 0f) {
            textSize = LedLayoutMath.fitToWidth(
                desiredSize = textSize,
                availableColumns = availableWidth.toInt().coerceAtLeast(1),
                widestTextAtProbe = widestAtProbe,
                probeSize = PROBE_TEXT_SIZE,
            )
        }
        val lineGapRatio = if (isMessage) 0f else CLOCK_LINE_GAP_RATIO
        val heightBudget = if (formattedLines.size > 1) {
            MIN_MULTILINE_BUDGET + MULTILINE_BUDGET_RANGE * progress
        } else {
            1f
        }
        textSize = LedLayoutMath.fitHeightForLines(
            desiredSize = textSize,
            rows = availableHeight.toInt().coerceAtLeast(1),
            budgetRatio = heightBudget,
            lineCount = formattedLines.size,
            metricHeightRatio = metricHeightRatio,
            lineGapRatio = lineGapRatio,
        ).coerceAtLeast(MIN_TEXT_SIZE_PX)
        applyTextPaint(typeface, textSize, isMessage, colors)

        textSizePx = textSize
        val metrics = textPaint.fontMetrics
        lineHeightPx = metrics.descent - metrics.ascent
        lineGapPx = textSize * lineGapRatio
        val blockHeight = lineHeightPx * formattedLines.size +
            lineGapPx * max(0, formattedLines.size - 1)
        firstBaselineOffset = (availableHeight - blockHeight) / 2f - metrics.ascent
        lineWidths = formattedLines.map { textPaint.measureText(it) }
        contentWidthPx = lineWidths.maxOrNull() ?: 0f
        if (config.motion == LedMotion.SCROLL && resetScroll) {
            scrollStartMs = SystemClock.uptimeMillis()
        }
        invalidate()
    }

    private fun applyTextPaint(
        typeface: Typeface,
        textSize: Float,
        isMessage: Boolean,
        colors: LedRenderedColors,
    ) {
        textPaint.typeface = typeface
        textPaint.textSize = textSize
        textPaint.color = colors.bodyArgb
        textPaint.fontFeatureSettings = if (isMessage) null else "tnum"
        textPaint.setShadowLayer(
            textSize * GLOW_RADIUS_RATIO,
            0f,
            0f,
            colors.glowArgb,
        )
    }

    private fun densityProgress(): Float {
        val min = LedDensity.VERY_SPARSE.multiplier
        val max = LedDensity.VERY_DENSE.multiplier
        return ((config.density.multiplier - min) / (max - min)).coerceIn(0f, 1f)
    }

    private companion object {
        const val BASE_SCROLL_SPEED_DP_PER_SECOND = 180f
        const val EDGE_PADDING_DP = 20f
        const val BORDER_GAP_DP = 14f
        const val BORDER_STROKE_DP = 3f
        const val BORDER_CORNER_RADIUS_DP = 24f
        const val GLOW_RADIUS_RATIO = 0.08f
        const val PROBE_TEXT_SIZE = 100f
        const val CLOCK_LINE_GAP_RATIO = 0.12f
        const val MESSAGE_SIZE_RATIO = 0.86f
        const val TIME_SIZE_RATIO = 0.96f
        const val DATE_TIME_SIZE_RATIO = 0.84f
        const val MIN_SIZE_SCALE = 0.72f
        const val SIZE_SCALE_RANGE = 0.28f
        const val MIN_MULTILINE_BUDGET = 0.82f
        const val MULTILINE_BUDGET_RANGE = 0.14f
        const val REPEAT_GAP_HEIGHT_RATIO = 0.8f
        const val SECOND_MS = 1000L
        const val MIN_TEXT_SIZE_PX = 1f
    }
}
