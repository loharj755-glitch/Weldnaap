package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.data.PreferencesRepository
import com.example.data.WeldNaapRepository
import com.example.model.CustomerJob
import com.example.model.JobStatus
import com.example.model.JobType
import com.example.model.MeasureSource
import com.example.model.MeasureUnit
import com.example.model.MeasurementItem
import com.example.model.QuickMeasurement
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class WeldNaapViewModel(
    private val repository: WeldNaapRepository,
    private val preferencesRepository: PreferencesRepository,
    private val currentUserId: String
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppPreferences()
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusFilter = MutableStateFlow<JobStatus?>(null)
    val statusFilter: StateFlow<JobStatus?> = _statusFilter.asStateFlow()

    private val _selectedCustomerId = MutableStateFlow<String?>(null)
    val selectedCustomerId: StateFlow<String?> = _selectedCustomerId.asStateFlow()

    private val _measureTargetCustomerId = MutableStateFlow<String?>(null)
    val measureTargetCustomerId: StateFlow<String?> = _measureTargetCustomerId.asStateFlow()

    private val _userMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val userMessage: SharedFlow<String> = _userMessage.asSharedFlow()

    val customersState: StateFlow<UiState<List<CustomerJob>>> =
        repository.observeCustomers(currentUserId)
            .map<List<CustomerJob>, UiState<List<CustomerJob>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing customers", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load customer diary"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val filteredCustomers: StateFlow<UiState<List<CustomerJob>>> = combine(
        customersState,
        _searchQuery,
        _statusFilter
    ) { state, query, status ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val q = query.trim().lowercase()
                val filtered = state.data.filter { job ->
                    val matchesStatus = status == null || job.parsedStatus == status
                    val matchesQuery = q.isEmpty() ||
                        job.customerName.lowercase().contains(q) ||
                        job.phone.lowercase().contains(q) ||
                        (job.address?.lowercase()?.contains(q) == true) ||
                        job.parsedJobType.labelEn.lowercase().contains(q)
                    matchesStatus && matchesQuery
                }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
    )

    val selectedCustomerMeasurements: StateFlow<UiState<List<MeasurementItem>>> =
        _selectedCustomerId
            .flatMapLatest { customerId ->
                if (customerId.isNullOrBlank()) {
                    flowOf<UiState<List<MeasurementItem>>>(UiState.Success(emptyList()))
                } else {
                    repository.observeMeasurements(currentUserId, customerId)
                        .map<List<MeasurementItem>, UiState<List<MeasurementItem>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            Log.w(TAG, "Error observing measurements", rootError)
                            emit(UiState.Error(rootError.message ?: "Failed to load measurements"))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val quickMeasurementsState: StateFlow<UiState<List<QuickMeasurement>>> =
        repository.observeQuickMeasurements(currentUserId)
            .map<List<QuickMeasurement>, UiState<List<QuickMeasurement>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing quick measurements", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load quick history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectStatusFilter(status: JobStatus?) {
        _statusFilter.value = status
    }

    fun selectCustomer(customerId: String?) {
        _selectedCustomerId.value = customerId
    }

    fun setMeasureTargetCustomer(customerId: String?) {
        _measureTargetCustomerId.value = customerId
    }

    fun setPreferredUnit(unit: MeasureUnit) {
        viewModelScope.launch { preferencesRepository.setPreferredUnit(unit) }
    }

    fun setCameraHeightCm(heightCm: Double) {
        viewModelScope.launch { preferencesRepository.setCameraHeightCm(heightCm) }
    }

    fun setDefaultDistanceCm(distanceCm: Double) {
        viewModelScope.launch { preferencesRepository.setDefaultDistanceCm(distanceCm) }
    }

    fun setDarkTheme(dark: Boolean) {
        viewModelScope.launch { preferencesRepository.setDarkTheme(dark) }
    }

    fun createCustomer(
        name: String,
        phone: String,
        address: String?,
        jobType: JobType,
        ratePerSqFt: Double? = null,
        advancePaid: Double? = null,
        notes: String? = null,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.addCustomer(
                customerName = name,
                phone = phone,
                address = address,
                jobType = jobType,
                status = JobStatus.NAAP,
                ratePerSqFt = ratePerSqFt,
                advancePaid = advancePaid,
                notes = notes
            )
            result.onSuccess { newId ->
                _userMessage.tryEmit("Customer saved: $name")
                onCreated(newId)
            }.onFailure { err ->
                _userMessage.tryEmit(err.localizedMessage ?: "Failed to save customer")
            }
        }
    }

    fun updateCustomer(
        customerId: String,
        customerName: String? = null,
        phone: String? = null,
        address: String? = null,
        jobType: JobType? = null,
        status: JobStatus? = null,
        ratePerSqFt: Double? = null,
        advancePaid: Double? = null,
        notes: String? = null
    ) {
        viewModelScope.launch {
            repository.updateCustomer(
                customerId = customerId,
                customerName = customerName,
                phone = phone,
                address = address,
                jobType = jobType,
                status = status,
                ratePerSqFt = ratePerSqFt,
                advancePaid = advancePaid,
                notes = notes
            ).onSuccess {
                _userMessage.tryEmit("Updated successfully")
            }.onFailure { err ->
                _userMessage.tryEmit(err.localizedMessage ?: "Update failed")
            }
        }
    }

    fun deleteCustomer(customerId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteCustomer(customerId)
                .onSuccess {
                    if (_selectedCustomerId.value == customerId) _selectedCustomerId.value = null
                    _userMessage.tryEmit("Customer deleted")
                    onDeleted()
                }
                .onFailure { err ->
                    _userMessage.tryEmit(err.localizedMessage ?: "Delete failed")
                }
        }
    }

    fun saveMeasurementToCustomer(
        customerId: String,
        label: String,
        widthMm: Double,
        heightMm: Double,
        depthMm: Double? = null,
        quantity: Int = 1,
        source: MeasureSource,
        note: String? = null,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addMeasurement(
                customerId = customerId,
                label = label,
                widthMm = widthMm,
                heightMm = heightMm,
                depthMm = depthMm,
                quantity = quantity,
                source = source,
                note = note
            ).onSuccess {
                _userMessage.tryEmit("Naap saved: $label")
                onSaved()
            }.onFailure { err ->
                _userMessage.tryEmit(err.localizedMessage ?: "Could not save naap")
            }
        }
    }

    fun updateMeasurement(
        customerId: String,
        measurementId: String,
        label: String,
        widthMm: Double,
        heightMm: Double,
        depthMm: Double? = null,
        quantity: Int,
        note: String? = null
    ) {
        viewModelScope.launch {
            repository.updateMeasurement(
                customerId = customerId,
                measurementId = measurementId,
                label = label,
                widthMm = widthMm,
                heightMm = heightMm,
                depthMm = depthMm,
                quantity = quantity,
                note = note
            ).onSuccess {
                _userMessage.tryEmit("Measurement updated")
            }.onFailure { err ->
                _userMessage.tryEmit(err.localizedMessage ?: "Update failed")
            }
        }
    }

    fun deleteMeasurement(customerId: String, measurementId: String) {
        viewModelScope.launch {
            repository.deleteMeasurement(customerId, measurementId)
                .onSuccess { _userMessage.tryEmit("Measurement deleted") }
                .onFailure { err -> _userMessage.tryEmit(err.localizedMessage ?: "Delete failed") }
        }
    }

    fun saveQuickMeasurement(
        label: String,
        widthMm: Double,
        heightMm: Double,
        distanceCm: Double,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addQuickMeasurement(label, widthMm, heightMm, distanceCm)
                .onSuccess {
                    _userMessage.tryEmit("Quick naap saved")
                    onSaved()
                }
                .onFailure { err ->
                    _userMessage.tryEmit(err.localizedMessage ?: "Save failed")
                }
        }
    }

    fun deleteQuickMeasurement(measurementId: String) {
        viewModelScope.launch {
            repository.deleteQuickMeasurement(measurementId)
                .onSuccess { _userMessage.tryEmit("Removed from history") }
                .onFailure { err -> _userMessage.tryEmit(err.localizedMessage ?: "Delete failed") }
        }
    }

    fun saveNewCustomerWithLaserMeasurement(
        customerName: String,
        phone: String,
        jobType: JobType,
        itemLabel: String,
        widthMm: Double,
        heightMm: Double,
        onSaved: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val custResult = repository.addCustomer(
                customerName = customerName,
                phone = phone,
                address = null,
                jobType = jobType,
                status = JobStatus.NAAP
            )
            custResult.onSuccess { newCustId ->
                repository.addMeasurement(
                    customerId = newCustId,
                    label = itemLabel,
                    widthMm = widthMm,
                    heightMm = heightMm,
                    quantity = 1,
                    source = MeasureSource.LASER_CAM
                ).onSuccess {
                    _userMessage.tryEmit("Saved $customerName + naap!")
                    onSaved(newCustId)
                }.onFailure { err ->
                    _userMessage.tryEmit(err.localizedMessage ?: "Customer saved, naap failed")
                }
            }.onFailure { err ->
                _userMessage.tryEmit(err.localizedMessage ?: "Could not create customer")
            }
        }
    }

    private companion object {
        const val TAG = "WeldNaapVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
