package com.example.evcarui.health

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import com.example.evcarui.R
import com.example.evcarui.settings.PressureUnit
import com.example.evcarui.settings.TemperatureUnit
import com.example.evcarui.settings.UnitFormatter
import kotlin.math.min

/**
 * A top view of the car with its four tyres, each coloured by its pressure status
 * and labelled with the pressure and temperature.
 */
class TyreDiagramView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var tyres: List<TyreReading> = emptyList()
    private var unit = PressureUnit.BAR
    private var temperatureUnit = TemperatureUnit.CELSIUS
    private val density = resources.displayMetrics.density

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.ev_purple_track) }
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.ev_icon_background) }
    private val tyrePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(17f)
        isFakeBoldText = true
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(12f)
        color = ContextCompat.getColor(context, R.color.ev_text_secondary)
    }
    private val rect = RectF()

    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    fun setTyres(readings: List<TyreReading>, pressureUnit: PressureUnit, temperature: TemperatureUnit) {
        tyres = readings
        unit = pressureUnit
        temperatureUnit = temperature
        contentDescription = context.getString(
            R.string.health_tyres_description,
            readings.joinToString(", ") {
                "${context.getString(HealthFormat.tyreName(it.position))} ${UnitFormatter.formatPressure(it.pressureBar, unit)} " +
                    context.getString(HealthFormat.tyreStatus(HealthRules.tyreStatus(it.pressureBar)))
            }
        )
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, (200 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val carW = min(w * 0.28f, 110 * density)
        val carH = h - 16 * density
        val left = (w - carW) / 2
        val top = 8 * density
        // Body and windows
        rect.set(left, top, left + carW, top + carH)
        canvas.drawRoundRect(rect, carW * 0.35f, carW * 0.35f, bodyPaint)
        rect.set(left + carW * 0.15f, top + carH * 0.22f, left + carW * 0.85f, top + carH * 0.38f)
        canvas.drawRoundRect(rect, 8 * density, 8 * density, glassPaint)
        rect.set(left + carW * 0.15f, top + carH * 0.70f, left + carW * 0.85f, top + carH * 0.80f)
        canvas.drawRoundRect(rect, 8 * density, 8 * density, glassPaint)

        val tyreW = 14 * density
        val tyreH = carH * 0.2f
        tyres.forEach { tyre ->
            val isLeft = tyre.position == TyrePosition.FRONT_LEFT || tyre.position == TyrePosition.REAR_LEFT
            val isFront = tyre.position == TyrePosition.FRONT_LEFT || tyre.position == TyrePosition.FRONT_RIGHT
            val cy = top + carH * if (isFront) 0.2f else 0.78f
            val x = if (isLeft) left - tyreW * 0.6f else left + carW - tyreW * 0.4f
            val status = HealthRules.tyreStatus(tyre.pressureBar)
            val color = ContextCompat.getColor(context, HealthFormat.tyreColor(status))
            tyrePaint.color = color
            rect.set(x, cy - tyreH / 2, x + tyreW, cy + tyreH / 2)
            canvas.drawRoundRect(rect, 4 * density, 4 * density, tyrePaint)

            val value = UnitFormatter.formatPressure(tyre.pressureBar, unit)
            val label = "${context.getString(HealthFormat.tyreName(tyre.position))} · " +
                UnitFormatter.formatTemperature(tyre.temperatureC, temperatureUnit)
            valuePaint.color = if (status == TyreStatus.OK) ContextCompat.getColor(context, R.color.ev_text_primary) else color
            val gap = 14 * density
            if (isLeft) {
                val right = x - gap
                canvas.drawText(value, right - valuePaint.measureText(value), cy, valuePaint)
                canvas.drawText(label, right - labelPaint.measureText(label), cy + labelPaint.textSize * 1.3f, labelPaint)
            } else {
                val start = x + tyreW + gap
                canvas.drawText(value, start, cy, valuePaint)
                canvas.drawText(label, start, cy + labelPaint.textSize * 1.3f, labelPaint)
            }
        }
    }
}
