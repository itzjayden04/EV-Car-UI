package com.example.evcarui.health

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import com.example.evcarui.R

/**
 * State of health over the warranty period: measured records as a solid line,
 * the model's projection to the end of the warranty as a dashed line, and the
 * 70 % warranty limit.
 */
class DegradationChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    /** A point: years since new, state of health in %. */
    data class Point(val years: Double, val soh: Double)

    private var measured: List<Point> = emptyList()
    private var projected: List<Point> = emptyList()
    private val density = resources.displayMetrics.density

    private val purple = ContextCompat.getColor(context, R.color.ev_purple)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = purple; style = Paint.Style.STROKE; strokeWidth = 2.5f * density; strokeJoin = Paint.Join.ROUND
    }
    private val projectionPaint = Paint(linePaint).apply {
        alpha = 150; pathEffect = DashPathEffect(floatArrayOf(6 * density, 5 * density), 0f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = purple }
    private val limitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ev_status_unavailable)
        style = Paint.Style.STROKE; strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(3 * density, 3 * density), 0f)
    }
    private val gridPaint = Paint().apply { color = ContextCompat.getColor(context, R.color.ev_divider); strokeWidth = density }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ev_text_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
    }
    private val path = Path()

    fun setData(measured: List<Point>, projected: List<Point>) {
        this.measured = measured
        this.projected = projected
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (190 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val left = 34 * density
        val right = width - 8 * density
        val top = 8 * density
        val bottom = height - 22 * density
        val maxYears = BatteryHealthModel.WARRANTY_YEARS
        fun x(years: Double) = (left + (right - left) * (years / maxYears)).toFloat()
        fun y(soh: Double) = (bottom - (bottom - top) * ((soh - MIN_SOH) / (MAX_SOH - MIN_SOH))).toFloat()

        for (soh in MIN_SOH.toInt()..MAX_SOH.toInt() step 10) {
            canvas.drawLine(left, y(soh.toDouble()), right, y(soh.toDouble()), gridPaint)
            canvas.drawText("$soh%", 0f, y(soh.toDouble()) + axisPaint.textSize / 3, axisPaint)
        }
        for (year in 0..maxYears.toInt() step 2) {
            val label = "${year}y"
            canvas.drawText(label, x(year.toDouble()) - axisPaint.measureText(label) / 2, height - 4 * density, axisPaint)
        }
        canvas.drawLine(left, y(BatteryHealthModel.WARRANTY_MIN_PERCENT), right, y(BatteryHealthModel.WARRANTY_MIN_PERCENT), limitPaint)

        drawLine(canvas, projected, projectionPaint, ::x, ::y)
        drawLine(canvas, measured, linePaint, ::x, ::y)
        measured.lastOrNull()?.let { canvas.drawCircle(x(it.years), y(it.soh), 4.5f * density, dotPaint) }
    }

    private fun drawLine(canvas: Canvas, points: List<Point>, paint: Paint, x: (Double) -> Float, y: (Double) -> Float) {
        if (points.size < 2) return
        path.reset()
        points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.years), y(p.soh)) else path.lineTo(x(p.years), y(p.soh)) }
        canvas.drawPath(path, paint)
    }

    companion object {
        const val MIN_SOH = 60.0
        const val MAX_SOH = 100.0
    }
}
