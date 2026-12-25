package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class JobType(val labelEn: String, val labelHi: String) {
    GATE("Gate", "गेट"),
    GRILL("Grill", "ग्रिल"),
    SHUTTER("Shutter", "शटर"),
    RAILING("Railing", "रेलिंग"),
    WINDOW("Window", "खिड़की"),
    SHED("Shed", "शेड"),
    DOOR("Door", "दरवाज़ा"),
    CUSTOM("Custom", "अन्य");

    companion object {
        fun fromRaw(raw: String?): JobType =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class JobStatus(val labelEn: String, val labelHi: String) {
    NAAP("Naap", "नाप लिया"),
    ORDER("Order", "ऑर्डर"),
    WORK("Work", "काम चालू"),
    READY("Ready", "तैयार"),
    DELIVERED("Done", "डिलीवर");

    companion object {
        fun fromRaw(raw: String?): JobStatus =
            entries.firstOrNull { it.name == raw } ?: NAAP
    }
}

enum class MeasureSource(val label: String) {
    LASER_CAM("Laser Cam"),
    MANUAL("Manual");

    companion object {
        fun fromRaw(raw: String?): MeasureSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class MeasureUnit(val shortLabel: String, val fullLabel: String) {
    FT_IN("ft' in\"", "Feet & Inches (फुट-इंच)"),
    INCHES("in", "Inches (इंच)"),
    CM("cm", "Centimeters (सेमी)"),
    MM("mm", "Millimeters (मिमी)");

    companion object {
        fun fromRaw(raw: String?): MeasureUnit =
            entries.firstOrNull { it.name == raw } ?: FT_IN
    }
}

@Keep
@IgnoreExtraProperties
data class CustomerJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerName: String = "",
    val phone: String = "",
    val address: String? = null,
    val jobType: String = JobType.GATE.name,
    val status: String = JobStatus.NAAP.name,
    val ratePerSqFt: Double? = null,
    val advancePaid: Double? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedJobType: JobType get() = JobType.fromRaw(jobType)
    val parsedStatus: JobStatus get() = JobStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class MeasurementItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val label: String = "",
    val widthMm: Double = 0.0,
    val heightMm: Double = 0.0,
    val depthMm: Double? = null,
    val quantity: Long = 1L,
    val source: String = MeasureSource.MANUAL.name,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedSource: MeasureSource get() = MeasureSource.fromRaw(source)
    val safeQuantity: Int get() = quantity.coerceIn(1L, 999L).toInt()
}

@Keep
@IgnoreExtraProperties
data class QuickMeasurement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val widthMm: Double = 0.0,
    val heightMm: Double = 0.0,
    val distanceCm: Double = 200.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
