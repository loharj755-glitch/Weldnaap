package com.example.util

import com.example.model.CustomerJob
import com.example.model.MeasureUnit
import com.example.model.MeasurementItem
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

object UnitConverter {
    const val MM_PER_INCH = 25.4
    const val MM_PER_FOOT = 304.8
    const val MM_PER_CM = 10.0

    fun formatLength(mm: Double, unit: MeasureUnit): String {
        val safeMm = mm.coerceAtLeast(0.0)
        return when (unit) {
            MeasureUnit.FT_IN -> {
                val totalInches = safeMm / MM_PER_INCH
                var feet = floor(totalInches / 12.0).toInt()
                var inches = ((totalInches - feet * 12.0) * 10.0).roundToInt() / 10.0
                if (inches >= 12.0) {
                    feet += 1
                    inches = 0.0
                }
                val inchText = if (abs(inches - inches.roundToInt()) < 0.05) {
                    "${inches.roundToInt()}\""
                } else {
                    String.format(Locale.US, "%.1f\"", inches)
                }
                "$feet' $inchText"
            }

            MeasureUnit.INCHES -> {
                val inches = safeMm / MM_PER_INCH
                String.format(Locale.US, "%.1f in", inches)
            }

            MeasureUnit.CM -> {
                val cm = safeMm / MM_PER_CM
                String.format(Locale.US, "%.1f cm", cm)
            }

            MeasureUnit.MM -> {
                "${safeMm.roundToInt()} mm"
            }
        }
    }

    fun formatCompactDimensions(widthMm: Double, heightMm: Double, unit: MeasureUnit): String {
        return "${formatLength(widthMm, unit)} × ${formatLength(heightMm, unit)}"
    }

    fun areaSqFt(widthMm: Double, heightMm: Double, quantity: Int = 1): Double {
        if (widthMm <= 0.0 || heightMm <= 0.0 || quantity <= 0) return 0.0
        val wFt = widthMm / MM_PER_FOOT
        val hFt = heightMm / MM_PER_FOOT
        return wFt * hFt * quantity
    }

    fun areaSqM(widthMm: Double, heightMm: Double, quantity: Int = 1): Double {
        if (widthMm <= 0.0 || heightMm <= 0.0 || quantity <= 0) return 0.0
        return (widthMm / 1000.0) * (heightMm / 1000.0) * quantity
    }

    fun formatAreaSqFt(sqFt: Double): String {
        return String.format(Locale.US, "%.2f sq.ft", sqFt)
    }

    fun formatRupees(amount: Double): String {
        val rounded = amount.roundToInt()
        val isNeg = rounded < 0
        val digits = abs(rounded).toString()
        val formatted = if (digits.length <= 3) {
            digits
        } else {
            val lastThree = digits.takeLast(3)
            val rest = digits.dropLast(3)
            val grouped = rest.reversed().chunked(2).joinToString(",").reversed()
            "$grouped,$lastThree"
        }
        return if (isNeg) "-₹$formatted" else "₹$formatted"
    }

    fun toUnitDouble(mm: Double, unit: MeasureUnit): Double {
        return when (unit) {
            MeasureUnit.FT_IN -> mm / MM_PER_FOOT
            MeasureUnit.INCHES -> mm / MM_PER_INCH
            MeasureUnit.CM -> mm / MM_PER_CM
            MeasureUnit.MM -> mm
        }
    }

    fun fromInputToMm(primary: Double, secondaryInches: Double = 0.0, unit: MeasureUnit): Double {
        val p = primary.coerceAtLeast(0.0)
        val s = secondaryInches.coerceAtLeast(0.0)
        return when (unit) {
            MeasureUnit.FT_IN -> p * MM_PER_FOOT + s * MM_PER_INCH
            MeasureUnit.INCHES -> p * MM_PER_INCH
            MeasureUnit.CM -> p * MM_PER_CM
            MeasureUnit.MM -> p
        }
    }

    fun buildJobSlipText(
        job: CustomerJob,
        measurements: List<MeasurementItem>,
        unit: MeasureUnit
    ): String {
        val sb = StringBuilder()
        sb.appendLine("*WeldNaap — Work Measurement Slip*")
        sb.appendLine("Customer: ${job.customerName}")
        if (job.phone.isNotBlank()) sb.appendLine("Phone: ${job.phone}")
        if (!job.address.isNullOrBlank()) sb.appendLine("Site: ${job.address}")
        sb.appendLine("Work: ${job.parsedJobType.labelEn} (${job.parsedStatus.labelEn})")
        sb.appendLine("------------------------")
        var totalSqFt = 0.0
        if (measurements.isEmpty()) {
            sb.appendLine("No measurements added yet.")
        } else {
            measurements.forEachIndexed { idx, item ->
                val sqFt = areaSqFt(item.widthMm, item.heightMm, item.safeQuantity)
                totalSqFt += sqFt
                sb.appendLine(
                    "${idx + 1}. ${item.label}: ${formatCompactDimensions(item.widthMm, item.heightMm, unit)} " +
                        "× ${item.safeQuantity} pcs = ${formatAreaSqFt(sqFt)}"
                )
                if (!item.note.isNullOrBlank()) {
                    sb.appendLine("   Note: ${item.note}")
                }
            }
        }
        sb.appendLine("------------------------")
        sb.appendLine("Total Area: ${formatAreaSqFt(totalSqFt)}")
        val rate = job.ratePerSqFt ?: 0.0
        if (rate > 0.0) {
            val totalCost = totalSqFt * rate
            val advance = job.advancePaid ?: 0.0
            val balance = (totalCost - advance).coerceAtLeast(0.0)
            sb.appendLine("Rate: ${formatRupees(rate)} / sq.ft")
            sb.appendLine("Estimate: ${formatRupees(totalCost)}")
            if (advance > 0.0) {
                sb.appendLine("Advance: ${formatRupees(advance)}")
                sb.appendLine("Balance: ${formatRupees(balance)}")
            }
        }
        if (!job.notes.isNullOrBlank()) {
            sb.appendLine("Notes: ${job.notes}")
        }
        return sb.toString().trim()
    }
}
