package com.nathan.cartracker.neon.ui.fuel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.domain.formatting.formatCleanNumber
import com.nathan.cartracker.neon.domain.model.FuelLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime

data class AddEditFuelFormState(
    val isEditing: Boolean = false,
    val date: LocalDateTime = LocalDateTime.now(),
    val mileage: String = "0",
    val liters: String = "40",
    val pricePerLiter: String = "38.5",
    val isFullTank: Boolean = true,
    val mileageError: String? = null,
    val litersError: String? = null,
    val priceError: String? = null,
) {
    val estimatedTotalCost: Double?
        get() {
            val l = liters.trim().replace(',', '.').toDoubleOrNull() ?: return null
            val p = pricePerLiter.trim().replace(',', '.').toDoubleOrNull() ?: return null
            return if (l > 0.0 && p > 0.0 && l.isFinite() && p.isFinite()) l * p else null
        }
}

class AddEditFuelLogViewModel(
    private val fuelLogId: String?,
    private val carRepository: CarRepository,
) : ViewModel() {

    private val existingLog: FuelLog? = run {
        val car = carRepository.state.value.activeCar
        if (fuelLogId != null && car != null) {
            car.fuelLogs.firstOrNull { it.id == fuelLogId }
        } else {
            null
        }
    }

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<AddEditFuelFormState> = _state.asStateFlow()

    private fun buildInitialState(): AddEditFuelFormState {
        val log = existingLog
        if (log != null) {
            return AddEditFuelFormState(
                isEditing = true,
                date = log.date,
                mileage = log.mileage.toString(),
                liters = formatCleanNumber(log.liters),
                pricePerLiter = formatCleanNumber(log.pricePerLiter),
                isFullTank = log.isFullTank,
            )
        }

        val car = carRepository.state.value.activeCar
        val rememberedPrice = car?.fuelLogs?.lastOrNull()?.pricePerLiter ?: 38.50
        return AddEditFuelFormState(
            isEditing = false,
            date = LocalDateTime.now(),
            mileage = (car?.currentMileage ?: 0).toString(),
            liters = "40.0",
            pricePerLiter = formatCleanNumber(rememberedPrice),
            isFullTank = true,
        )
    }

    fun onDateChanged(date: LocalDateTime) = _state.update { it.copy(date = date) }
    fun onMileageChanged(v: String) = _state.update { it.copy(mileage = v, mileageError = null) }
    fun onLitersChanged(v: String) = _state.update { it.copy(liters = v, litersError = null) }
    fun onPriceChanged(v: String) = _state.update { it.copy(pricePerLiter = v, priceError = null) }
    fun onFullTankChanged(isFullTank: Boolean) = _state.update { it.copy(isFullTank = isFullTank) }

    fun save(): Boolean {
        val s = _state.value
        val parsedMileage = s.mileage.trim().toIntOrNull()
        val parsedLiters = s.liters.trim().replace(',', '.').toDoubleOrNull()
        val parsedPrice = s.pricePerLiter.trim().replace(',', '.').toDoubleOrNull()

        var mileageError: String? = null
        var litersError: String? = null
        var priceError: String? = null

        if (parsedMileage == null || parsedMileage < 0) {
            mileageError = "Please enter a valid mileage"
        }
        if (parsedLiters == null || !parsedLiters.isFinite() || parsedLiters <= 0.0) {
            litersError = "Please enter a valid fuel volume"
        }
        if (parsedPrice == null || !parsedPrice.isFinite() || parsedPrice <= 0.0) {
            priceError = "Please enter a valid price"
        }

        if (mileageError != null || litersError != null || priceError != null) {
            _state.update {
                it.copy(
                    mileageError = mileageError,
                    litersError = litersError,
                    priceError = priceError,
                )
            }
            return false
        }

        val log = FuelLog(
            id = existingLog?.id ?: carRepository.nextId(),
            date = s.date,
            mileage = parsedMileage!!,
            liters = parsedLiters!!,
            pricePerLiter = parsedPrice!!,
            isFullTank = s.isFullTank,
        )

        if (existingLog != null) {
            carRepository.updateFuelLog(log)
        } else {
            carRepository.addFuelLog(log)
        }
        return true
    }

    companion object {
        fun factory(
            fuelLogId: String?,
            carRepository: CarRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AddEditFuelLogViewModel(fuelLogId, carRepository) as T
        }
    }
}
