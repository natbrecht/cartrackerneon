package com.nathan.cartracker.neon.ui.fuel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.domain.model.FuelLog
import com.nathan.cartracker.neon.domain.model.FuelStats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class FuelLogsUiState(
    val hasCar: Boolean = true,
    val displayLogs: List<FuelLog> = emptyList(),
    val stats: FuelStats = FuelStats.compute(emptyList()),
)

class FuelLogsViewModel(
    private val carRepository: CarRepository,
) : ViewModel() {

    private fun mapState(store: com.nathan.cartracker.neon.data.repository.CarStoreState): FuelLogsUiState {
        val car = store.activeCar
        return if (car == null) {
            FuelLogsUiState(hasCar = false)
        } else {
            FuelLogsUiState(
                hasCar = true,
                displayLogs = car.fuelLogs.asReversed(),
                stats = FuelStats.compute(car.fuelLogs),
            )
        }
    }

    val uiState: StateFlow<FuelLogsUiState> = carRepository.state
        .map(::mapState)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = mapState(carRepository.state.value),
        )

    fun deleteFuelLog(logId: String) {
        carRepository.deleteFuelLog(logId)
    }

    companion object {
        fun factory(carRepository: CarRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    FuelLogsViewModel(carRepository) as T
            }
    }
}
