package com.nathan.cartracker.neon.ui.backup

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.data.repository.LiveSettingsRepository
import com.nathan.cartracker.neon.domain.backup.BackupJsonCodec
import com.nathan.cartracker.neon.domain.backup.BackupParseException
import com.nathan.cartracker.neon.domain.model.AppBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDateTime

data class BackupFeedback(
    val message: String,
    val isError: Boolean,
)

class BackupViewModel(
    private val carRepository: CarRepository,
    private val liveSettingsRepository: LiveSettingsRepository,
) : ViewModel() {

    private val _pendingRestore = MutableStateFlow<AppBackup?>(null)
    val pendingRestore: StateFlow<AppBackup?> = _pendingRestore.asStateFlow()

    private val _feedback = MutableSharedFlow<BackupFeedback>(extraBufferCapacity = 4)
    val feedback: SharedFlow<BackupFeedback> = _feedback.asSharedFlow()

    private var pendingExportJson: String? = null

    fun prepareExportPayload(): Pair<String, String> {
        val backup = captureSnapshot()
        val json = BackupJsonCodec.encodeBackupPretty(backup)
        pendingExportJson = json
        return AppBackup.defaultFilename(backup.exportedAt) to json
    }

    fun capturePrettyJson(): String =
        BackupJsonCodec.encodeBackupPretty(captureSnapshot())

    private fun captureSnapshot(): AppBackup {
        val carState = carRepository.state.value
        val liveState = liveSettingsRepository.state.value
        return AppBackup(
            version = AppBackup.CURRENT_VERSION,
            exportedAt = LocalDateTime.now(),
            cars = carState.cars,
            activeCarId = carState.activeCarId,
            liveSettings = liveState.settings,
        )
    }

    fun writePendingExport(contentResolver: ContentResolver, uri: Uri?) {
        val content = pendingExportJson
        pendingExportJson = null
        if (uri == null || content == null) return

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = try {
                        contentResolver.openOutputStream(uri, "wt")
                    } catch (_: Exception) {
                        contentResolver.openOutputStream(uri)
                    } ?: throw IOException("Could not open file for writing")
                    stream.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
            }
            result.fold(
                onSuccess = { emitFeedback("Backup exported to JSON file", isError = false) },
                onFailure = { e -> emitFeedback(e.message ?: "Could not export backup file.", isError = true) },
            )
        }
    }

    fun readAndStageImport(contentResolver: ContentResolver, uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = contentResolver.openInputStream(uri)
                        ?: throw IOException("Could not open selected file")
                    stream.use { input ->
                        val buffer = ByteArray(8192)
                        val out = ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > MAX_BACKUP_BYTES) {
                                throw IOException("Selected file is too large to be a backup JSON")
                            }
                            out.write(buffer, 0, n)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                }
            }
            readResult.fold(
                onSuccess = { raw -> stageRawJsonForRestore(raw) },
                onFailure = { e -> emitFeedback(e.message ?: "Could not read backup file.", isError = true) },
            )
        }
    }

    fun stageRawJsonForRestore(raw: String) {
        try {
            val backup = BackupJsonCodec.decodeBackup(raw)
            _pendingRestore.value = backup
        } catch (e: BackupParseException) {
            emitFeedback(e.message ?: "Invalid backup JSON.", isError = true)
        }
    }

    fun dismissPendingRestore() {
        _pendingRestore.value = null
    }

    fun confirmRestore() {
        val backup = _pendingRestore.value ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            if (backup.cars != null) {
                carRepository.replaceAll(cars = backup.cars, activeCarId = backup.activeCarId)
            }
            if (backup.liveSettings != null) {
                liveSettingsRepository.update(backup.liveSettings)
            }
            emitFeedback("Restored ${backup.describe()}", isError = false)
        }
    }

    fun notifyClipboardCopied() {
        emitFeedback("Backup JSON copied to clipboard", isError = false)
    }

    fun emitError(message: String) {
        emitFeedback(message, isError = true)
    }

    private fun emitFeedback(message: String, isError: Boolean) {
        _feedback.tryEmit(BackupFeedback(message = message, isError = isError))
    }

    companion object {
        private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024

        fun factory(
            carRepository: CarRepository,
            liveSettingsRepository: LiveSettingsRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                BackupViewModel(carRepository, liveSettingsRepository) as T
        }
    }
}
