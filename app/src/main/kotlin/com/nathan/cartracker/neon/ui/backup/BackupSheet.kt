package com.nathan.cartracker.neon.ui.backup

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.ui.common.ConfirmAlertDialog
import com.nathan.cartracker.neon.ui.common.copyTextToClipboard
import com.nathan.cartracker.neon.ui.common.readTextFromClipboard
import com.nathan.cartracker.neon.ui.theme.AppColors

/**
 * Hosts the Backup & Restore bottom sheet, Storage Access Framework file pickers,
 * paste-JSON dialog, and restore confirmation dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupModalHost(
    isSheetOpen: Boolean,
    onDismissSheet: () -> Unit,
    viewModel: BackupViewModel,
    onFeedback: (BackupFeedback) -> Unit,
) {
    val context = LocalContext.current
    val pendingRestore by viewModel.pendingRestore.collectAsState()
    var showPasteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { feedback ->
            onFeedback(feedback)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        viewModel.writePendingExport(context.contentResolver, uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        viewModel.readAndStageImport(context.contentResolver, uri)
    }

    if (isSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissSheet,
            sheetState = sheetState,
            containerColor = AppColors.Surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 14.dp, bottom = 6.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.16f)),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 24.dp),
            ) {
                Text(
                    text = "Backup & Restore",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                    ),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Includes all vehicles, trackers, fuel logs, and live gauge settings.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                )
                Spacer(modifier = Modifier.height(20.dp))

                BackupSectionLabel("EXPORT")
                Spacer(modifier = Modifier.height(8.dp))
                BackupActionTile(
                    icon = Icons.Rounded.SaveAlt,
                    title = "Export to JSON file",
                    subtitle = "Save a .json backup file to device storage",
                    onClick = {
                        onDismissSheet()
                        val (filename, _) = viewModel.prepareExportPayload()
                        try {
                            exportLauncher.launch(filename)
                        } catch (_: ActivityNotFoundException) {
                            viewModel.emitError("No file manager available to save files")
                        }
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                BackupActionTile(
                    icon = Icons.Rounded.ContentCopy,
                    title = "Copy JSON to clipboard",
                    subtitle = "Copy full backup JSON right away",
                    onClick = {
                        onDismissSheet()
                        val json = viewModel.capturePrettyJson()
                        copyTextToClipboard(context, "Car Tracker Backup JSON", json)
                        viewModel.notifyClipboardCopied()
                    },
                )

                Spacer(modifier = Modifier.height(18.dp))
                BackupSectionLabel("RESTORE")
                Spacer(modifier = Modifier.height(8.dp))
                BackupActionTile(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Import from JSON file",
                    subtitle = "Pick a previously exported .json file",
                    onClick = {
                        onDismissSheet()
                        try {
                            importLauncher.launch(arrayOf("*/*"))
                        } catch (_: ActivityNotFoundException) {
                            viewModel.emitError("No file picker available to open files")
                        }
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                BackupActionTile(
                    icon = Icons.Rounded.ContentPaste,
                    title = "Paste JSON",
                    subtitle = "Restore directly from pasted JSON text",
                    onClick = {
                        onDismissSheet()
                        showPasteDialog = true
                    },
                )
            }
        }
    }

    if (showPasteDialog) {
        PasteJsonDialog(
            onDismiss = { showPasteDialog = false },
            onImport = { raw ->
                showPasteDialog = false
                viewModel.stageRawJsonForRestore(raw)
            },
        )
    }

    pendingRestore?.let { backup ->
        ConfirmAlertDialog(
            title = "Restore Backup?",
            message = "This will replace your current data with:\n\n${backup.describe()}",
            confirmText = "Restore",
            onDismiss = viewModel::dismissPendingRestore,
            onConfirm = viewModel::confirmRestore,
        )
    }
}

@Composable
private fun BackupSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            letterSpacing = 1.4.sp,
            fontWeight = FontWeight.Bold,
            color = AppColors.Gold,
        ),
    )
}

@Composable
private fun BackupActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AppColors.SurfaceElevated)
            .border(1.dp, AppColors.BorderLight, RoundedCornerShape(18.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(AppColors.Gold.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AppColors.Gold,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = AppColors.TextPrimary,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = AppColors.TextSecondary,
                ),
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = AppColors.TextTertiary,
        )
    }
}

@Composable
private fun PasteJsonDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = {
            Text(
                text = "Paste Backup JSON",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    placeholder = {
                        Text(
                            text = """{"version": 1, "cars": [...], "liveSettings": {...}}""",
                            color = AppColors.TextSecondary.copy(alpha = 0.5f),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    },
                    textStyle = TextStyle(
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = AppColors.TextPrimary,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AppColors.Surface,
                        unfocusedContainerColor = AppColors.Surface,
                        focusedBorderColor = AppColors.Gold,
                        unfocusedBorderColor = AppColors.BorderLight,
                        cursorColor = AppColors.Gold,
                    ),
                )
                TextButton(
                    onClick = {
                        val pasted = readTextFromClipboard(context)
                        if (pasted != null) text = pasted
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = AppColors.Gold,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Paste from clipboard", color = AppColors.Gold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.Gold)
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(text) }) {
                Text("Import", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
        },
    )
}
