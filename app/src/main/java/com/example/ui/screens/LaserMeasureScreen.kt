package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Height
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.CustomerJob
import com.example.model.JobType
import com.example.model.MeasureUnit
import com.example.sensor.LaserMeasureMath
import com.example.sensor.rememberOrientationState
import com.example.ui.components.SaveLaserMeasurementSheet
import com.example.ui.theme.ArcAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LaserCyan
import com.example.util.UnitConverter
import java.util.Locale
import kotlin.math.abs

private enum class MeasureAxis { HEIGHT, WIDTH }

@Composable
fun LaserMeasureScreen(
    unit: MeasureUnit,
    cameraHeightCm: Double,
    defaultDistanceCm: Double,
    customers: List<CustomerJob>,
    preselectedCustomerId: String?,
    onSelectUnit: (MeasureUnit) -> Unit,
    onDistanceChanged: (Double) -> Unit,
    onClearTargetCustomer: () -> Unit,
    onSaveToCustomer: (customerId: String, label: String, wMm: Double, hMm: Double, qty: Int, note: String?) -> Unit,
    onSaveToNewCustomer: (name: String, phone: String, jobType: JobType, label: String, wMm: Double, hMm: Double) -> Unit,
    onSaveQuickLog: (label: String, wMm: Double, hMm: Double, distanceCm: Double) -> Unit
) {
    val context = LocalContext.current
    val orientation by rememberOrientationState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var activeAxis by remember { mutableStateOf(MeasureAxis.HEIGHT) }
    var distanceCm by remember(defaultDistanceCm) { mutableDoubleStateOf(defaultDistanceCm) }
    var isTorchOn by remember { mutableStateOf(false) }
    var showDistancePanel by remember { mutableStateOf(false) }
    var showSaveSheet by remember { mutableStateOf(false) }

    // Point A anchor angles
    var anchorElevDeg by remember { mutableStateOf<Double?>(null) }
    var anchorAzDeg by remember { mutableStateOf<Double?>(null) }

    // Locked results in millimeters
    var lockedHeightMm by remember { mutableDoubleStateOf(0.0) }
    var lockedWidthMm by remember { mutableDoubleStateOf(0.0) }

    // Manual angle offset fallback when device has no orientation sensor
    var manualAngleDeg by remember { mutableDoubleStateOf(0.0) }
    var calibrationHint by remember { mutableStateOf<String?>(null) }

    val effectiveElev = if (orientation.hasSensor) orientation.elevationDeg else manualAngleDeg
    val effectiveAz = if (orientation.hasSensor) orientation.azimuthDeg else manualAngleDeg

    // Live calculation from Point A to current aim
    val liveDeltaDeg = when (activeAxis) {
        MeasureAxis.HEIGHT -> anchorElevDeg?.let { effectiveElev - it } ?: 0.0
        MeasureAxis.WIDTH -> anchorAzDeg?.let { LaserMeasureMath.shortestAngleDiffDeg(it, effectiveAz) } ?: 0.0
    }

    val liveMeasureMm = when (activeAxis) {
        MeasureAxis.HEIGHT -> anchorElevDeg?.let {
            LaserMeasureMath.calculateHeightMm(distanceCm, it, effectiveElev)
        } ?: lockedHeightMm

        MeasureAxis.WIDTH -> anchorAzDeg?.let {
            LaserMeasureMath.calculateWidthMm(distanceCm, it, effectiveAz)
        } ?: lockedWidthMm
    }

    val isMeasuring = when (activeAxis) {
        MeasureAxis.HEIGHT -> anchorElevDeg != null
        MeasureAxis.WIDTH -> anchorAzDeg != null
    }

    val displayHeightMm = if (activeAxis == MeasureAxis.HEIGHT && anchorElevDeg != null) liveMeasureMm else lockedHeightMm
    val displayWidthMm = if (activeAxis == MeasureAxis.WIDTH && anchorAzDeg != null) liveMeasureMm else lockedWidthMm
    val computedAreaSqFt = UnitConverter.areaSqFt(displayWidthMm, displayHeightMm, 1)

    val targetCustomer = remember(customers, preselectedCustomerId) {
        customers.firstOrNull { it.id == preselectedCustomerId }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D10))
    ) {
        // 1. Live CameraX Preview (or clean blueprint dark grid when permission not granted yet)
        if (hasCameraPermission) {
            CameraPreviewSurface(
                isTorchOn = isTorchOn,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            BlueprintNoCameraSurface(
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Subtle top/bottom contrast scrim so HUD is razor sharp in sunlight
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.65f),
                        0.26f to Color.Transparent,
                        0.68f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.86f)
                    )
                )
        )

        // 3. Laser Crosshair, Measuring Beam & Level Bubble Overlay
        if (hasCameraPermission) {
            LaserSightOverlay(
                axis = activeAxis,
                isMeasuring = isMeasuring,
                deltaDeg = liveDeltaDeg,
                rollDeg = orientation.rollDeg,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 4. Top HUD Bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Distance pill
                Surface(
                    color = Color(0xCC11161C),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, LaserCyan.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clickable { showDistancePanel = !showDistancePanel }
                        .testTag("distance_pill_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = LaserCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = String.format(Locale.US, "Dist: %.2f m", distanceCm / 100.0),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Sensor indicator chip
                Surface(
                    color = Color(0xCC11161C),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        1.dp,
                        if (orientation.hasSensor) Color(0xFF22C55E).copy(alpha = 0.6f)
                        else ArcAmber.copy(alpha = 0.7f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (orientation.hasSensor) Color(0xFF22C55E) else ArcAmber)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (orientation.hasSensor) "LIVE SENSOR" else "MANUAL DIAL",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalIconButton(
                        onClick = { isTorchOn = !isTorchOn },
                        enabled = hasCameraPermission,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isTorchOn) ArcAmber else Color(0xCC11161C),
                            contentColor = if (isTorchOn) Color.Black else Color.White
                        ),
                        modifier = Modifier.testTag("toggle_torch_button")
                    ) {
                        Icon(
                            imageVector = if (isTorchOn) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                            contentDescription = stringResource(R.string.cd_toggle_flash),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            anchorElevDeg = null
                            anchorAzDeg = null
                            lockedHeightMm = 0.0
                            lockedWidthMm = 0.0
                            manualAngleDeg = 0.0
                            calibrationHint = null
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xCC11161C),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("reset_measure_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.cd_reset_measure),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Linked Customer Banner (when launched from CustomerDetail)
            if (targetCustomer != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = ArcAmber.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ArcAmber.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Measuring for: ${targetCustomer.customerName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelSmall,
                            color = ArcAmber,
                            modifier = Modifier
                                .clickable { onClearTargetCustomer() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Expandable Distance & Floor Calibration Panel
            if (showDistancePanel) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = Color(0xEB131920),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Deewar/Gate se Doori (Distance)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f m", distanceCm / 100.0),
                                style = MaterialTheme.typography.labelSmall,
                                color = LaserCyan
                            )
                        }
                        Slider(
                            value = distanceCm.toFloat(),
                            onValueChange = {
                                distanceCm = it.toDouble()
                            },
                            onValueChangeFinished = {
                                onDistanceChanged(distanceCm)
                            },
                            valueRange = 50f..1000f,
                            colors = SliderDefaults.colors(
                                thumbColor = LaserCyan,
                                activeTrackColor = LaserCyan
                            )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(100.0, 150.0, 200.0, 300.0, 400.0, 500.0).forEach { preset ->
                                val selected = abs(distanceCm - preset) < 5.0
                                Surface(
                                    color = if (selected) LaserCyan else Color(0xFF222B36),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        distanceCm = preset
                                        onDistanceChanged(preset)
                                        calibrationHint = null
                                    }
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", preset / 100.0)}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color.Black else Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                val estimated = LaserMeasureMath.estimateFloorDistanceCm(
                                    cameraHeightCm = cameraHeightCm,
                                    elevationDeg = orientation.elevationDeg
                                )
                                if (estimated != null) {
                                    distanceCm = estimated
                                    onDistanceChanged(estimated)
                                    calibrationHint = String.format(
                                        Locale.US,
                                        "Floor distance locked: %.2f m (Cam height: %.0f cm)",
                                        estimated / 100.0,
                                        cameraHeightCm
                                    )
                                } else {
                                    calibrationHint = "Phone ko neeche farsh/gate ke base ki taraf jhukayein!"
                                }
                            },
                            enabled = orientation.hasSensor,
                            border = BorderStroke(1.dp, LaserCyan),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MyLocation,
                                contentDescription = null,
                                tint = LaserCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aim at Floor Base & Lock Distance",
                                color = LaserCyan,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        if (!calibrationHint.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = calibrationHint ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = ArcAmber
                            )
                        }
                    }
                }
            }
        }

        // 5. Center Live Digital Readout (floating laser tape display)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live angle / manual dial fallback if device lacks gyro/rotation sensor
            if (!orientation.hasSensor) {
                Surface(
                    color = Color(0xCC131920),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ArcAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(
                            text = String.format(Locale.US, "Sweep Angle Dial: %.1f° (no motion sensor)", manualAngleDeg),
                            style = MaterialTheme.typography.labelSmall,
                            color = ArcAmber
                        )
                        Slider(
                            value = manualAngleDeg.toFloat(),
                            onValueChange = { manualAngleDeg = it.toDouble() },
                            valueRange = -55f..55f,
                            colors = SliderDefaults.colors(
                                thumbColor = ArcAmber,
                                activeTrackColor = ArcAmber
                            )
                        )
                    }
                }
            }

            // Locked H x W + Area readout strip
            Surface(
                color = Color(0xDD10151B),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                    width = 1.2.dp,
                    color = if (isMeasuring) {
                        if (activeAxis == MeasureAxis.HEIGHT) ArcAmber else LaserCyan
                    } else {
                        Color.White.copy(alpha = 0.16f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    // Unit switcher + Axis status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Axis Tabs: Height vs Width
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AxisChip(
                                label = "Height",
                                icon = Icons.Outlined.Height,
                                selected = activeAxis == MeasureAxis.HEIGHT,
                                accent = ArcAmber,
                                onClick = { activeAxis = MeasureAxis.HEIGHT }
                            )
                            AxisChip(
                                label = "Width",
                                icon = Icons.Outlined.SwapHoriz,
                                selected = activeAxis == MeasureAxis.WIDTH,
                                accent = LaserCyan,
                                onClick = { activeAxis = MeasureAxis.WIDTH }
                            )
                        }

                        // Compact unit toggle cycle
                        Surface(
                            color = Color(0xFF1F2732),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clickable {
                                    val next = MeasureUnit.entries[
                                        (MeasureUnit.entries.indexOf(unit) + 1) % MeasureUnit.entries.size
                                    ]
                                    onSelectUnit(next)
                                }
                                .testTag("cycle_unit_button")
                        ) {
                            Text(
                                text = unit.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Big Laser Readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = when {
                                    isMeasuring && activeAxis == MeasureAxis.HEIGHT -> "LIVE HEIGHT · ऊंचाई"
                                    isMeasuring && activeAxis == MeasureAxis.WIDTH -> "LIVE WIDTH · चौड़ाई"
                                    activeAxis == MeasureAxis.HEIGHT -> "LOCKED HEIGHT · ऊंचाई"
                                    else -> "LOCKED WIDTH · चौड़ाई"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeAxis == MeasureAxis.HEIGHT) ArcAmber else LaserCyan
                            )
                            Text(
                                text = UnitConverter.formatLength(liveMeasureMm, unit),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = String.format(Locale.US, "Δ %.1f°", abs(liveDeltaDeg)),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = UnitConverter.formatLength(
                                    liveMeasureMm,
                                    if (unit == MeasureUnit.MM) MeasureUnit.FT_IN else MeasureUnit.MM
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Mini H x W x SqFt summary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A222B))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "H: ${UnitConverter.formatLength(displayHeightMm, unit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ArcAmber
                        )
                        Text(
                            text = "W: ${UnitConverter.formatLength(displayWidthMm, unit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LaserCyan
                        )
                        Text(
                            text = UnitConverter.formatAreaSqFt(computedAreaSqFt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF4ADE80)
                        )
                    }
                }
            }

            // Primary Action Buttons: Point A / Lock Point B + Save to Diary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val activeAccent = if (activeAxis == MeasureAxis.HEIGHT) ArcAmber else LaserCyan
                Button(
                    onClick = {
                        when (activeAxis) {
                            MeasureAxis.HEIGHT -> {
                                if (anchorElevDeg == null) {
                                    anchorElevDeg = effectiveElev
                                } else {
                                    lockedHeightMm = LaserMeasureMath.calculateHeightMm(
                                        distanceCm,
                                        anchorElevDeg!!,
                                        effectiveElev
                                    )
                                    anchorElevDeg = null
                                }
                            }

                            MeasureAxis.WIDTH -> {
                                if (anchorAzDeg == null) {
                                    anchorAzDeg = effectiveAz
                                } else {
                                    lockedWidthMm = LaserMeasureMath.calculateWidthMm(
                                        distanceCm,
                                        anchorAzDeg!!,
                                        effectiveAz
                                    )
                                    anchorAzDeg = null
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeAccent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(54.dp)
                        .testTag("laser_point_action_button")
                ) {
                    Icon(
                        imageVector = if (isMeasuring) Icons.Outlined.Lock else Icons.Outlined.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isMeasuring) "Lock Point B" else "Set Point A",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Button(
                    onClick = {
                        if (isMeasuring) {
                            when (activeAxis) {
                                MeasureAxis.HEIGHT -> {
                                    lockedHeightMm = LaserMeasureMath.calculateHeightMm(
                                        distanceCm,
                                        anchorElevDeg!!,
                                        effectiveElev
                                    )
                                    anchorElevDeg = null
                                }

                                MeasureAxis.WIDTH -> {
                                    lockedWidthMm = LaserMeasureMath.calculateWidthMm(
                                        distanceCm,
                                        anchorAzDeg!!,
                                        effectiveAz
                                    )
                                    anchorAzDeg = null
                                }
                            }
                        }
                        showSaveSheet = true
                    },
                    enabled = displayHeightMm > 0.0 || displayWidthMm > 0.0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1F2A37),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF1A2027),
                        disabledContentColor = Color.White.copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("open_save_laser_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Save",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (showSaveSheet) {
        SaveLaserMeasurementSheet(
            widthMm = displayWidthMm,
            heightMm = displayHeightMm,
            distanceCm = distanceCm,
            unit = unit,
            customers = customers,
            preselectedCustomerId = preselectedCustomerId,
            onDismiss = { showSaveSheet = false },
            onSaveToExistingCustomer = { custId, label, qty, note ->
                onSaveToCustomer(custId, label, displayWidthMm, displayHeightMm, qty, note)
                showSaveSheet = false
            },
            onSaveToNewCustomer = { name, phone, jobType, label ->
                onSaveToNewCustomer(name, phone, jobType, label, displayWidthMm, displayHeightMm)
                showSaveSheet = false
            },
            onSaveQuickOnly = { label ->
                onSaveQuickLog(label, displayWidthMm, displayHeightMm, distanceCm)
                showSaveSheet = false
            }
        )
    }
}

@Composable
private fun AxisChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.22f) else Color(0xFF1A222B),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent else Color.White.copy(alpha = 0.14f)
        ),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("axis_chip_${label.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.75f),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun LaserSightOverlay(
    axis: MeasureAxis,
    isMeasuring: Boolean,
    deltaDeg: Double,
    rollDeg: Double,
    modifier: Modifier = Modifier
) {
    val activeColor = if (axis == MeasureAxis.HEIGHT) ArcAmber else LaserCyan
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f) }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height * 0.43f
        val beamHalfLen = size.minDimension * 0.42f

        // Subtle alignment grid lines
        drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(cx, cy - beamHalfLen * 1.1f),
            end = Offset(cx, cy + beamHalfLen * 1.1f),
            strokeWidth = 1.5f
        )
        drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(cx - beamHalfLen * 1.1f, cy),
            end = Offset(cx + beamHalfLen * 1.1f, cy),
            strokeWidth = 1.5f
        )

        // Glowing active laser tape line
        val tickCount = 12
        val glowAlpha = if (isMeasuring) 0.45f else 0.22f
        if (axis == MeasureAxis.HEIGHT) {
            drawLine(
                color = activeColor.copy(alpha = glowAlpha),
                start = Offset(cx, cy - beamHalfLen),
                end = Offset(cx, cy + beamHalfLen),
                strokeWidth = 10f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = activeColor,
                start = Offset(cx, cy - beamHalfLen),
                end = Offset(cx, cy + beamHalfLen),
                strokeWidth = 3f,
                pathEffect = if (isMeasuring) null else dashEffect
            )
            // Ruler tick marks along vertical laser beam
            for (i in 0..tickCount) {
                val y = (cy - beamHalfLen) + (2f * beamHalfLen * i / tickCount)
                val halfTick = if (i % 3 == 0) 20f else 10f
                drawLine(
                    color = activeColor.copy(alpha = 0.85f),
                    start = Offset(cx - halfTick, y),
                    end = Offset(cx + halfTick, y),
                    strokeWidth = if (i % 3 == 0) 3f else 1.5f
                )
            }
            // Live Point A indicator displaced slightly based on pitch delta
            if (isMeasuring) {
                val offsetPx = (deltaDeg.toFloat() * 6f).coerceIn(-beamHalfLen, beamHalfLen)
                val anchorY = (cy + offsetPx).coerceIn(cy - beamHalfLen, cy + beamHalfLen)
                drawCircle(color = activeColor, radius = 10f, center = Offset(cx, anchorY))
                drawCircle(color = Color.Black, radius = 4f, center = Offset(cx, anchorY))
            }
        } else {
            drawLine(
                color = activeColor.copy(alpha = glowAlpha),
                start = Offset(cx - beamHalfLen, cy),
                end = Offset(cx + beamHalfLen, cy),
                strokeWidth = 10f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = activeColor,
                start = Offset(cx - beamHalfLen, cy),
                end = Offset(cx + beamHalfLen, cy),
                strokeWidth = 3f,
                pathEffect = if (isMeasuring) null else dashEffect
            )
            for (i in 0..tickCount) {
                val x = (cx - beamHalfLen) + (2f * beamHalfLen * i / tickCount)
                val halfTick = if (i % 3 == 0) 20f else 10f
                drawLine(
                    color = activeColor.copy(alpha = 0.85f),
                    start = Offset(x, cy - halfTick),
                    end = Offset(x, cy + halfTick),
                    strokeWidth = if (i % 3 == 0) 3f else 1.5f
                )
            }
            if (isMeasuring) {
                val offsetPx = (deltaDeg.toFloat() * 6f).coerceIn(-beamHalfLen, beamHalfLen)
                val anchorX = (cx - offsetPx).coerceIn(cx - beamHalfLen, cx + beamHalfLen)
                drawCircle(color = activeColor, radius = 10f, center = Offset(anchorX, cy))
                drawCircle(color = Color.Black, radius = 4f, center = Offset(anchorX, cy))
            }
        }

        // Precision center reticle ring & glowing laser dot
        drawCircle(
            color = activeColor.copy(alpha = 0.35f),
            radius = 44f,
            center = Offset(cx, cy),
            style = Stroke(width = 2.5f)
        )
        drawCircle(
            color = Color.White,
            radius = 22f,
            center = Offset(cx, cy),
            style = Stroke(width = 2f)
        )
        drawCircle(
            color = activeColor,
            radius = 6f,
            center = Offset(cx, cy)
        )

        // Subtle spirit level bar near top of reticle
        val isLevel = abs(rollDeg) < 2.5
        val levelColor = if (isLevel) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.55f)
        val levelWidth = 90f
        val bubbleX = (cx + (rollDeg.toFloat().coerceIn(-15f, 15f) / 15f) * (levelWidth / 2f))
        val levelY = cy + 68f
        drawLine(
            color = levelColor.copy(alpha = 0.45f),
            start = Offset(cx - levelWidth / 2f, levelY),
            end = Offset(cx + levelWidth / 2f, levelY),
            strokeWidth = 4f,
            cap = StrokeCap.Round
        )
        drawCircle(color = levelColor, radius = 5f, center = Offset(bubbleX, levelY))
    }
}

@Composable
private fun CameraPreviewSurface(
    isTorchOn: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraRef by remember { mutableStateOf<Camera?>(null) }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            try {
                provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                provider?.unbindAll()
                cameraRef = provider?.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview
                )
            } catch (_: Exception) {
                cameraRef = null
            }
        }, executor)

        onDispose {
            provider?.unbindAll()
            cameraRef = null
        }
    }

    DisposableEffect(cameraRef, isTorchOn) {
        try {
            if (cameraRef?.cameraInfo?.hasFlashUnit() == true) {
                cameraRef?.cameraControl?.enableTorch(isTorchOn)
            }
        } catch (_: Exception) {
            // Safe ignore on emulators / flashless cameras
        }
        onDispose { }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun BlueprintNoCameraSurface(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color(0xFF0E1318))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color(0xEE161C24),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, LaserCyan.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 140.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(LaserCyan.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        tint = LaserCyan,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.camera_permission_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("grant_camera_permission_button")
                ) {
                    Text(stringResource(R.string.grant_camera_permission))
                }
            }
        }
    }
}
