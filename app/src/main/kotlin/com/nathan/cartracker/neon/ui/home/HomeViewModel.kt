package com.nathan.cartracker.neon.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.domain.model.FuelStats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val isLoading: Boolean = true,
    val cars: List<Car> = emptyList(),
    val activeCar: Car? = null,
    val fuelStats: FuelStats = FuelStats.compute(emptyList()),
)

class HomeViewModel(
    private val carRepository: CarRepository,
) : ViewModel() {

    private fun mapState(store: com.nathan.cartracker.neon.data.repository.CarStoreState): HomeUiState {
        val active = store.activeCar
        return HomeUiState(
            isLoading = store.isLoading,
            cars = store.cars,
            activeCar = active,
            fuelStats = FuelStats.compute(active?.fuelLogs ?: emptyList()),
        )
    }

    val uiState: StateFlow<HomeUiState> = carRepository.state
        .map(::mapState)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = mapState(carRepository.state.value),
        )

    fun addCar(name: String, currentMileage: Int) {
        carRepository.addCar(name = name, currentMileage = currentMileage)
    }

    fun selectCar(carId: String) {
        carRepository.selectCar(carId)
    }

    fun updateCarName(carId: String, newName: String) {
        carRepository.updateCarName(carId, newName)
    }

    fun updateCarMileage(carId: String, newMileage: Int) {
        carRepository.updateCarMileage(carId, newMileage)
    }

    fun deleteCar(carId: String) {
        carRepository.deleteCar(carId)
    }

    fun reorderTrackers(oldIndex: Int, newIndex: Int) {
        carRepository.reorderTrackerWidgets(oldIndex, newIndex)
    }

    companion object {
        fun factory(carRepository: CarRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(carRepository) as T
            }
    }
}
