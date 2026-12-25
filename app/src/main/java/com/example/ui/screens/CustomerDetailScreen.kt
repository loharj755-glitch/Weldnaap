package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CustomerJob
import com.example.model.JobStatus
import com.example.model.JobType
import com.example.model.MeasureSource
import com.example.model.MeasureUnit
import com.example.model.MeasurementItem
import com.example.model.UiState
import com.example.ui.components.CustomerFormSheet
import com.example.ui.components.MeasurementFormSheet
import com.example.ui.components.jobStatusColor
import com.example.ui.theme.ArcAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.StatusReady
import com.example.util.UnitConverter

@Composable
fun CustomerDetailScreen(
    customer: CustomerJob,
    measurementsState: UiState<List<MeasurementItem>>,
    unit: MeasureUnit,
    onBack: () -> Unit,
    onMeasureWithCamera: () -> Unit,
    onUpdateStatus: (JobStatus) -> Unit,
    onUpdateCustomer: (
        name: String,
        phone: String,
        address: String?,
        jobType: JobType,
        rate: Double?,
        advance: Double?,
        notes: String?
    ) -> Unit,
    onDeleteCustomer: () -> Unit,
    onAddMeasurement: (label: String, wMm: Double, hMm: Double, depthMm: Double?, qty: Int, note: String?) -> Unit,
    onEditMeasurement: (id: String, label: String, wMm: Double, hMm: Double, depthMm: Double?, qty: Int, note: String?) -> Unit,
    onDeleteMeasurement: (id: String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showEditCustomer by remember { mutableStateOf(false) }
    var showDeleteCustomerDialog by remember { mutableStateOf(false) }
    var showAddMeasurement by remember { mutableStateOf(false) }
    var editingMeasurement by remember { mutableStateOf<MeasurementItem?>(null) }

    val measurements = (measurementsState as? UiState.Success)?.data ?: emptyList()
    val totalSqFt = measurements.sumOf {
        UnitConverter.areaSqFt(it.widthMm, it.heightMm, it.safeQuantity)
    }
    val rate = customer.ratePerSqFt ?: 0.0
    val estimateTotal = totalSqFt * rate
    val advance = customer.advancePaid ?: 0.0
    val balanceDue = (estimateTotal - advance).coerceAtLeast(0.0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.cd_navigate_back)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = customer.customerName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
                Text(
                    text = "${customer.parsedJobType.labelEn} · ${customer.parsedJobType.labelHi}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LaserCyan
                )
            }
            IconButton(
                onClick = {
                    val slip = UnitConverter.buildJobSlipText(customer, measurements, unit)
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, slip)
                    }
                    try {
                        context.startActivity(Intent.createChooser(sendIntent, "Share Naap Slip"))
                    } catch (_: Exception) {
                        // No share target available on device
                    }
                },
                modifier = Modifier.testTag("share_slip_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.cd_share_slip),
                    tint = LaserCyan
                )
            }
            IconButton(
                onClick = { showEditCustomer = true },
                modifier = Modifier.testTag("edit_customer_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.cd_edit_item)
                )
            }
            IconButton(
                onClick = { showDeleteCustomerDialog = true },
                modifier = Modifier.testTag("delete_customer_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Contact & Status Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (customer.phone.isNotBlank()) {
                                    Text(
                                        text = customer.phone,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Text(
                                        text = "No phone number saved",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!customer.address.isNullOrBlank()) {
                                    Text(
                                        text = customer.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (customer.phone.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                            )
                                        } catch (_: Exception) {
                                            // No dialer available on device
                                        }
                                    },
                                    border = BorderStroke(1.dp, StatusReady)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Call,
                                        contentDescription = null,
                                        tint = StatusReady,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Call", color = StatusReady)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Work Status",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JobStatus.entries.forEach { st ->
                                val c = jobStatusColor(st)
                                FilterChip(
                                    selected = customer.parsedStatus == st,
                                    onClick = { onUpdateStatus(st) },
                                    label = { Text("${st.labelEn} · ${st.labelHi}") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = c.copy(alpha = 0.22f),
                                        selectedLabelColor = c
                                    )
                                )
                            }
                        }
                        if (!customer.notes.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Notes: ${customer.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Estimate Summary Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "TOTAL AREA & ESTIMATE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = UnitConverter.formatAreaSqFt(totalSqFt),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = LaserCyan
                                )
                                Text(
                                    text = "${measurements.sumOf { it.safeQuantity }} pcs total",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (rate > 0.0) UnitConverter.formatRupees(estimateTotal) else "Set Rate",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (rate > 0.0) "${UnitConverter.formatRupees(rate)} / sq.ft"
                                    else "Tap edit to add ₹ rate",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (rate > 0.0 && advance > 0.0) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Advance: ${UnitConverter.formatRupees(advance)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusReady
                                )
                                Text(
                                    text = "Balance: ${UnitConverter.formatRupees(balanceDue)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ArcAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Action Buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onMeasureWithCamera,
                        modifier = Modifier
                            .weight(1.25f)
                            .height(50.dp)
                            .testTag("measure_with_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Camera Naap")
                    }
                    OutlinedButton(
                        onClick = { showAddMeasurement = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("add_manual_naap_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Manual")
                    }
                }
            }

            // Measurements List Section Header
            item {
                Text(
                    text = "Measurements (${measurements.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            when (measurementsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        Text(
                            text = measurementsState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                is UiState.Success -> {
                    if (measurements.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.empty_measurements_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                        }
                    } else {
                        items(measurements, key = { it.id }) { item ->
                            MeasurementRowCard(
                                item = item,
                                unit = unit,
                                onEdit = { editingMeasurement = item },
                                onDelete = { onDeleteMeasurement(item.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showEditCustomer) {
        CustomerFormSheet(
            initialJob = customer,
            onDismiss = { showEditCustomer = false },
            onSubmit = { name, phone, address, jobType, r, adv, notes ->
                onUpdateCustomer(name, phone, address, jobType, r, adv, notes)
                showEditCustomer = false
            }
        )
    }

    if (showAddMeasurement) {
        MeasurementFormSheet(
            unit = unit,
            onDismiss = { showAddMeasurement = false },
            onSubmit = { label, wMm, hMm, depthMm, qty, note ->
                onAddMeasurement(label, wMm, hMm, depthMm, qty, note)
                showAddMeasurement = false
            }
        )
    }

    editingMeasurement?.let { target ->
        MeasurementFormSheet(
            unit = unit,
            initialItem = target,
            onDismiss = { editingMeasurement = null },
            onSubmit = { label, wMm, hMm, depthMm, qty, note ->
                onEditMeasurement(target.id, label, wMm, hMm, depthMm, qty, note)
                editingMeasurement = null
            }
        )
    }

    if (showDeleteCustomerDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteCustomerDialog = false },
            title = { Text("Delete Customer?") },
            text = {
                Text("${customer.customerName} aur iske saare saved measurements delete ho jayenge.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteCustomerDialog = false
                        onDeleteCustomer()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCustomerDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MeasurementRowCard(
    item: MeasurementItem,
    unit: MeasureUnit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val sqFt = UnitConverter.areaSqFt(item.widthMm, item.heightMm, item.safeQuantity)
    val isLaser = item.parsedSource == MeasureSource.LASER_CAM

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isLaser) LaserCyan.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isLaser) Icons.Outlined.CameraAlt else Icons.Outlined.Straighten,
                    contentDescription = null,
                    tint = if (isLaser) LaserCyan else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "×${item.safeQuantity}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = UnitConverter.formatCompactDimensions(item.widthMm, item.heightMm, unit),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = LaserCyan
                )
                Text(
                    text = "${UnitConverter.formatAreaSqFt(sqFt)}  •  ${item.parsedSource.label}" +
                        if (!item.note.isNullOrBlank()) "  •  ${item.note}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.cd_edit_item),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
