package com.remoteplus.core.model

/** Centralized reliability and hardware timeout policy across modules. */
object RemoteTimeouts {
    const val CAPABILITY_CHECK_MS: Long = 5_000L
    const val IR_QUEUE_WAIT_MS: Long = 3_000L
    const val PAIRING_CONFIRMATION_MS: Long = 10_000L
    const val DATABASE_OPERATION_MS: Long = 5_000L
    const val MAX_FRAME_DURATION_US: Long = 1_999_999L

    const val MODEL_INIT_MS: Long = 120_000L
    const val AI_FIRST_TOKEN_MS: Long = 30_000L
    const val AI_TOTAL_RESPONSE_MS: Long = 60_000L
    const val STT_FIRST_SPEECH_MS: Long = 15_000L
    const val STT_SESSION_MAX_MS: Long = 30_000L
    const val MODEL_PREFLIGHT_MS: Long = 30_000L
    const val MODEL_DOWNLOAD_TOTAL_MS: Long = 60_000L

    const val IR_LAB_COOLDOWN_MS: Long = 1_000L
    const val IR_LAB_MAX_SESSION_TESTS: Int = 20
    const val IR_MIN_INTER_FRAME_COOLDOWN_MS: Long = 60L
    const val IR_RAPID_TAP_DEBOUNCE_MS: Long = 120L

    const val LAN_DISCOVERY_MS: Long = 8_000L
    const val IOT_CONNECT_MS: Long = 4_000L
    const val IOT_COMMAND_MS: Long = 5_000L
    const val RELAY_COOLDOWN_DEFAULT_MS: Long = 1_500L
    const val TELEMETRY_STALE_MS: Long = 60_000L
    const val ENERGY_MAX_GAP_SEC: Long = 600L
}
