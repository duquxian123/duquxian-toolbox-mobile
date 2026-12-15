package com.duquxian.toolbox.led

import android.content.Context
import android.graphics.Bitmap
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
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class LedMarqueeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val messageTypeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val clockTypeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val handler = Handler(Looper.getMainLooper())

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dimDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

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

    private var rowCount = 0
    private var columnCount = 0
    private var pitch = 0f
    private var borderFirstColumn = 0
    private var borderLastColumn = 0
    private var borderFirstRow = 0
    private var borderLastRow = 0
    private var viewport = Viewport(0f, 0f, 0f, 0f, 0, 0)
    private var backdrop: Bitmap? = null
    private var contentMask: DotMask? = null
    private var formattedLines: List<String> = emptyList()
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
        contentMask = null
        applyColors()
        if (viewWidth > 0 && viewHeight > 0) {
            rebuildGeometry()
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
        if (config.borderEnabled && viewWidth > 0 && viewHeight > 0) {
            rebuildGeometry()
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
            rebuildGeometry()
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
        rebuildGeometry()
        if (attached) {
            startScheduling(resetScroll = false)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val background = backdrop ?: return
        canvas.drawBitmap(background, 0f, 0f, null)
        val mask = contentMask ?: return
        if (viewport.rows <= 0 || viewport.columns <= 0) return

        canvas.save()
        canvas.clipRect(viewport.left, viewport.top, viewport.right, viewport.bottom)
        when (config.motion) {
            LedMotion.SCROLL -> drawScrollingContent(canvas, mask)
            LedMotion.STATIC -> drawStaticContent(canvas, mask)
        }
        canvas.restore()
    }

    private fun drawScrollingContent(canvas: Canvas, mask: DotMask) {
        val gapColumns = viewport.rows * REPEAT_GAP_ROWS
        val periodPx = (mask.width + gapColumns) * pitch
        val elapsedMs = SystemClock.uptimeMillis() - scrollStartMs
        val speedPxPerSecond = density * BASE_SCROLL_SPEED_DP_PER_SECOND * config.speed.multiplier
        val shiftPx = LedScrollMath.shiftPx(elapsedMs, speedPxPerSecond, periodPx)
        val viewportWidth = viewport.right - viewport.left
        val startX = viewport.right - shiftPx
        for (copy in LedScrollMath.copyRange(viewportWidth, shiftPx, periodPx)) {
            drawMask(canvas, mask, startX + copy * periodPx, viewport.top)
        }
    }

    private fun drawStaticContent(canvas: Canvas, mask: DotMask) {
        val maskWidthPx = mask.width * pitch
        val maskHeightPx = mask.rows.size * pitch
        val left = viewport.left + ((viewport.right - viewport.left) - maskWidthPx) / 2f
        val top = viewport.top + ((viewport.bottom - viewport.top) - maskHeightPx) / 2f
        drawMask(canvas, mask, left, top)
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
        val colors = LedColorRendering.colorsFor(config.color.rgb)
        glowPaint.color = colors.glowArgb
        bodyPaint.color = colors.bodyArgb
        corePaint.color = colors.coreArgb
        dimDotPaint.color = colors.dimArgb
    }

    private fun rebuildGeometry() {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val targetPitch = density * BASE_DOT_PITCH_DP / config.density.multiplier
        rowCount = (viewHeight / targetPitch).roundToInt().coerceIn(MIN_ROWS, MAX_ROWS)
        pitch = viewHeight.toFloat() / rowCount
        columnCount = ceil(viewWidth / pitch).toInt()
        computeViewport()
        rebuildBackdrop()
        rebuildContent(resetScroll = true)
    }

    private fun computeViewport() {
        if (!config.borderEnabled) {
            borderFirstColumn = 0
            borderLastColumn = columnCount - 1
            borderFirstRow = 0
            borderLastRow = rowCount - 1
            val columns = floor(viewWidth / pitch + FIT_EPSILON).toInt().coerceAtLeast(1)
            viewport = Viewport(
                left = 0f,
                top = 0f,
                right = viewWidth.toFloat(),
                bottom = viewHeight.toFloat(),
                rows = rowCount,
                columns = columns,
            )
            return
        }

        var firstColumn = ceil(cutoutLeft / pitch).toInt().coerceIn(0, columnCount - 1)
        var lastColumn = floor((viewWidth - cutoutRight) / pitch - 1f).toInt()
            .coerceIn(firstColumn, columnCount - 1)
        var firstRow = ceil(cutoutTop / pitch).toInt().coerceIn(0, rowCount - 1)
        var lastRow = floor((viewHeight - cutoutBottom) / pitch - 1f).toInt()
            .coerceIn(firstRow, rowCount - 1)

        if (lastColumn - firstColumn < MIN_BORDER_SPAN || lastRow - firstRow < MIN_BORDER_SPAN) {
            firstColumn = 0
            lastColumn = columnCount - 1
            firstRow = 0
            lastRow = rowCount - 1
        }

        borderFirstColumn = firstColumn
        borderLastColumn = lastColumn
        borderFirstRow = firstRow
        borderLastRow = lastRow
        val columns = (lastColumn - firstColumn - CONTENT_INSET_COLUMNS).coerceAtLeast(1)
        val rows = (lastRow - firstRow - CONTENT_INSET_COLUMNS).coerceAtLeast(1)
        val left = (firstColumn + 0.5f + CONTENT_INSET_COLUMNS / 2f) * pitch
        val top = (firstRow + 0.5f + CONTENT_INSET_COLUMNS / 2f) * pitch
        val right = (lastColumn + 0.5f - CONTENT_INSET_COLUMNS / 2f) * pitch
        val bottom = (lastRow + 0.5f - CONTENT_INSET_COLUMNS / 2f) * pitch
        viewport = Viewport(left, top, right, bottom, rows, columns)
    }

    private fun rebuildContent(resetScroll: Boolean) {
        if (pitch <= 0f || viewport.rows <= 0) return
        formattedLines = when (mode) {
            LedMode.MESSAGE -> listOf(message).filter(String::isNotEmpty)
            else -> LedDisplayFormatter.frame(mode, message, LocalDateTime.now()).lines
        }
        contentMask = buildContentMask(formattedLines)
        if (config.motion == LedMotion.SCROLL && resetScroll) {
            scrollStartMs = SystemClock.uptimeMillis()
        }
    }

    private fun refreshLiveContent() {
        if (mode == LedMode.MESSAGE) return
        val lines = LedDisplayFormatter.frame(mode, message, LocalDateTime.now()).lines
        if (lines == formattedLines) return
        formattedLines = lines
        contentMask = buildContentMask(lines)
        invalidate()
    }

    private fun buildContentMask(lines: List<String>): DotMask? {
        if (lines.isEmpty()) return null
        return when (config.motion) {
            LedMotion.SCROLL -> buildScrollingMask(lines)
            LedMotion.STATIC -> buildStaticMask(lines)
        }
    }

    private fun buildScrollingMask(lines: List<String>): DotMask? {
        val isMessage = mode == LedMode.MESSAGE
        val typeface = if (isMessage) messageTypeface else clockTypeface
        val desiredSize = viewport.rows * when (mode) {
            LedMode.MESSAGE -> MESSAGE_TEXT_HEIGHT
            LedMode.TIME -> TIME_TEXT_HEIGHT
            LedMode.DATE_TIME -> DATE_TIME_TEXT_HEIGHT
        }
        val lineGapRatio = if (isMessage) 0f else CLOCK_LINE_GAP_RATIO
        var textSize = desiredSize
        if (lines.size > 1) {
            val probe = textPaint(typeface, PROBE_TEXT_SIZE)
            val metrics = probe.fontMetrics
            val metricHeightRatio = (metrics.descent - metrics.ascent) / PROBE_TEXT_SIZE
            textSize = LedLayoutMath.fitHeightForLines(
                desiredSize = desiredSize,
                rows = viewport.rows,
                budgetRatio = SCROLL_MULTILINE_HEIGHT_BUDGET,
                lineCount = lines.size,
                metricHeightRatio = metricHeightRatio,
                lineGapRatio = lineGapRatio,
            )
        }
        return buildMask(
            lines = lines,
            typeface = typeface,
            textSize = textSize.coerceAtLeast(MIN_TEXT_SIZE_DOTS),
            lineGap = textSize * lineGapRatio,
            padding = SCROLL_PADDING_DOTS,
            maskRows = viewport.rows,
        )
    }

    private fun buildStaticMask(lines: List<String>): DotMask? {
        val isMessage = mode == LedMode.MESSAGE
        val typeface = if (isMessage) messageTypeface else clockTypeface
        val desiredSize = viewport.rows * when (mode) {
            LedMode.MESSAGE -> MESSAGE_TEXT_HEIGHT
            LedMode.TIME -> TIME_TEXT_HEIGHT
            LedMode.DATE_TIME -> DATE_TIME_TEXT_HEIGHT
        }
        val padding = if (isMessage) MESSAGE_PADDING_DOTS else STATIC_PADDING_DOTS
        val lineGapRatio = if (isMessage) 0f else CLOCK_LINE_GAP_RATIO
        val probe = textPaint(typeface, PROBE_TEXT_SIZE)
        val widestAtProbe = lines.maxOf { probe.measureText(it) }
        if (widestAtProbe <= 0f) return null

        val availableColumns = max(1, viewport.columns - padding * 2 - STATIC_WIDTH_SAFETY_COLUMNS)
        var textSize = LedLayoutMath.fitToWidth(
            desiredSize = desiredSize,
            availableColumns = availableColumns,
            widestTextAtProbe = widestAtProbe,
            probeSize = PROBE_TEXT_SIZE,
        )
        if (lines.size > 1) {
            val metrics = probe.fontMetrics
            val metricHeightRatio = (metrics.descent - metrics.ascent) / PROBE_TEXT_SIZE
            textSize = min(
                textSize,
                LedLayoutMath.fitHeightForLines(
                    desiredSize = desiredSize,
                    rows = viewport.rows,
                    budgetRatio = STATIC_MULTILINE_HEIGHT_BUDGET,
                    lineCount = lines.size,
                    metricHeightRatio = metricHeightRatio,
                    lineGapRatio = lineGapRatio,
                ),
            )
        }
        textSize = textSize.coerceAtLeast(MIN_TEXT_SIZE_DOTS)
        return buildMask(
            lines = lines,
            typeface = typeface,
            textSize = textSize,
            lineGap = textSize * lineGapRatio,
            padding = padding,
            maskRows = viewport.rows,
        )
    }

    private fun buildMask(
        lines: List<String>,
        typeface: Typeface,
        textSize: Float,
        lineGap: Float,
        padding: Int,
        maskRows: Int,
    ): DotMask? {
        if (maskRows <= 0 || lines.isEmpty()) return null
        val paint = textPaint(typeface, textSize)
        val widths = lines.map { paint.measureText(it) }
        val widest = widths.maxOrNull() ?: 0f
        if (widest <= 0f) return null

        val maskWidth = ceil(widest).toInt() + padding * 2
        val bitmap = Bitmap.createBitmap(maskWidth, maskRows, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val metrics = paint.fontMetrics
        val lineHeight = metrics.descent - metrics.ascent
        val blockHeight = lineHeight * lines.size + lineGap * max(0, lines.size - 1)
        val firstBaseline = (maskRows - blockHeight) / 2f - metrics.ascent

        lines.forEachIndexed { index, line ->
            val left = (maskWidth - widths[index]) / 2f
            val baseline = firstBaseline + index * (lineHeight + lineGap)
            canvas.drawText(line, left, baseline, paint)
        }

        val pixels = IntArray(maskWidth * maskRows)
        bitmap.getPixels(pixels, 0, maskWidth, 0, 0, maskWidth, maskRows)
        bitmap.recycle()

        val alphaThreshold = when {
            textSize < TINY_TEXT_DOTS -> TINY_LIT_ALPHA_THRESHOLD
            textSize < SMALL_TEXT_DOTS -> SMALL_LIT_ALPHA_THRESHOLD
            else -> LIT_ALPHA_THRESHOLD
        }
        val rows = Array(maskRows) { BooleanArray(maskWidth) }
        for (row in 0 until maskRows) {
            val offset = row * maskWidth
            for (column in 0 until maskWidth) {
                if (Color.alpha(pixels[offset + column]) >= alphaThreshold) {
                    rows[row][column] = true
                }
            }
        }
        return DotMask(maskWidth, rows)
    }

    private fun textPaint(typeface: Typeface, textSize: Float): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSize
            color = Color.WHITE
        }
    }

    private fun rebuildBackdrop() {
        backdrop?.recycle()
        val bitmap = Bitmap.createBitmap(viewWidth, viewHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val dimRadius = pitch * DIM_DOT_RADIUS
        for (row in 0 until rowCount) {
            val centerY = (row + 0.5f) * pitch
            for (column in 0 until columnCount) {
                val centerX = (column + 0.5f) * pitch
                canvas.drawCircle(centerX, centerY, dimRadius, dimDotPaint)
            }
        }
        if (config.borderEnabled) {
            drawBorder(canvas)
        }
        backdrop = bitmap
    }

    private fun drawBorder(canvas: Canvas) {
        val radii = radii()
        for (column in borderFirstColumn..borderLastColumn) {
            val centerX = (column + 0.5f) * pitch
            drawLedDot(canvas, centerX, (borderFirstRow + 0.5f) * pitch, radii)
            drawLedDot(canvas, centerX, (borderLastRow + 0.5f) * pitch, radii)
        }
        for (row in borderFirstRow + 1 until borderLastRow) {
            val centerY = (row + 0.5f) * pitch
            drawLedDot(canvas, (borderFirstColumn + 0.5f) * pitch, centerY, radii)
            drawLedDot(canvas, (borderLastColumn + 0.5f) * pitch, centerY, radii)
        }
    }

    private fun radii(): DotRadii {
        return DotRadii(
            glow = pitch * GLOW_RADIUS,
            body = pitch * LIT_DOT_RADIUS,
            core = pitch * CORE_RADIUS,
        )
    }

    private fun drawLedDot(canvas: Canvas, centerX: Float, centerY: Float, radii: DotRadii) {
        canvas.drawCircle(centerX, centerY, radii.glow, glowPaint)
        canvas.drawCircle(centerX, centerY, radii.body, bodyPaint)
        canvas.drawCircle(centerX, centerY, radii.core, corePaint)
    }

    private fun drawMask(canvas: Canvas, mask: DotMask, originX: Float, originY: Float) {
        val maskWidthPx = mask.width * pitch
        if (originX >= viewport.right || originX + maskWidthPx <= viewport.left) return

        val firstColumn = max(0, floor((viewport.left - originX) / pitch).toInt() - 1)
        val lastColumn = min(mask.width - 1, ceil((viewport.right - originX) / pitch).toInt() + 1)
        if (firstColumn > lastColumn) return

        val radii = radii()
        for (row in mask.rows.indices) {
            val litRow = mask.rows[row]
            val centerY = originY + (row + 0.5f) * pitch
            if (centerY + radii.glow < viewport.top || centerY - radii.glow > viewport.bottom) continue
            for (column in firstColumn..lastColumn) {
                if (!litRow[column]) continue
                val centerX = originX + (column + 0.5f) * pitch
                if (centerX + radii.glow < viewport.left || centerX - radii.glow > viewport.right) continue
                drawLedDot(canvas, centerX, centerY, radii)
            }
        }
    }

    private data class Viewport(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val rows: Int,
        val columns: Int,
    )

    private data class DotRadii(
        val glow: Float,
        val body: Float,
        val core: Float,
    )

    private class DotMask(
        val width: Int,
        val rows: Array<BooleanArray>,
    )

    private companion object {
        const val BASE_DOT_PITCH_DP = 6.5f
        const val MIN_ROWS = 24
        const val MAX_ROWS = 104
        const val SECOND_MS = 1000L
        const val BASE_SCROLL_SPEED_DP_PER_SECOND = 180f
        const val REPEAT_GAP_ROWS = 1
        const val MESSAGE_TEXT_HEIGHT = 0.88f
        const val TIME_TEXT_HEIGHT = 1.15f
        const val DATE_TIME_TEXT_HEIGHT = 0.85f
        const val STATIC_MULTILINE_HEIGHT_BUDGET = 0.86f
        const val SCROLL_MULTILINE_HEIGHT_BUDGET = 0.88f
        const val CLOCK_LINE_GAP_RATIO = 0.12f
        const val STATIC_WIDTH_SAFETY_COLUMNS = 1
        const val MESSAGE_PADDING_DOTS = 2
        const val STATIC_PADDING_DOTS = 2
        const val SCROLL_PADDING_DOTS = 2
        const val MIN_TEXT_SIZE_DOTS = 0.25f
        const val PROBE_TEXT_SIZE = 100f
        const val LIT_ALPHA_THRESHOLD = 96
        const val TINY_TEXT_DOTS = 1.5f
        const val SMALL_TEXT_DOTS = 3f
        const val TINY_LIT_ALPHA_THRESHOLD = 16
        const val SMALL_LIT_ALPHA_THRESHOLD = 48
        const val GLOW_RADIUS = 0.53f
        const val LIT_DOT_RADIUS = 0.36f
        const val CORE_RADIUS = 0.135f
        const val DIM_DOT_RADIUS = 0.30f
        const val CONTENT_INSET_COLUMNS = 4
        const val MIN_BORDER_SPAN = 8
        const val FIT_EPSILON = 0.0001f
    }
}
