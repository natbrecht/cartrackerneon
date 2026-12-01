package com.nathan.cartracker.neon.ui.live

import android.Manifest
import android.content.pm.ActivityInfo
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.formatting.formatCleanNumber
import com.nathan.cartracker.neon.domain.model.GaugeConfig
import com.nathan.cartracker.neon.domain.model.LiveLayout
import com.nathan.cartracker.neon.obd.BtDevice
import com.nathan.cartracker.neon.obd.DriveSimulator
import com.nathan.cartracker.neon.ui.common.ScreenOrientationEffect
import com.nathan.cartracker.neon.ui.common.SnackbarTone
import com.nathan.cartracker.neon.ui.common.StyledSnackbarHost
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveSettingsScreen(
    viewModel: LiveSettingsViewModel,
    onNavigateBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Editor is always laid out for portrait, even if the live page uses landscape.
    ScreenOrientationEffect(
        orientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
        restoreOnDispose = false,
    )

    val previewEngine = remember {
        LiveGaugeEngine(
            loadConfig = settings.load,
            rpmConfig = settings.rpm,
            relative = settings.relative,
            showLabels = true,
        )
    }
    LaunchedEffect(settings.load, settings.rpm, settings.relative) {
        previewEngine.loadConfig = settings.load
        previewEngine.rpmConfig = settings.rpm
        previewEngine.relative = settings.relative
    }

    val simulator = remember { DriveSimulator() }
    var simRunning by remember { mutableStateOf(true) }
    var simPhase by remember { mutableStateOf(simulator.phase) }
    var sliderLoad by remember { mutableDoubleStateOf(previewEngine.rawLoad) }
    var sliderRpm by remember { mutableDoubleStateOf(previewEngine.rawRpm) }
    var previewGlow by remember { mutableStateOf(previewEngine.glow) }
    val frameTick = remember { mutableLongStateOf(0L) }
    var resetCounter by remember { mutableIntStateOf(0) }

    var bondedDevicesSheet by remember { mutableStateOf<List<BtDevice>?>(null) }

    // 10 Hz preview drive simulator when running
    LaunchedEffect(simRunning) {
        if (!simRunning) return@LaunchedEffect
        while (isActive) {
            val sample = simulator.step(0.1)
            previewEngine.feed(sample.load, sample.rpm)
            sliderLoad = sample.load
            sliderRpm = sample.rpm
            simPhase = sample.phase
            delay(100L)
        }
    }

    // 60 FPS frame ticker for preview gauges
    LaunchedEffect(previewEngine) {
        var firstNanos = -1L
        var lastNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (firstNanos < 0L) {
                    firstNanos = frameNanos
                    lastNanos = frameNanos
                }
                val nowMs = (frameNanos - firstNanos) / 1_000_000L
                val dtSec = ((frameNanos - lastNanos) / 1e9).coerceIn(0.0, 0.1)
                lastNanos = frameNanos
                if (previewEngine.tick(nowMs, dtSec)) {
                    previewGlow = previewEngine.glow
                }
                frameTick.longValue = frameNanos
            }
        }
    }

    fun openDeviceSheet() {
        viewModel.loadBondedDevicesSorted().fold(
            onSuccess = { devices -> bondedDevicesSheet = devices },
            onFailure = { error ->
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(error.message ?: "Bluetooth unavailable")
                }
            },
        )
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            openDeviceSheet()
        } else {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Bluetooth permission denied")
            }
        }
    }

    fun pickAdapter() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !viewModel.hasBluetoothPermission()) {
            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            openDeviceSheet()
        }
    }

    Scaffold(
        containerColor = AppColors.Background,
        snackbarHost = { StyledSnackbarHost(hostState = snackbarHostState, tone = SnackbarTone.NEUTRAL) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Live settings",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    navigationIconContentColor = AppColors.Gold,
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            // Live Gauge Preview Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(276.dp)
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(AppColors.Background)
                    .border(1.dp, AppColors.BorderLight, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                LiveLayoutView(
                    layout = settings.layout,
                    engine = previewEngine,
                    glow = previewGlow,
                    frameTick = frameTick,
                )
            }

            // Simulator Playback & Manual Test Sliders
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = { simRunning = !simRunning },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = AppColors.SurfaceElevated,
                        contentColor = AppColors.Gold,
                    ),
                ) {
                    Icon(
                        imageVector = if (simRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (simRunning) "Pause simulator" else "Play simulated drive",
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (simRunning) "Simulator · $simPhase" else "Simulator paused · drag to test",
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                    PreviewSliderRow(
                        label = "Load",
                        value = sliderLoad.toFloat(),
                        valueRange = 0f..100f,
                        readout = "${sliderLoad.roundToInt()} %",
                        onValueChange = { v ->
                            simRunning = false
                            sliderLoad = v.toDouble()
                            previewEngine.feed(sliderLoad, sliderRpm)
                        },
                    )
                    PreviewSliderRow(
                        label = "RPM",
                        value = sliderRpm.toFloat(),
                        valueRange = 700f..4500f,
                        readout = "${(sliderRpm / 10.0).roundToInt() * 10}",
                        onValueChange = { v ->
                            simRunning = false
                            sliderRpm = v.toDouble()
                            previewEngine.feed(sliderLoad, sliderRpm)
                        },
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            // Scrollable Settings Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 40.dp),
            ) {
                SettingsSectionHeader("Layout")
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (layout in LiveLayout.entries) {
                        val selected = settings.layout == layout
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectLayout(layout) },
                            label = {
                                Text(
                                    text = "${layout.letter} · ${layout.title}",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = AppColors.Surface,
                                labelColor = AppColors.TextPrimary,
                                selectedContainerColor = AppColors.Gold,
                                selectedLabelColor = AppColors.TextOnGold,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = AppColors.BorderLight,
                                selectedBorderColor = AppColors.Gold,
                            ),
                        )
                    }
                }
                Text(
                    text = settings.layout.description +
                        if (settings.layout.landscape) " The live page turns to landscape." else "",
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp),
                )

                Spacer(modifier = Modifier.height(8.dp))
                SettingsSwitchRow(
                    title = "Show values relative to target",
                    subtitle = "e.g. \"+150 rpm\" instead of \"2150 rpm\"",
                    checked = settings.relative,
                    onCheckedChange = viewModel::setRelative,
                )

                SettingsSectionHeader("Load gauge (%)")
                key("load-$resetCounter") {
                    ZoneEditor(
                        config = settings.load,
                        onValidChange = viewModel::updateLoadConfig,
                    )
                }

                SettingsSectionHeader("RPM gauge")
                key("rpm-$resetCounter") {
                    ZoneEditor(
                        config = settings.rpm,
                        onValidChange = viewModel::updateRpmConfig,
                    )
                }

                TextButton(
                    onClick = {
                        resetCounter++
                        viewModel.resetZonesToDefaults()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = AppColors.Gold,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset zones to defaults", color = AppColors.Gold, fontWeight = FontWeight.SemiBold)
                }

                SettingsSectionHeader("Data source")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = ::pickAdapter)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cable,
                        contentDescription = null,
                        tint = AppColors.Gold,
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.deviceName ?: "Choose OBD adapter",
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.TextPrimary,
                        )
                        Text(
                            text = settings.deviceAddress ?: "Vgate iCar 2 or any ELM327 Bluetooth adapter",
                            color = AppColors.TextTertiary,
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = AppColors.TextSecondary,
                    )
                }

                SettingsSwitchRow(
                    title = "Demo mode",
                    subtitle = "Feed the live page from the simulator instead of the adapter",
                    checked = settings.simulate,
                    onCheckedChange = viewModel::setSimulate,
                )
            }
        }
    }

    bondedDevicesSheet?.let { devices ->
        PairedDevicesBottomSheet(
            devices = devices,
            selectedAddress = settings.deviceAddress,
            onDismiss = { bondedDevicesSheet = null },
            onSelect = { device ->
                bondedDevicesSheet = null
                viewModel.selectAdapter(device)
            },
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.ExtraBold,
            color = AppColors.Gold,
        ),
        modifier = Modifier.padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary,
            )
            Text(
                text = subtitle,
                color = AppColors.TextTertiary,
                fontSize = 12.sp,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AppColors.TextOnGold,
                checkedTrackColor = AppColors.Gold,
                uncheckedThumbColor = AppColors.TextSecondary,
                uncheckedTrackColor = AppColors.SurfaceElevated,
                uncheckedBorderColor = AppColors.BorderLight,
            ),
        )
    }
}

@Composable
private fun PreviewSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    readout: String,
    onValueChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = AppColors.TextTertiary,
            fontSize = 12.sp,
            modifier = Modifier.width(38.dp),
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .weight(1f)
                .height(30.dp),
            colors = SliderDefaults.colors(
                thumbColor = AppColors.Gold,
                activeTrackColor = AppColors.Gold,
                inactiveTrackColor = AppColors.BorderLight,
            ),
        )
        Text(
            text = readout,
            textAlign = TextAlign.End,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
            modifier = Modifier.width(52.dp),
        )
    }
}

@Composable
private fun ZoneEditor(
    config: GaugeConfig,
    onValidChange: (GaugeConfig) -> Unit,
) {
    var minText by remember { mutableStateOf(formatCleanNumber(config.min)) }
    var maxText by remember { mutableStateOf(formatCleanNumber(config.max)) }
    var greenLowText by remember { mutableStateOf(formatCleanNumber(config.greenLow)) }
    var greenHighText by remember { mutableStateOf(formatCleanNumber(config.greenHigh)) }
    var yellowLowText by remember { mutableStateOf(formatCleanNumber(config.yellowLow)) }
    var yellowHighText by remember { mutableStateOf(formatCleanNumber(config.yellowHigh)) }
    var invalid by remember { mutableStateOf(false) }

    fun validateAndEmit(
        mn: String = minText,
        mx: String = maxText,
        gl: String = greenLowText,
        gh: String = greenHighText,
        yl: String = yellowLowText,
        yh: String = yellowHighText,
    ) {
        fun parse(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
        val pMin = parse(mn)
        val pMax = parse(mx)
        val pGl = parse(gl)
        val pGh = parse(gh)
        val pYl = parse(yl)
        val pYh = parse(yh)
        val candidate = if (pMin != null && pMax != null && pGl != null && pGh != null && pYl != null && pYh != null) {
            config.copy(
                min = pMin,
                max = pMax,
                yellowLow = pYl,
                greenLow = pGl,
                greenHigh = pGh,
                yellowHigh = pYh,
            )
        } else {
            null
        }
        val ok = candidate != null && candidate.isValid
        invalid = !ok
        if (ok) onValidChange(candidate)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ZoneFieldRow(
            leftLabel = "Scale from",
            leftValue = minText,
            leftColor = AppColors.TextSecondary,
            onLeftChange = { minText = it; validateAndEmit(mn = it) },
            rightLabel = "Scale to",
            rightValue = maxText,
            rightColor = AppColors.TextSecondary,
            onRightChange = { maxText = it; validateAndEmit(mx = it) },
        )
        ZoneFieldRow(
            leftLabel = "Green from",
            leftValue = greenLowText,
            leftColor = AppColors.Green,
            onLeftChange = { greenLowText = it; validateAndEmit(gl = it) },
            rightLabel = "Green to",
            rightValue = greenHighText,
            rightColor = AppColors.Green,
            onRightChange = { greenHighText = it; validateAndEmit(gh = it) },
        )
        ZoneFieldRow(
            leftLabel = "Yellow from",
            leftValue = yellowLowText,
            leftColor = AppColors.Yellow,
            onLeftChange = { yellowLowText = it; validateAndEmit(yl = it) },
            rightLabel = "Yellow to",
            rightValue = yellowHighText,
            rightColor = AppColors.Yellow,
            onRightChange = { yellowHighText = it; validateAndEmit(yh = it) },
        )
        if (invalid) {
            Text(
                text = "Needs: scale from ≤ yellow from ≤ green from < green to ≤ yellow to ≤ scale to",
                color = AppColors.Yellow,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun ZoneFieldRow(
    leftLabel: String,
    leftValue: String,
    leftColor: Color,
    onLeftChange: (String) -> Unit,
    rightLabel: String,
    rightValue: String,
    rightColor: Color,
    onRightChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ZoneNumberField(
            label = leftLabel,
            value = leftValue,
            labelColor = leftColor,
            onValueChange = onLeftChange,
            modifier = Modifier.weight(1f),
        )
        ZoneNumberField(
            label = rightLabel,
            value = rightValue,
            labelColor = rightColor,
            onValueChange = onRightChange,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ZoneNumberField(
    label: String,
    value: String,
    labelColor: Color,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        label = { Text(label, color = labelColor, fontSize = 12.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = AppColors.Surface,
            unfocusedContainerColor = AppColors.Surface,
            focusedBorderColor = AppColors.Gold,
            unfocusedBorderColor = AppColors.BorderLight,
            cursorColor = AppColors.Gold,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PairedDevicesBottomSheet(
    devices: List<BtDevice>,
    selectedAddress: String?,
    onDismiss: () -> Unit,
    onSelect: (BtDevice) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                text = "Paired devices",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AppColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Pair the adapter in Android Bluetooth settings first (PIN is usually 1234).",
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (devices.isEmpty()) {
                Text(
                    text = "No paired devices.",
                    color = AppColors.TextTertiary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(devices, key = { it.address }) { device ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(device) }
                                .padding(horizontal = 4.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (device.looksLikeObd) Icons.Rounded.Cable else Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                tint = if (device.looksLikeObd) AppColors.Gold else AppColors.TextTertiary,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = device.name,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AppColors.TextPrimary,
                                )
                                Text(
                                    text = device.address,
                                    color = AppColors.TextTertiary,
                                    fontSize = 12.sp,
                                )
                            }
                            if (device.address == selectedAddress) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = AppColors.Gold,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
