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

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(48, 255, 63, 52)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(255, 45, 40)
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(255, 192, 176)
    }
    private val dimDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(25, 9, 9)
    }

    private var mode = LedMode.MESSAGE
    private var message = ""
    private var attached = false
    private var rowCount = 0
    private var pitch = 0f
    private var backdrop: Bitmap? = null
    private var messageMask: DotMask? = null
    private var staticMask: DotMask? = null
    private var clockLines: List<String> = emptyList()
    private var scrollStartMs = 0L

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!attached || mode != LedMode.MESSAGE) return
            invalidate()
            postOnAnimation(this)
        }
    }

    private val clockRunnable = object : Runnable {
        override fun run() {
            if (!attached || mode == LedMode.MESSAGE) return
            refreshStatic(force = false)
            handler.postDelayed(this, millisUntilNextSecond())
        }
    }

    fun display(mode: LedMode, message: String = "") {
        removeCallbacks(frameRunnable)
        handler.removeCallbacks(clockRunnable)
        this.mode = mode
        this.message = LedDisplayFormatter.normalizeMessage(message)
        clockLines = emptyList()
        if (rowCount > 0) {
            rebuildContent()
        }
        if (attached) {
            startScheduling()
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        if (rowCount > 0) {
            rebuildContent()
        }
        startScheduling()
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

        val targetPitch = density * DOT_PITCH_DP
        rowCount = (height / targetPitch).roundToInt().coerceIn(MIN_ROWS, MAX_ROWS)
        pitch = height.toFloat() / rowCount
        rebuildBackdrop(width, height)
        rebuildContent()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val background = backdrop ?: return
        canvas.drawBitmap(background, 0f, 0f, null)

        when (mode) {
            LedMode.MESSAGE -> {
                val mask = messageMask ?: return
                val gapColumns = rowCount * REPEAT_GAP_ROWS
                val periodPx = (mask.width + gapColumns) * pitch
                val elapsedMs = SystemClock.uptimeMillis() - scrollStartMs
                val shiftPx = LedScrollMath.shiftPx(
                    elapsedMs,
                    density * SCROLL_SPEED_DP_PER_SECOND,
                    periodPx,
                )
                val startX = width - shiftPx
                for (copy in LedScrollMath.copyRange(width.toFloat(), shiftPx, periodPx)) {
                    drawMask(canvas, mask, startX + copy * periodPx)
                }
            }
            else -> {
                val mask = staticMask ?: return
                val left = (width - mask.width * pitch) / 2f
                drawMask(canvas, mask, left)
            }
        }
    }

    private fun startScheduling() {
        removeCallbacks(frameRunnable)
        handler.removeCallbacks(clockRunnable)
        if (!attached) return
        if (mode == LedMode.MESSAGE) {
            scrollStartMs = SystemClock.uptimeMillis()
            postOnAnimation(frameRunnable)
        } else {
            handler.postDelayed(clockRunnable, millisUntilNextSecond())
        }
    }

    private fun millisUntilNextSecond(): Long {
        return SECOND_MS - SystemClock.uptimeMillis() % SECOND_MS
    }

    private fun rebuildContent() {
        if (pitch <= 0f || rowCount <= 0) return
        when (mode) {
            LedMode.MESSAGE -> {
                messageMask = buildMask(
                    lines = listOf(message),
                    typeface = messageTypeface,
                    textSize = rowCount * MESSAGE_TEXT_HEIGHT,
                    lineGap = 0f,
                    padding = MESSAGE_PADDING_DOTS,
                )
                staticMask = null
                scrollStartMs = SystemClock.uptimeMillis()
            }
            else -> {
                messageMask = null
                refreshStatic(force = true)
            }
        }
    }

    private fun refreshStatic(force: Boolean) {
        val lines = LedDisplayFormatter.frame(mode, message, LocalDateTime.now()).lines
        if (!force && lines == clockLines) return
        clockLines = lines
        staticMask = if (pitch <= 0f || rowCount <= 0) null else buildStaticMask(lines)
        invalidate()
    }

    private fun buildStaticMask(lines: List<String>): DotMask? {
        if (lines.isEmpty()) return null

        val probe = textPaint(clockTypeface, PROBE_TEXT_SIZE)
        val widestAtProbe = lines.maxOf { probe.measureText(it) }
        if (widestAtProbe <= 0f) return null

        val boardColumns = ceil(width / pitch).toInt()
        val availableColumns = max(MIN_STATIC_COLUMNS, boardColumns - STATIC_HORIZONTAL_MARGIN)
        val widthLimit = availableColumns * PROBE_TEXT_SIZE / widestAtProbe

        val metrics = probe.fontMetrics
        val metricHeightRatio = (metrics.descent - metrics.ascent) / PROBE_TEXT_SIZE
        val heightLimit = rowCount * STATIC_HEIGHT_BUDGET /
            (lines.size * metricHeightRatio + max(0, lines.size - 1) * STATIC_LINE_GAP_RATIO)
        val desiredSize = if (mode == LedMode.TIME) {
            rowCount * TIME_TEXT_HEIGHT
        } else {
            rowCount * DATE_TIME_TEXT_HEIGHT
        }
        val textSize = minOf(desiredSize, widthLimit, heightLimit).coerceAtLeast(1f)

        return buildMask(
            lines = lines,
            typeface = clockTypeface,
            textSize = textSize,
            lineGap = textSize * STATIC_LINE_GAP_RATIO,
            padding = STATIC_PADDING_DOTS,
        )
    }

    private fun buildMask(
        lines: List<String>,
        typeface: Typeface,
        textSize: Float,
        lineGap: Float,
        padding: Int,
    ): DotMask? {
        if (rowCount <= 0 || lines.isEmpty()) return null
        val paint = textPaint(typeface, textSize)
        val widths = lines.map { paint.measureText(it) }
        val widest = widths.maxOrNull() ?: 0f
        if (widest <= 0f) return null

        val maskWidth = ceil(widest).toInt() + padding * 2
        val bitmap = Bitmap.createBitmap(maskWidth, rowCount, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val metrics = paint.fontMetrics
        val lineHeight = metrics.descent - metrics.ascent
        val blockHeight = lineHeight * lines.size + lineGap * max(0, lines.size - 1)
        val firstBaseline = (rowCount - blockHeight) / 2f - metrics.ascent

        lines.forEachIndexed { index, line ->
            val left = (maskWidth - widths[index]) / 2f
            val baseline = firstBaseline + index * (lineHeight + lineGap)
            canvas.drawText(line, left, baseline, paint)
        }

        val pixels = IntArray(maskWidth * rowCount)
        bitmap.getPixels(pixels, 0, maskWidth, 0, 0, maskWidth, rowCount)
        bitmap.recycle()

        val rows = Array(rowCount) { BooleanArray(maskWidth) }
        for (row in 0 until rowCount) {
            val offset = row * maskWidth
            for (column in 0 until maskWidth) {
                if (Color.alpha(pixels[offset + column]) >= LIT_ALPHA_THRESHOLD) {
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

    private fun rebuildBackdrop(width: Int, height: Int) {
        backdrop?.recycle()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val radius = pitch * DIM_DOT_RADIUS
        val columns = ceil(width / pitch).toInt()
        for (row in 0 until rowCount) {
            val centerY = (row + 0.5f) * pitch
            for (column in 0 until columns) {
                val centerX = (column + 0.5f) * pitch
                canvas.drawCircle(centerX, centerY, radius, dimDotPaint)
            }
        }
        backdrop = bitmap
    }

    private fun drawMask(canvas: Canvas, mask: DotMask, originX: Float) {
        val maskWidth = mask.width * pitch
        if (originX >= width || originX + maskWidth <= 0f) return

        val firstColumn = max(0, floor(-originX / pitch).toInt() - 1)
        val lastColumn = min(mask.width - 1, ceil((width - originX) / pitch).toInt() + 1)
        if (firstColumn > lastColumn) return

        val glowRadius = pitch * GLOW_RADIUS
        val bodyRadius = pitch * LIT_DOT_RADIUS
        val coreRadius = pitch * CORE_RADIUS
        for (row in 0 until rowCount) {
            val litRow = mask.rows[row]
            val centerY = (row + 0.5f) * pitch
            for (column in firstColumn..lastColumn) {
                if (!litRow[column]) continue
                val centerX = originX + (column + 0.5f) * pitch
                if (centerX + glowRadius < 0f || centerX - glowRadius > width) continue
                canvas.drawCircle(centerX, centerY, glowRadius, glowPaint)
                canvas.drawCircle(centerX, centerY, bodyRadius, bodyPaint)
                canvas.drawCircle(centerX, centerY, coreRadius, corePaint)
            }
        }
    }

    private class DotMask(
        val width: Int,
        val rows: Array<BooleanArray>,
    )

    private companion object {
        const val DOT_PITCH_DP = 6.5f
        const val MIN_ROWS = 24
        const val MAX_ROWS = 72
        const val SECOND_MS = 1000L
        const val SCROLL_SPEED_DP_PER_SECOND = 180f
        const val REPEAT_GAP_ROWS = 1
        const val MESSAGE_TEXT_HEIGHT = 0.88f
        const val TIME_TEXT_HEIGHT = 1.15f
        const val DATE_TIME_TEXT_HEIGHT = 0.85f
        const val STATIC_HEIGHT_BUDGET = 0.86f
        const val STATIC_LINE_GAP_RATIO = 0.12f
        const val STATIC_HORIZONTAL_MARGIN = 4
        const val MIN_STATIC_COLUMNS = 16
        const val MESSAGE_PADDING_DOTS = 2
        const val STATIC_PADDING_DOTS = 1
        const val PROBE_TEXT_SIZE = 100f
        const val LIT_ALPHA_THRESHOLD = 96
        const val GLOW_RADIUS = 0.53f
        const val LIT_DOT_RADIUS = 0.36f
        const val CORE_RADIUS = 0.135f
        const val DIM_DOT_RADIUS = 0.30f
    }
}
