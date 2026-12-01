package com.nathan.cartracker.neon.domain.backup

import com.nathan.cartracker.neon.domain.model.AppBackup
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.domain.model.CardHeight
import com.nathan.cartracker.neon.domain.model.CardWidth
import com.nathan.cartracker.neon.domain.model.EventLog
import com.nathan.cartracker.neon.domain.model.FuelLog
import com.nathan.cartracker.neon.domain.model.GaugeConfig
import com.nathan.cartracker.neon.domain.model.LiveLayout
import com.nathan.cartracker.neon.domain.model.LiveSettings
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

class BackupParseException(message: String) : IllegalArgumentException(message)

/**
 * Strict, schema-compatible JSON encoder/decoder for Car Tracker backups and
 * local persistence. Fully interoperable with JSON exports produced by the
 * Flutter `golftracker` app, including legacy `widgetSize` fields, unsigned
 * 32-bit ARGB `colorValue` values, and all Dart ISO-8601 date formats.
 */
object BackupJsonCodec {

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    private val compactJson = Json

    private val isoMillisFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")

    // --- Public API: Full AppBackup ---

    fun encodeBackupPretty(backup: AppBackup): String =
        prettyJson.encodeToString(JsonElement.serializer(), backupToJson(backup))

    fun decodeBackup(raw: String, nowProvider: () -> LocalDateTime = { LocalDateTime.now() }): AppBackup {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            throw BackupParseException("JSON input is empty.")
        }

        val root = try {
            compactJson.parseToJsonElement(trimmed)
        } catch (e: SerializationException) {
            throw BackupParseException("Invalid JSON syntax: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw BackupParseException("Invalid JSON syntax: ${e.message}")
        }

        if (root !is JsonObject) {
            throw BackupParseException("Backup JSON must be an object at the top level.")
        }

        val hasCars = root.containsKey("cars")
        val hasLive = root.containsKey("liveSettings")
        if (!hasCars && !hasLive) {
            throw BackupParseException("JSON does not contain Car Tracker backup data.")
        }

        val version = parseVersion(root["version"])
        val exportedAt = parseOptionalDateTime(root["exportedAt"]) ?: nowProvider()

        var cars: List<Car>? = null
        var activeCarId: String? = null
        if (hasCars) {
            val carsRaw = root["cars"]
            if (carsRaw !is JsonArray) {
                throw BackupParseException("\"cars\" must be a JSON array.")
            }
            cars = carsRaw.map { item ->
                if (item !is JsonObject) {
                    throw BackupParseException("Each vehicle entry must be an object.")
                }
                try {
                    carFromJson(item)
                } catch (e: BackupParseException) {
                    throw e
                } catch (e: Exception) {
                    throw BackupParseException("Could not read vehicle data: ${e.message}")
                }
            }

            val activeRaw = root["activeCarId"]
            if (activeRaw != null && activeRaw !is JsonNull) {
                if (activeRaw !is JsonPrimitive || !activeRaw.isString) {
                    throw BackupParseException("\"activeCarId\" must be a string.")
                }
                activeCarId = activeRaw.content
            }
        }

        var liveSettings: LiveSettings? = null
        if (hasLive) {
            val liveRaw = root["liveSettings"]
            if (liveRaw !is JsonObject) {
                throw BackupParseException("\"liveSettings\" must be a JSON object.")
            }
            liveSettings = try {
                liveSettingsFromJson(liveRaw)
            } catch (e: BackupParseException) {
                throw e
            } catch (e: Exception) {
                throw BackupParseException("Could not read live gauge settings: ${e.message}")
            }
        }

        return AppBackup(
            version = version,
            exportedAt = exportedAt,
            cars = cars,
            activeCarId = activeCarId,
            liveSettings = liveSettings,
        )
    }

    // --- Public API: Internal Persistence Helpers ---

    fun encodeCars(cars: List<Car>): String =
        compactJson.encodeToString(
            JsonElement.serializer(),
            buildJsonArray { cars.forEach { add(carToJson(it)) } },
        )

    fun decodeCars(raw: String): List<Car> {
        val element = compactJson.parseToJsonElement(raw)
        if (element !is JsonArray) {
            throw BackupParseException("Stored cars data must be a JSON array.")
        }
        return element.map { item ->
            if (item !is JsonObject) throw BackupParseException("Each vehicle entry must be an object.")
            carFromJson(item)
        }
    }

    fun encodeLiveSettings(settings: LiveSettings): String =
        compactJson.encodeToString(JsonElement.serializer(), liveSettingsToJson(settings))

    fun decodeLiveSettings(raw: String): LiveSettings {
        val element = compactJson.parseToJsonElement(raw)
        if (element !is JsonObject) {
            throw BackupParseException("Stored live settings must be a JSON object.")
        }
        return liveSettingsFromJson(element)
    }

    // --- Encoders ---

    private fun backupToJson(backup: AppBackup): JsonObject = buildJsonObject {
        put("version", backup.version)
        put("exportedAt", formatIsoDateTime(backup.exportedAt))
        if (backup.cars != null) {
            putNullableString("activeCarId", backup.activeCarId)
            put(
                "cars",
                buildJsonArray { backup.cars.forEach { add(carToJson(it)) } },
            )
        }
        if (backup.liveSettings != null) {
            put("liveSettings", liveSettingsToJson(backup.liveSettings))
        }
    }

    private fun carToJson(car: Car): JsonObject = buildJsonObject {
        put("id", car.id)
        put("name", car.name)
        put("currentMileage", car.currentMileage)
        put("widgets", buildJsonArray { car.widgets.forEach { add(trackerToJson(it)) } })
        put("fuelLogs", buildJsonArray { car.fuelLogs.forEach { add(fuelLogToJson(it)) } })
    }

    private fun trackerToJson(tracker: TrackerWidget): JsonObject = buildJsonObject {
        put("id", tracker.id)
        put("name", tracker.name)
        put("lastDoneDate", formatIsoDateTime(tracker.lastDoneDate))
        put("lastDoneMileage", tracker.lastDoneMileage)
        put("isMileageBased", tracker.isMileageBased)
        put("isTimeBased", tracker.isTimeBased)
        put("mileageInterval", tracker.mileageInterval)
        put("timeIntervalDays", tracker.timeIntervalDays)
        put("colorValue", tracker.colorValue)
        put("widthType", tracker.widthType.wireValue)
        put("heightType", tracker.heightType.wireValue)
        put("type", tracker.type.wireValue)
        putNullableDouble("currentValue", tracker.currentValue)
        putNullableDouble("maxValue", tracker.maxValue)
        putNullableString("unit", tracker.unit)
        putNullableInt("reminderDays", tracker.reminderDays)
        if (tracker.eventLogs == null) {
            put("eventLogs", JsonNull)
        } else {
            put("eventLogs", buildJsonArray { tracker.eventLogs.forEach { add(eventLogToJson(it)) } })
        }
    }

    private fun eventLogToJson(log: EventLog): JsonObject = buildJsonObject {
        put("id", log.id)
        put("date", formatIsoDateTime(log.date))
        put("mileage", log.mileage)
        put("severity", log.severity)
        put("notes", log.notes)
    }

    private fun fuelLogToJson(log: FuelLog): JsonObject = buildJsonObject {
        put("id", log.id)
        put("date", formatIsoDateTime(log.date))
        put("mileage", log.mileage)
        put("liters", log.liters)
        put("pricePerLiter", log.pricePerLiter)
        put("isFullTank", log.isFullTank)
    }

    private fun liveSettingsToJson(settings: LiveSettings): JsonObject = buildJsonObject {
        put("layout", settings.layout.wireName)
        put("relative", settings.relative)
        put("simulate", settings.simulate)
        putNullableString("deviceAddress", settings.deviceAddress)
        putNullableString("deviceName", settings.deviceName)
        put("load", gaugeConfigToJson(settings.load))
        put("rpm", gaugeConfigToJson(settings.rpm))
    }

    private fun gaugeConfigToJson(config: GaugeConfig): JsonObject = buildJsonObject {
        put("min", config.min)
        put("max", config.max)
        put("yellowLow", config.yellowLow)
        put("greenLow", config.greenLow)
        put("greenHigh", config.greenHigh)
        put("yellowHigh", config.yellowHigh)
    }

    // --- Decoders ---

    private fun carFromJson(obj: JsonObject): Car {
        val id = requireString(obj, "id")
        val name = requireString(obj, "name")
        val currentMileage = requireInt(obj, "currentMileage")

        val widgets = when (val raw = obj["widgets"]) {
            null, is JsonNull -> emptyList()
            is JsonArray -> raw.map { entry ->
                if (entry !is JsonObject) {
                    throw BackupParseException("Each tracker widget must be a JSON object.")
                }
                trackerFromJson(entry)
            }
            else -> throw BackupParseException("\"widgets\" must be a JSON array.")
        }

        val fuelLogs = when (val raw = obj["fuelLogs"]) {
            null, is JsonNull -> emptyList()
            is JsonArray -> raw.map { entry ->
                if (entry !is JsonObject) {
                    throw BackupParseException("Each fuel log must be a JSON object.")
                }
                fuelLogFromJson(entry)
            }
            else -> throw BackupParseException("\"fuelLogs\" must be a JSON array.")
        }

        return Car(
            id = id,
            name = name,
            currentMileage = currentMileage,
            widgets = widgets,
            fuelLogs = fuelLogs,
        )
    }

    private fun trackerFromJson(obj: JsonObject): TrackerWidget {
        var widthType = CardWidth.HALF
        var heightType = CardHeight.FULL

        if (obj.containsKey("widgetSize") && obj["widgetSize"] !is JsonNull) {
            when (requireString(obj, "widgetSize")) {
                "small" -> {
                    widthType = CardWidth.HALF
                    heightType = CardHeight.SMALLEST
                }
                "medium" -> {
                    widthType = CardWidth.HALF
                    heightType = CardHeight.FULL
                }
                "large" -> {
                    widthType = CardWidth.FULL
                    heightType = CardHeight.FULL
                }
            }
        } else {
            widthType = CardWidth.fromWire(optionalString(obj, "widthType"))
            heightType = CardHeight.fromWire(optionalString(obj, "heightType"))
        }

        val eventLogs = when (val raw = obj["eventLogs"]) {
            null, is JsonNull -> null
            is JsonArray -> raw.map { entry ->
                if (entry !is JsonObject) {
                    throw BackupParseException("Each event log must be a JSON object.")
                }
                eventLogFromJson(entry)
            }
            else -> throw BackupParseException("\"eventLogs\" must be a JSON array.")
        }

        return TrackerWidget(
            id = requireString(obj, "id"),
            name = requireString(obj, "name"),
            lastDoneDate = requireDateTime(obj, "lastDoneDate"),
            lastDoneMileage = requireInt(obj, "lastDoneMileage"),
            isMileageBased = optionalBoolean(obj, "isMileageBased") ?: true,
            isTimeBased = optionalBoolean(obj, "isTimeBased") ?: false,
            mileageInterval = optionalInt(obj, "mileageInterval") ?: 10_000,
            timeIntervalDays = optionalInt(obj, "timeIntervalDays") ?: 365,
            colorValue = optionalLong(obj, "colorValue") ?: TrackerWidget.DEFAULT_COLOR_VALUE,
            widthType = widthType,
            heightType = heightType,
            type = TrackerType.fromWire(optionalString(obj, "type")),
            currentValue = optionalDouble(obj, "currentValue"),
            maxValue = optionalDouble(obj, "maxValue"),
            unit = optionalString(obj, "unit"),
            reminderDays = optionalInt(obj, "reminderDays"),
            eventLogs = eventLogs,
        )
    }

    private fun eventLogFromJson(obj: JsonObject): EventLog = EventLog(
        id = requireString(obj, "id"),
        date = requireDateTime(obj, "date"),
        mileage = requireInt(obj, "mileage"),
        severity = requireDouble(obj, "severity"),
        notes = optionalString(obj, "notes") ?: "",
    )

    private fun fuelLogFromJson(obj: JsonObject): FuelLog = FuelLog(
        id = requireString(obj, "id"),
        date = requireDateTime(obj, "date"),
        mileage = requireInt(obj, "mileage"),
        liters = requireDouble(obj, "liters"),
        pricePerLiter = requireDouble(obj, "pricePerLiter"),
        isFullTank = optionalBoolean(obj, "isFullTank") ?: true,
    )

    private fun liveSettingsFromJson(obj: JsonObject): LiveSettings = LiveSettings(
        layout = LiveLayout.fromWire(optionalString(obj, "layout")),
        relative = optionalBoolean(obj, "relative") ?: false,
        simulate = optionalBoolean(obj, "simulate") ?: false,
        deviceAddress = optionalString(obj, "deviceAddress"),
        deviceName = optionalString(obj, "deviceName"),
        load = gaugeConfigFromJson(obj["load"], GaugeConfig.DefaultLoad),
        rpm = gaugeConfigFromJson(obj["rpm"], GaugeConfig.DefaultRpm),
    )

    /**
     * Reads saved zones onto [base] (which supplies label/unit/step); falls back
     * to [base] if anything is missing or violates zone ordering.
     */
    private fun gaugeConfigFromJson(element: JsonElement?, base: GaugeConfig): GaugeConfig {
        if (element !is JsonObject) return base
        fun num(key: String): Double? {
            val raw = element[key]
            if (raw !is JsonPrimitive || raw.isString) return null
            return raw.doubleOrNull?.takeIf { it.isFinite() }
        }
        val candidate = base.copy(
            min = num("min") ?: base.min,
            max = num("max") ?: base.max,
            yellowLow = num("yellowLow") ?: base.yellowLow,
            greenLow = num("greenLow") ?: base.greenLow,
            greenHigh = num("greenHigh") ?: base.greenHigh,
            yellowHigh = num("yellowHigh") ?: base.yellowHigh,
        )
        return if (candidate.isValid) candidate else base
    }

    // --- Date/Time Helpers ---

    fun formatIsoDateTime(dateTime: LocalDateTime): String =
        dateTime.format(isoMillisFormatter)

    fun parseIsoDateTime(raw: String): LocalDateTime {
        val normalized = raw.trim().replace(' ', 'T')
        try {
            return OffsetDateTime.parse(normalized)
                .atZoneSameInstant(ZoneId.systemDefault())
                .toLocalDateTime()
        } catch (_: DateTimeParseException) {
            // Fall through to local date-time
        }
        try {
            return LocalDateTime.parse(normalized)
        } catch (_: DateTimeParseException) {
            // Fall through to local date
        }
        try {
            return LocalDate.parse(normalized).atStartOfDay()
        } catch (e: DateTimeParseException) {
            throw BackupParseException("Invalid ISO-8601 date \"$raw\": ${e.message}")
        }
    }

    private fun parseOptionalDateTime(element: JsonElement?): LocalDateTime? {
        if (element !is JsonPrimitive || !element.isString) return null
        return try {
            parseIsoDateTime(element.content)
        } catch (_: BackupParseException) {
            null
        }
    }

    // --- Primitive Validation Helpers ---

    private fun parseVersion(element: JsonElement?): Int {
        if (element == null || element is JsonNull) return AppBackup.CURRENT_VERSION
        if (element is JsonPrimitive && !element.isString) {
            val v = element.longOrNull
            if (v != null && v >= 1L && v <= Int.MAX_VALUE) {
                return v.toInt()
            }
        }
        throw BackupParseException("Unsupported backup version.")
    }

    private fun requireString(obj: JsonObject, key: String): String {
        val raw = obj[key]
        if (raw is JsonPrimitive && raw.isString) return raw.content
        throw BackupParseException("Field \"$key\" must be a string.")
    }

    private fun optionalString(obj: JsonObject, key: String): String? {
        val raw = obj[key]
        if (raw == null || raw is JsonNull) return null
        if (raw is JsonPrimitive && raw.isString) return raw.content
        throw BackupParseException("Field \"$key\" must be a string.")
    }

    private fun requireInt(obj: JsonObject, key: String): Int {
        val raw = obj[key]
        if (raw is JsonPrimitive && !raw.isString) {
            val l = raw.longOrNull
            if (l != null && l in Int.MIN_VALUE..Int.MAX_VALUE) return l.toInt()
        }
        throw BackupParseException("Field \"$key\" must be an integer.")
    }

    private fun optionalInt(obj: JsonObject, key: String): Int? {
        val raw = obj[key]
        if (raw == null || raw is JsonNull) return null
        if (raw is JsonPrimitive && !raw.isString) {
            val l = raw.longOrNull
            if (l != null && l in Int.MIN_VALUE..Int.MAX_VALUE) return l.toInt()
        }
        throw BackupParseException("Field \"$key\" must be an integer.")
    }

    private fun optionalLong(obj: JsonObject, key: String): Long? {
        val raw = obj[key]
        if (raw == null || raw is JsonNull) return null
        if (raw is JsonPrimitive && !raw.isString) {
            val l = raw.longOrNull
            if (l != null) return l
        }
        throw BackupParseException("Field \"$key\" must be an integer.")
    }

    private fun requireDouble(obj: JsonObject, key: String): Double {
        val raw = obj[key]
        if (raw is JsonPrimitive && !raw.isString) {
            val d = raw.doubleOrNull
            if (d != null && d.isFinite()) return d
        }
        throw BackupParseException("Field \"$key\" must be a number.")
    }

    private fun optionalDouble(obj: JsonObject, key: String): Double? {
        val raw = obj[key]
        if (raw == null || raw is JsonNull) return null
        if (raw is JsonPrimitive && !raw.isString) {
            val d = raw.doubleOrNull
            if (d != null && d.isFinite()) return d
        }
        throw BackupParseException("Field \"$key\" must be a number.")
    }

    private fun optionalBoolean(obj: JsonObject, key: String): Boolean? {
        val raw = obj[key]
        if (raw == null || raw is JsonNull) return null
        if (raw is JsonPrimitive && !raw.isString) {
            val b = raw.booleanOrNull
            if (b != null) return b
        }
        throw BackupParseException("Field \"$key\" must be a boolean.")
    }

    private fun requireDateTime(obj: JsonObject, key: String): LocalDateTime =
        parseIsoDateTime(requireString(obj, key))

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableString(key: String, value: String?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableDouble(key: String, value: Double?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableInt(key: String, value: Int?) {
        if (value == null) put(key, JsonNull) else put(key, value)
    }
}
