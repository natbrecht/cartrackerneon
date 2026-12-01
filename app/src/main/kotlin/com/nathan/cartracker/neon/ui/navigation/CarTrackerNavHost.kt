package com.nathan.cartracker.neon.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.nathan.cartracker.neon.di.AppContainer
import com.nathan.cartracker.neon.ui.backup.BackupViewModel
import com.nathan.cartracker.neon.ui.fuel.AddEditFuelLogScreen
import com.nathan.cartracker.neon.ui.fuel.AddEditFuelLogViewModel
import com.nathan.cartracker.neon.ui.fuel.FuelLogsScreen
import com.nathan.cartracker.neon.ui.fuel.FuelLogsViewModel
import com.nathan.cartracker.neon.ui.home.HomeScreen
import com.nathan.cartracker.neon.ui.home.HomeViewModel
import com.nathan.cartracker.neon.ui.live.LiveScreen
import com.nathan.cartracker.neon.ui.live.LiveSettingsScreen
import com.nathan.cartracker.neon.ui.live.LiveSettingsViewModel
import com.nathan.cartracker.neon.ui.live.LiveViewModel
import com.nathan.cartracker.neon.ui.notifications.RemindersViewModel
import com.nathan.cartracker.neon.ui.tracker.AddEditTrackerScreen
import com.nathan.cartracker.neon.ui.tracker.AddEditTrackerViewModel
import com.nathan.cartracker.neon.ui.tracker.TrackerDetailScreen
import com.nathan.cartracker.neon.ui.tracker.TrackerDetailViewModel

data class NotificationDeepLink(
    val carId: String,
    val trackerId: String,
)

@Composable
fun CarTrackerNavHost(
    container: AppContainer,
    pendingDeepLink: NotificationDeepLink? = null,
    onConsumeDeepLink: () -> Unit = {},
) {
    val backStack = rememberNavBackStack(HomeRoute)

    fun popBack() {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    fun navigateToCarTracker(carId: String, trackerId: String) {
        container.carRepository.selectCar(carId)
        while (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
        backStack.add(TrackerDetailRoute(trackerId))
    }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        container.carRepository.awaitLoaded()
        val carExists = container.carRepository.state.value.cars.any { car ->
            car.id == link.carId && car.widgets.any { it.id == link.trackerId }
        }
        if (carExists) {
            navigateToCarTracker(link.carId, link.trackerId)
        }
        onConsumeDeepLink()
    }

    NavDisplay(
        backStack = backStack,
        onBack = { popBack() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<HomeRoute> {
                val homeVm: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(container.carRepository),
                )
                val backupVm: BackupViewModel = viewModel(
                    factory = BackupViewModel.factory(
                        container.carRepository,
                        container.liveSettingsRepository,
                    ),
                )
                val remindersVm: RemindersViewModel = viewModel(
                    factory = RemindersViewModel.factory(
                        carRepository = container.carRepository,
                        reminderSettingsRepository = container.reminderSettingsRepository,
                        reminderScheduler = container.reminderScheduler,
                        notificationManager = container.reminderNotificationManager,
                    ),
                )
                HomeScreen(
                    viewModel = homeVm,
                    backupViewModel = backupVm,
                    remindersViewModel = remindersVm,
                    onOpenTrackerDetail = { id -> backStack.add(TrackerDetailRoute(id)) },
                    onOpenCarTracker = ::navigateToCarTracker,
                    onOpenAddTracker = { backStack.add(AddEditTrackerRoute(null)) },
                    onOpenFuelLogs = { backStack.add(FuelLogsRoute) },
                    onOpenLiveGauges = { backStack.add(LiveRoute) },
                )
            }

            entry<TrackerDetailRoute> { route ->
                val vm: TrackerDetailViewModel = viewModel(
                    key = "detail-${route.trackerId}",
                    factory = TrackerDetailViewModel.factory(route.trackerId, container.carRepository),
                )
                TrackerDetailScreen(
                    viewModel = vm,
                    onNavigateBack = ::popBack,
                    onEditTracker = { id -> backStack.add(AddEditTrackerRoute(id)) },
                )
            }

            entry<AddEditTrackerRoute> { route ->
                val vm: AddEditTrackerViewModel = viewModel(
                    key = "edit-tracker-${route.trackerId ?: "new"}",
                    factory = AddEditTrackerViewModel.factory(route.trackerId, container.carRepository),
                )
                AddEditTrackerScreen(
                    viewModel = vm,
                    onNavigateBack = ::popBack,
                )
            }

            entry<FuelLogsRoute> {
                val vm: FuelLogsViewModel = viewModel(
                    factory = FuelLogsViewModel.factory(container.carRepository),
                )
                FuelLogsScreen(
                    viewModel = vm,
                    onNavigateBack = ::popBack,
                    onAddFuelLog = { backStack.add(AddEditFuelLogRoute(null)) },
                    onEditFuelLog = { id -> backStack.add(AddEditFuelLogRoute(id)) },
                )
            }

            entry<AddEditFuelLogRoute> { route ->
                val vm: AddEditFuelLogViewModel = viewModel(
                    key = "edit-fuel-${route.fuelLogId ?: "new"}",
                    factory = AddEditFuelLogViewModel.factory(route.fuelLogId, container.carRepository),
                )
                AddEditFuelLogScreen(
                    viewModel = vm,
                    onNavigateBack = ::popBack,
                )
            }

            entry<LiveRoute> {
                val vm: LiveViewModel = viewModel(
                    factory = LiveViewModel.factory(
                        container.liveSettingsRepository,
                        container.obdTransport,
                    ),
                )
                LiveScreen(
                    viewModel = vm,
                    onNavigateBack = ::popBack,
                    onOpenSettings = { backStack.add(LiveSettingsRoute) },
                )
            }

            entry<LiveSettingsRoute> {
                val vm: LiveSettingsViewModel = viewModel(
                    factory = LiveSettingsViewModel.factory(
                        container.liveSettingsRepository,
                        container.obdTransport,
                    ),
                )
                LiveSettingsScreen(
                    viewModel = vm,
                    onNavigateBack = ::popBack,
                )
            }
        },
    )
}
