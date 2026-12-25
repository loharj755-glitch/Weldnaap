package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.Fence
import androidx.compose.material.icons.outlined.Garage
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Stairs
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CustomerJob
import com.example.model.JobStatus
import com.example.model.JobType
import com.example.model.MeasureUnit
import com.example.model.MeasurementItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.StatusDelivered
import com.example.ui.theme.StatusNaap
import com.example.ui.theme.StatusOrder
import com.example.ui.theme.StatusReady
import com.example.ui.theme.StatusWork
import com.example.util.UnitConverter
import java.util.Locale
import kotlin.math.floor

fun jobStatusColor(status: JobStatus): Color = when (status) {
    JobStatus.NAAP -> StatusNaap
    JobStatus.ORDER -> StatusOrder
    JobStatus.WORK -> StatusWork
    JobStatus.READY -> StatusReady
    JobStatus.DELIVERED -> StatusDelivered
}

fun jobTypeIcon(jobType: JobType): ImageVector = when (jobType) {
    JobType.GATE -> Icons.Outlined.Fence
    JobType.GRILL -> Icons.Outlined.GridOn
    JobType.SHUTTER -> Icons.Outlined.Garage
    JobType.RAILING -> Icons.Outlined.Stairs
    JobType.WINDOW -> Icons.Outlined.Window
    JobType.SHED -> Icons.Outlined.HomeWork
    JobType.DOOR -> Icons.Outlined.DoorFront
    JobType.CUSTOM -> Icons.Outlined.Build
}

@Composable
fun StatusBadge(
    status: JobStatus,
    modifier: Modifier = Modifier
) {
    val color = jobStatusColor(status)
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = status.labelEn,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveLaserMeasurementSheet(
    widthMm: Double,
    heightMm: Double,
    distanceCm: Double,
    unit: MeasureUnit,
    customers: List<CustomerJob>,
    preselectedCustomerId: String?,
    onDismiss: () -> Unit,
    onSaveToExistingCustomer: (customerId: String, label: String, qty: Int, note: String?) -> Unit,
    onSaveToNewCustomer: (name: String, phone: String, jobType: JobType, label: String) -> Unit,
    onSaveQuickOnly: (label: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember {
        mutableIntStateOf(if (customers.isNotEmpty()) 0 else 1)
    }
    var itemLabel by remember { mutableStateOf("Main Gate") }
    var qtyText by remember { mutableStateOf("1") }
    var noteText by remember { mutableStateOf("") }
    var selectedCustId by remember {
        mutableStateOf(
            preselectedCustomerId
                ?: customers.firstOrNull()?.id
                ?: ""
        )
    }
    var newCustName by remember { mutableStateOf("") }
    var newCustPhone by remember { mutableStateOf("") }
    var newJobType by remember { mutableStateOf(JobType.GATE) }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Save Laser Naap",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))

            // Captured Readout Pill
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LaserCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "WIDTH × HEIGHT",
                            style = MaterialTheme.typography.labelSmall,
                            color = LaserCyan
                        )
                        Text(
                            text = UnitConverter.formatCompactDimensions(widthMm, heightMm, unit),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "AREA",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = UnitConverter.formatAreaSqFt(
                                UnitConverter.areaSqFt(widthMm, heightMm, 1)
                            ),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = itemLabel,
                onValueChange = { itemLabel = it; validationError = null },
                label = { Text("Item Naam (e.g. Main Gate, Window Grill)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_laser_label_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0; validationError = null },
                    text = { Text("Existing") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1; validationError = null },
                    text = { Text("New Customer") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2; validationError = null },
                    text = { Text("Quick Log") }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (selectedTab) {
                0 -> {
                    if (customers.isEmpty()) {
                        Text(
                            text = "Abhi koi customer saved nahi hai. 'New Customer' ya 'Quick Log' chunein.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        Text(
                            text = "Customer chunein:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            customers.forEach { customer ->
                                FilterChip(
                                    selected = selectedCustId == customer.id,
                                    onClick = { selectedCustId = customer.id; validationError = null },
                                    label = {
                                        Text(
                                            text = customer.customerName,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = qtyText,
                                onValueChange = { qtyText = it.filter { c -> c.isDigit() }.take(3) },
                                label = { Text("Qty (Nag)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(0.35f)
                            )
                            OutlinedTextField(
                                value = noteText,
                                onValueChange = { noteText = it },
                                label = { Text("Note (Pipe/Design)") },
                                singleLine = true,
                                modifier = Modifier.weight(0.65f)
                            )
                        }
                    }
                }

                1 -> {
                    OutlinedTextField(
                        value = newCustName,
                        onValueChange = { newCustName = it; validationError = null },
                        label = { Text("Customer Name *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_new_customer_name")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newCustPhone,
                        onValueChange = { newCustPhone = it.take(20) },
                        label = { Text("Mobile Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_new_customer_phone")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Kaam ka prakar:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JobType.entries.forEach { type ->
                            FilterChip(
                                selected = newJobType == type,
                                onClick = { newJobType = type },
                                label = { Text(type.labelEn) }
                            )
                        }
                    }
                }

                2 -> {
                    Text(
                        text = "Ye naap 'Tools > Quick History' me save hoga (distance: ${distanceCm.toInt()} cm).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!validationError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = validationError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val label = itemLabel.trim().ifEmpty { "Laser Naap" }
                        when (selectedTab) {
                            0 -> {
                                if (selectedCustId.isBlank()) {
                                    validationError = "Please select a customer"
                                } else {
                                    val qty = (qtyText.toIntOrNull() ?: 1).coerceIn(1, 999)
                                    onSaveToExistingCustomer(
                                        selectedCustId,
                                        label,
                                        qty,
                                        noteText.trim().takeIf { it.isNotEmpty() }
                                    )
                                }
                            }

                            1 -> {
                                if (newCustName.trim().isEmpty()) {
                                    validationError = "Customer name likhna zaroori hai"
                                } else {
                                    onSaveToNewCustomer(
                                        newCustName.trim(),
                                        newCustPhone.trim(),
                                        newJobType,
                                        label
                                    )
                                }
                            }

                            2 -> onSaveQuickOnly(label)
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("confirm_save_laser_button")
                ) {
                    Text("Save Naap")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerFormSheet(
    initialJob: CustomerJob? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        phone: String,
        address: String?,
        jobType: JobType,
        rate: Double?,
        advance: Double?,
        notes: String?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initialJob?.customerName ?: "") }
    var phone by remember { mutableStateOf(initialJob?.phone ?: "") }
    var address by remember { mutableStateOf(initialJob?.address ?: "") }
    var jobType by remember { mutableStateOf(initialJob?.parsedJobType ?: JobType.GATE) }
    var rateText by remember {
        mutableStateOf(
            initialJob?.ratePerSqFt?.takeIf { it > 0.0 }?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var advanceText by remember {
        mutableStateOf(
            initialJob?.advancePaid?.takeIf { it > 0.0 }?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var notes by remember { mutableStateOf(initialJob?.notes ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (initialJob == null) "New Customer (नया ग्राहक)" else "Edit Customer",
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorText = null },
                label = { Text("Customer Name *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_name_input")
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.take(20) },
                label = { Text("Mobile Number") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_phone_input")
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(200) },
                label = { Text("Site Address / Area") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Apartment, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Kaam ka Prakar (Work Type)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                JobType.entries.forEach { type ->
                    FilterChip(
                        selected = jobType == type,
                        onClick = { jobType = type },
                        label = { Text("${type.labelEn} · ${type.labelHi}") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                    label = { Text("Rate ₹/sq.ft") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = advanceText,
                    onValueChange = { advanceText = it.filter { c -> c.isDigit() || c == '.' }.take(9) },
                    label = { Text("Advance ₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(1000) },
                label = { Text("Notes (Pipe gauge, design, color)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            errorText = "Customer name likhna zaroori hai"
                        } else {
                            onSubmit(
                                name.trim(),
                                phone.trim(),
                                address.trim().takeIf { it.isNotEmpty() },
                                jobType,
                                rateText.toDoubleOrNull(),
                                advanceText.toDoubleOrNull(),
                                notes.trim().takeIf { it.isNotEmpty() }
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_customer_button")
                ) {
                    Text(if (initialJob == null) "Add Customer" else "Save Changes")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementFormSheet(
    unit: MeasureUnit,
    initialItem: MeasurementItem? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        label: String,
        widthMm: Double,
        heightMm: Double,
        depthMm: Double?,
        qty: Int,
        note: String?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember { mutableStateOf(initialItem?.label ?: "Main Gate") }
    var activeUnit by remember { mutableStateOf(unit) }

    val initWFt = initialItem?.let { floor(it.widthMm / UnitConverter.MM_PER_FOOT).toInt() } ?: 0
    val initWIn = initialItem?.let {
        val rem = (it.widthMm - initWFt * UnitConverter.MM_PER_FOOT) / UnitConverter.MM_PER_INCH
        String.format(Locale.US, "%.1f", rem)
    } ?: ""
    val initHFt = initialItem?.let { floor(it.heightMm / UnitConverter.MM_PER_FOOT).toInt() } ?: 0
    val initHIn = initialItem?.let {
        val rem = (it.heightMm - initHFt * UnitConverter.MM_PER_FOOT) / UnitConverter.MM_PER_INCH
        String.format(Locale.US, "%.1f", rem)
    } ?: ""

    var widthPrimary by remember(activeUnit) {
        mutableStateOf(
            if (initialItem == null) ""
            else if (activeUnit == MeasureUnit.FT_IN) initWFt.toString()
            else String.format(Locale.US, "%.1f", UnitConverter.toUnitDouble(initialItem.widthMm, activeUnit))
        )
    }
    var widthInches by remember(activeUnit) {
        mutableStateOf(if (activeUnit == MeasureUnit.FT_IN && initialItem != null) initWIn else "")
    }
    var heightPrimary by remember(activeUnit) {
        mutableStateOf(
            if (initialItem == null) ""
            else if (activeUnit == MeasureUnit.FT_IN) initHFt.toString()
            else String.format(Locale.US, "%.1f", UnitConverter.toUnitDouble(initialItem.heightMm, activeUnit))
        )
    }
    var heightInches by remember(activeUnit) {
        mutableStateOf(if (activeUnit == MeasureUnit.FT_IN && initialItem != null) initHIn else "")
    }
    var qtyText by remember { mutableStateOf(initialItem?.safeQuantity?.toString() ?: "1") }
    var note by remember { mutableStateOf(initialItem?.note ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (initialItem == null) "Manual Naap Add Karein" else "Edit Measurement",
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Label (e.g. Main Gate, Window 1)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("measurement_label_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MeasureUnit.entries.forEach { u ->
                    FilterChip(
                        selected = activeUnit == u,
                        onClick = { activeUnit = u },
                        label = { Text(u.shortLabel) }
                    )
                }
            }

            // Width row
            Text(
                text = "Width / चौड़ाई",
                style = MaterialTheme.typography.labelMedium,
                color = LaserCyan
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = widthPrimary,
                    onValueChange = { widthPrimary = it.filter { c -> c.isDigit() || c == '.' }.take(8); errorText = null },
                    label = {
                        Text(if (activeUnit == MeasureUnit.FT_IN) "Feet" else activeUnit.shortLabel)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                if (activeUnit == MeasureUnit.FT_IN) {
                    OutlinedTextField(
                        value = widthInches,
                        onValueChange = { widthInches = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                        label = { Text("Inches") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Height row
            Text(
                text = "Height / ऊंचाई",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = heightPrimary,
                    onValueChange = { heightPrimary = it.filter { c -> c.isDigit() || c == '.' }.take(8); errorText = null },
                    label = {
                        Text(if (activeUnit == MeasureUnit.FT_IN) "Feet" else activeUnit.shortLabel)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                if (activeUnit == MeasureUnit.FT_IN) {
                    OutlinedTextField(
                        value = heightInches,
                        onValueChange = { heightInches = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                        label = { Text("Inches") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Quantity (Nag)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.4f)
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(400) },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
            }

            val previewW = UnitConverter.fromInputToMm(
                widthPrimary.toDoubleOrNull() ?: 0.0,
                widthInches.toDoubleOrNull() ?: 0.0,
                activeUnit
            )
            val previewH = UnitConverter.fromInputToMm(
                heightPrimary.toDoubleOrNull() ?: 0.0,
                heightInches.toDoubleOrNull() ?: 0.0,
                activeUnit
            )
            val previewQty = (qtyText.toIntOrNull() ?: 1).coerceIn(1, 999)
            if (previewW > 0.0 && previewH > 0.0) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = UnitConverter.formatCompactDimensions(previewW, previewH, activeUnit),
                            style = MaterialTheme.typography.labelSmall,
                            color = LaserCyan
                        )
                        Text(
                            text = UnitConverter.formatAreaSqFt(
                                UnitConverter.areaSqFt(previewW, previewH, previewQty)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (previewW <= 0.0 && previewH <= 0.0) {
                            errorText = "Width ya height daalna zaroori hai"
                        } else {
                            onSubmit(
                                label.trim().ifEmpty { "Naap" },
                                previewW,
                                previewH,
                                null,
                                previewQty,
                                note.trim().takeIf { it.isNotEmpty() }
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_manual_measurement_button")
                ) {
                    Text("Save")
                }
            }
        }
    }
}
