package com.remoteplus.core.remote

import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CustomSignalDto(
    val name: String,
    val protocol: String,
    val carrierHz: Int,
    val addressHex: String = "",
    val commandHex: String = "",
    val timingsUs: List<Int>,
)

@Serializable
data class CustomProfileDto(
    val schemaVersion: Int = 1,
    val profileId: String,
    val name: String,
    val room: String,
    val category: String,
    val isFavorite: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val signals: List<CustomSignalDto>,
)

@Serializable
data class BackupBundleDto(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val customProfiles: List<CustomProfileDto>,
)

sealed interface SafImportResult<out T> {
    data class Valid<T>(val value: T) : SafImportResult<T>
    data class Rejected(val reason: String) : SafImportResult<Nothing>
}

object SafProfileCodec {
    private const val MAX_SIGNALS = 256
    private const val MAX_JSON_BYTES = 512 * 1024
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encodeProfile(profile: CustomProfile): String =
        json.encodeToString(profile.toDto())

    fun encodeBackupBundle(profiles: List<CustomProfile>, exportedAtEpochMs: Long): String =
        json.encodeToString(
            BackupBundleDto(
                schemaVersion = 1,
                exportedAtEpochMs = exportedAtEpochMs,
                customProfiles = profiles.map { it.toDto() },
            ),
        )

    fun decodeProfile(rawJson: String): SafImportResult<CustomProfile> {
        if (rawJson.length > MAX_JSON_BYTES) {
            return SafImportResult.Rejected("Profile JSON exceeds maximum safe size")
        }
        val dto = try {
            json.decodeFromString<CustomProfileDto>(rawJson)
        } catch (ex: Exception) {
            return SafImportResult.Rejected("Invalid JSON profile format")
        }
        return validateProfileDto(dto)
    }

    fun decodeBackupBundle(rawJson: String): SafImportResult<List<CustomProfile>> {
        if (rawJson.length > MAX_JSON_BYTES) {
            return SafImportResult.Rejected("Backup JSON exceeds maximum safe size")
        }
        val dto = try {
            json.decodeFromString<BackupBundleDto>(rawJson)
        } catch (_: Exception) {
            // Allow single-profile JSON to be imported directly too.
            return when (val single = decodeProfile(rawJson)) {
                is SafImportResult.Valid -> SafImportResult.Valid(listOf(single.value))
                is SafImportResult.Rejected -> SafImportResult.Rejected("Invalid JSON backup format")
            }
        }
        if (dto.schemaVersion != 1 || dto.customProfiles.isEmpty()) {
            return SafImportResult.Rejected("Unsupported backup version or empty profiles")
        }
        val validated = ArrayList<CustomProfile>(dto.customProfiles.size)
        for (item in dto.customProfiles) {
            when (val res = validateProfileDto(item)) {
                is SafImportResult.Valid -> validated.add(res.value)
                is SafImportResult.Rejected -> return res
            }
        }
        return SafImportResult.Valid(validated)
    }

    private fun validateProfileDto(dto: CustomProfileDto): SafImportResult<CustomProfile> {
        if (dto.schemaVersion != 1) {
            return SafImportResult.Rejected("Unsupported schema version: ${dto.schemaVersion}")
        }
        if (dto.profileId.isBlank() || dto.name.isBlank() || dto.room.isBlank()) {
            return SafImportResult.Rejected("Missing required profile metadata")
        }
        if (dto.signals.isEmpty() || dto.signals.size > MAX_SIGNALS) {
            return SafImportResult.Rejected("Signal count must be between 1 and $MAX_SIGNALS")
        }
        val category = DeviceCategory.entries.firstOrNull { it.name == dto.category } ?: DeviceCategory.CUSTOM
        val seenNames = HashSet<String>()
        val validatedSignals = ArrayList<CustomRemoteSignal>(dto.signals.size)
        for (sig in dto.signals) {
            val trimmedName = sig.name.trim()
            if (trimmedName.isEmpty() || !seenNames.add(trimmedName.lowercase())) {
                return SafImportResult.Rejected("Duplicate or blank signal name: '${sig.name}'")
            }
            val protocol = ManualProtocol.entries.firstOrNull { it.name == sig.protocol }
                ?: return SafImportResult.Rejected("Unsupported protocol: '${sig.protocol}'")
            if (sig.carrierHz !in 10_000..1_000_000) {
                return SafImportResult.Rejected("Carrier ${sig.carrierHz} Hz out of bounds")
            }
            try {
                IrFrame(sig.carrierHz, sig.timingsUs.toIntArray())
            } catch (ex: IllegalArgumentException) {
                return SafImportResult.Rejected(ex.message ?: "Invalid signal timing frame")
            }
            validatedSignals.add(
                CustomRemoteSignal(
                    name = trimmedName,
                    protocol = protocol,
                    carrierHz = sig.carrierHz,
                    addressHex = sig.addressHex,
                    commandHex = sig.commandHex,
                    timingsUs = sig.timingsUs,
                ),
            )
        }
        return SafImportResult.Valid(
            CustomProfile(
                profileId = dto.profileId.trim(),
                name = dto.name.trim(),
                room = dto.room.trim(),
                category = category,
                signals = validatedSignals,
                isFavorite = dto.isFavorite,
                createdAtEpochMs = dto.createdAtEpochMs,
            ),
        )
    }

    private fun CustomProfile.toDto() = CustomProfileDto(
        schemaVersion = 1,
        profileId = profileId,
        name = name,
        room = room,
        category = category.name,
        isFavorite = isFavorite,
        createdAtEpochMs = createdAtEpochMs,
        signals = signals.map {
            CustomSignalDto(
                name = it.name,
                protocol = it.protocol.name,
                carrierHz = it.carrierHz,
                addressHex = it.addressHex,
                commandHex = it.commandHex,
                timingsUs = it.timingsUs,
            )
        },
    )
}
