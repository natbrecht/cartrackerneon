package com.nathan.cartracker.neon.ui.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.domain.model.EventLog
import com.nathan.cartracker.neon.domain.model.TrackerStatus
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDateTime

data class TrackerDetailUiState(
    val isLoaded: Boolean = false,
    val tracker: TrackerWidget? = null,
    val currentMileage: Int = 0,
    val status: TrackerStatus? = null,
    val hasCar: Boolean = true,
)

class TrackerDetailViewModel(
    private val trackerId: String,
    private val carRepository: CarRepository,
) : ViewModel() {

    private fun mapState(store: com.nathan.cartracker.neon.data.repository.CarStoreState): TrackerDetailUiState {
        if (store.isLoading) return TrackerDetailUiState(isLoaded = false)
        val car = store.activeCar
        if (car == null) {
            return TrackerDetailUiState(isLoaded = true, hasCar = false)
        }
        val tracker = car.widgets.firstOrNull { it.id == trackerId }
        return TrackerDetailUiState(
            isLoaded = true,
            tracker = tracker,
            currentMileage = car.currentMileage,
            status = tracker?.let { TrackerStatus.of(it, car.currentMileage) },
            hasCar = true,
        )
    }

    val uiState: StateFlow<TrackerDetailUiState> = carRepository.state
        .map(::mapState)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = mapState(carRepository.state.value),
        )

    fun deleteTracker() {
        carRepository.deleteTrackerWidget(trackerId)
    }

    fun resetServiceTracker() {
        carRepository.resetTrackerWidget(trackerId)
    }

    fun updateLimitValue(newValue: Double, odometer: Int) {
        carRepository.updateLimitValue(
            widgetId = trackerId,
            newValue = newValue,
            odometer = odometer,
        )
    }

    fun logEventOccurrence(
        date: LocalDateTime,
        mileage: Int,
        severity: Double,
        notes: String,
    ) {
        val log = EventLog(
            id = carRepository.nextId(),
            date = date,
            mileage = mileage,
            severity = severity,
            notes = notes.trim(),
        )
        carRepository.logEventOccurrence(trackerId, log)
    }

    fun deleteEventOccurrence(eventLogId: String) {
        carRepository.deleteEventOccurrence(trackerId, eventLogId)
    }

    companion object {
        fun factory(
            trackerId: String,
            carRepository: CarRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TrackerDetailViewModel(trackerId, carRepository) as T
        }
    }
}
