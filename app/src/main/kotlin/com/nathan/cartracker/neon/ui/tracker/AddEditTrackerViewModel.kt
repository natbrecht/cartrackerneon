package com.nathan.cartracker.neon.ui.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.domain.formatting.formatCleanNumber
import com.nathan.cartracker.neon.domain.model.CardHeight
import com.nathan.cartracker.neon.domain.model.CardWidth
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime

data class AddEditTrackerFormState(
    val isEditing: Boolean = false,
    val name: String = "",
    val type: TrackerType = TrackerType.SERVICE,
    val widthType: CardWidth = CardWidth.HALF,
    val heightType: CardHeight = CardHeight.FULL,
    val lastDoneMileage: String = "100000",
    val lastDoneDate: LocalDateTime = LocalDateTime.now(),
    val isMileageBased: Boolean = true,
    val isTimeBased: Boolean = false,
    val mileageInterval: String = "10000",
    val timeIntervalDays: String = "365",
    val currentValue: String = "",
    val maxValue: String = "",
    val unit: String = "",
    val reminderDays: String = "30",
    val serviceReminderDays: String = "",
    val nameError: String? = null,
    val lastDoneMileageError: String? = null,
    val mileageIntervalError: String? = null,
    val timeIntervalError: String? = null,
    val serviceReminderDaysError: String? = null,
    val currentValueError: String? = null,
    val maxValueError: String? = null,
    val unitError: String? = null,
    val reminderDaysError: String? = null,
)

sealed interface TrackerSaveOutcome {
    data object Saved : TrackerSaveOutcome
    data class ValidationBanner(val message: String) : TrackerSaveOutcome
    data object FieldErrors : TrackerSaveOutcome
}

class AddEditTrackerViewModel(
    private val trackerId: String?,
    private val carRepository: CarRepository,
) : ViewModel() {

    private val existingTracker: TrackerWidget? = run {
        val car = carRepository.state.value.activeCar
        if (trackerId != null && car != null) {
            car.widgets.firstOrNull { it.id == trackerId }
        } else {
            null
        }
    }

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<AddEditTrackerFormState> = _state.asStateFlow()

    private fun buildInitialState(): AddEditTrackerFormState {
        val currentCarMileage = carRepository.state.value.activeCar?.currentMileage ?: 100_000
        val t = existingTracker
        return if (t != null) {
            AddEditTrackerFormState(
                isEditing = true,
                name = t.name,
                type = t.type,
                widthType = t.widthType,
                heightType = t.heightType,
                lastDoneMileage = t.lastDoneMileage.toString(),
                lastDoneDate = t.lastDoneDate,
                isMileageBased = t.isMileageBased,
                isTimeBased = t.isTimeBased,
                mileageInterval = t.mileageInterval.toString(),
                timeIntervalDays = t.timeIntervalDays.toString(),
                currentValue = formatCleanNumber(t.currentValue ?: 0.0),
                maxValue = formatCleanNumber(t.maxValue ?: 100.0),
                unit = t.unit.orEmpty(),
                reminderDays = (t.reminderDays ?: 30).toString(),
                serviceReminderDays = if (t.type == TrackerType.SERVICE) t.reminderDays?.toString().orEmpty() else "",
            )
        } else {
            AddEditTrackerFormState(
                isEditing = false,
                lastDoneMileage = currentCarMileage.toString(),
                lastDoneDate = LocalDateTime.now(),
            )
        }
    }

    fun onNameChanged(v: String) = _state.update { it.copy(name = v, nameError = null) }

    fun onTypeSelected(type: TrackerType) = _state.update { current ->
        if (type == TrackerType.EVENT) {
            current.copy(type = type, widthType = CardWidth.FULL, heightType = CardHeight.FULL)
        } else {
            current.copy(type = type)
        }
    }

    fun onWidthChanged(width: CardWidth) = _state.update { it.copy(widthType = width) }
    fun onHeightChanged(height: CardHeight) = _state.update { it.copy(heightType = height) }
    fun onLastDoneMileageChanged(v: String) = _state.update { it.copy(lastDoneMileage = v, lastDoneMileageError = null) }
    fun onLastDoneDateChanged(d: LocalDateTime) = _state.update { it.copy(lastDoneDate = d) }
    fun onMileageBasedChanged(v: Boolean) = _state.update { it.copy(isMileageBased = v, mileageIntervalError = null) }
    fun onTimeBasedChanged(v: Boolean) = _state.update {
        it.copy(isTimeBased = v, timeIntervalError = null, serviceReminderDaysError = null)
    }
    fun onMileageIntervalChanged(v: String) = _state.update { it.copy(mileageInterval = v, mileageIntervalError = null) }
    fun onTimeIntervalChanged(v: String) = _state.update { it.copy(timeIntervalDays = v, timeIntervalError = null) }
    fun onServiceReminderDaysChanged(v: String) = _state.update { it.copy(serviceReminderDays = v, serviceReminderDaysError = null) }
    fun onCurrentValueChanged(v: String) = _state.update { it.copy(currentValue = v, currentValueError = null) }
    fun onMaxValueChanged(v: String) = _state.update { it.copy(maxValue = v, maxValueError = null) }
    fun onUnitChanged(v: String) = _state.update { it.copy(unit = v, unitError = null) }
    fun onReminderDaysChanged(v: String) = _state.update { it.copy(reminderDays = v, reminderDaysError = null) }

    fun save(): TrackerSaveOutcome {
        val s = _state.value
        if (s.type == TrackerType.SERVICE && !s.isMileageBased && !s.isTimeBased) {
            return TrackerSaveOutcome.ValidationBanner(
                "Please enable at least one tracking method (Mileage or Time).",
            )
        }

        val trimmedName = s.name.trim()
        var nameError: String? = null
        var lastDoneMileageError: String? = null
        var mileageIntervalError: String? = null
        var timeIntervalError: String? = null
        var serviceReminderDaysError: String? = null
        var currentValueError: String? = null
        var maxValueError: String? = null
        var unitError: String? = null
        var reminderDaysError: String? = null

        if (trimmedName.isEmpty()) nameError = "Please enter a category name"

        val parsedLastMileage = s.lastDoneMileage.trim().toIntOrNull()
        val parsedMileageInterval = s.mileageInterval.trim().toIntOrNull()
        val parsedTimeInterval = s.timeIntervalDays.trim().toIntOrNull()
        val trimmedServiceReminder = s.serviceReminderDays.trim()
        val parsedServiceReminder = if (trimmedServiceReminder.isEmpty()) null else trimmedServiceReminder.toIntOrNull()
        val parsedCurrentValue = s.currentValue.trim().replace(',', '.').toDoubleOrNull()
        val parsedMaxValue = s.maxValue.trim().replace(',', '.').toDoubleOrNull()
        val parsedReminderDays = s.reminderDays.trim().toIntOrNull()
        val trimmedUnit = s.unit.trim()

        when (s.type) {
            TrackerType.SERVICE -> {
                if (parsedLastMileage == null || parsedLastMileage < 0) {
                    lastDoneMileageError = "Please enter a valid mileage"
                }
                if (s.isMileageBased && (parsedMileageInterval == null || parsedMileageInterval <= 0)) {
                    mileageIntervalError = "Please enter a valid mileage interval"
                }
                if (s.isTimeBased && (parsedTimeInterval == null || parsedTimeInterval <= 0)) {
                    timeIntervalError = "Please enter a valid number of days"
                }
                if (s.isTimeBased && trimmedServiceReminder.isNotEmpty() && (parsedServiceReminder == null || parsedServiceReminder <= 0)) {
                    serviceReminderDaysError = "Enter days > 0 (or leave blank)"
                }
            }
            TrackerType.LIMIT -> {
                if (parsedCurrentValue == null || !parsedCurrentValue.isFinite()) {
                    currentValueError = "Enter number"
                }
                if (parsedMaxValue == null || !parsedMaxValue.isFinite() || parsedMaxValue <= 0.0) {
                    maxValueError = "Enter limit > 0"
                }
                if (trimmedUnit.isEmpty()) {
                    unitError = "Enter unit"
                }
                if (parsedReminderDays == null || parsedReminderDays <= 0) {
                    reminderDaysError = "Enter days > 0"
                }
                if (parsedLastMileage == null || parsedLastMileage < 0) {
                    lastDoneMileageError = "Please enter a valid mileage"
                }
            }
            TrackerType.EVENT -> Unit
        }

        val hasErrors = listOf(
            nameError,
            lastDoneMileageError,
            mileageIntervalError,
            timeIntervalError,
            serviceReminderDaysError,
            currentValueError,
            maxValueError,
            unitError,
            reminderDaysError,
        ).any { it != null }

        if (hasErrors) {
            _state.update {
                it.copy(
                    nameError = nameError,
                    lastDoneMileageError = lastDoneMileageError,
                    mileageIntervalError = mileageIntervalError,
                    timeIntervalError = timeIntervalError,
                    serviceReminderDaysError = serviceReminderDaysError,
                    currentValueError = currentValueError,
                    maxValueError = maxValueError,
                    unitError = unitError,
                    reminderDaysError = reminderDaysError,
                )
            }
            return TrackerSaveOutcome.FieldErrors
        }

        val resolvedReminderDays = when (s.type) {
            TrackerType.LIMIT -> parsedReminderDays
            TrackerType.SERVICE -> if (s.isTimeBased) parsedServiceReminder else null
            TrackerType.EVENT -> null
        }

        val widget = TrackerWidget(
            id = existingTracker?.id ?: carRepository.nextId(),
            name = trimmedName,
            lastDoneDate = if (s.type == TrackerType.EVENT) LocalDateTime.now() else s.lastDoneDate,
            lastDoneMileage = if (s.type == TrackerType.EVENT) 0 else parsedLastMileage!!,
            isMileageBased = s.type == TrackerType.SERVICE && s.isMileageBased,
            isTimeBased = s.type == TrackerType.SERVICE && s.isTimeBased,
            mileageInterval = if (s.type == TrackerType.SERVICE && s.isMileageBased) parsedMileageInterval!! else 0,
            timeIntervalDays = if (s.type == TrackerType.SERVICE && s.isTimeBased) parsedTimeInterval!! else 0,
            colorValue = existingTracker?.colorValue ?: TrackerWidget.DEFAULT_COLOR_VALUE,
            widthType = if (s.type == TrackerType.EVENT) CardWidth.FULL else s.widthType,
            heightType = if (s.type == TrackerType.EVENT) CardHeight.FULL else s.heightType,
            type = s.type,
            currentValue = if (s.type == TrackerType.LIMIT) parsedCurrentValue else null,
            maxValue = if (s.type == TrackerType.LIMIT) parsedMaxValue else null,
            unit = if (s.type == TrackerType.LIMIT) trimmedUnit else null,
            reminderDays = resolvedReminderDays,
            eventLogs = existingTracker?.eventLogs,
        )

        if (existingTracker != null) {
            carRepository.updateTrackerWidget(widget)
        } else {
            carRepository.addTrackerWidget(widget)
        }
        return TrackerSaveOutcome.Saved
    }

    companion object {
        fun factory(
            trackerId: String?,
            carRepository: CarRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AddEditTrackerViewModel(trackerId, carRepository) as T
        }
    }
}
