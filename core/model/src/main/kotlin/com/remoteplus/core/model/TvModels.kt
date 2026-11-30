package com.remoteplus.core.model

enum class DeviceCategory(
    val labelEn: String,
    val labelId: String,
    val supportsIrCatalog: Boolean = true,
    val isHighRisk: Boolean = false,
) {
    MI_TV_BOX("Mi TV / Mi Box", "Mi TV / Mi Box"),
    TV("Television", "Televisi"),
    SET_TOP_BOX("Set-top Box", "Set-top Box / Receiver"),
    AC("Air Conditioner", "AC / Pendingin Udara"),
    FAN("Electric Fan", "Kipas Angin"),
    SMART_BOX("Smart Box", "Smart TV Box"),
    AV_RECEIVER("A/V Receiver", "AV Receiver"),
    DVD_BLURAY("DVD / Blu-ray", "Pemutar DVD / Blu-ray"),
    PROJECTOR("Projector", "Proyektor"),
    CHINESE_SATELLITE_TV("Chinese Satellite TV", "TV Satelit China"),
    CAMERA("Camera", "Kamera"),
    SOUNDBAR("Soundbar", "Soundbar"),
    HOME_THEATER("Home Theater", "Home Theater"),
    HDMI_SWITCH("HDMI Switch", "HDMI Switch / Converter"),
    LIGHTING("Lighting", "Lampu"),
    AIR_PURIFIER("Air Purifier", "Pemurni Udara"),
    WATER_HEATER("Heater / Water Heater", "Pemanas / Water Heater", isHighRisk = true),
    EXT_VACUUM("Robot Vacuum", "Robot Penyedot Debu"),
    EXT_HUMIDIFIER("Humidifier", "Pelembap Udara"),
    EXT_FIREPLACE("Fireplace", "Perapian"),
    EXT_SPEAKER("Speakers / Audio", "Speaker / Audio"),
    EXT_MONITOR("Monitor / Display", "Monitor / Layar"),
    EXT_VCR("VCR / Legacy Tape", "VCR / Kaset"),
    EXT_GAME_CONSOLE("Game Console", "Konsol Game"),
    EXT_CAR_AUDIO("Car Multimedia", "Audio Mobil"),
    CUSTOM("Custom IR Remote", "Remote IR Kustom"),
    SMART_PLUG("Smart Plug", "Colokan Pintar", supportsIrCatalog = false),
    SMART_BULB("Smart Bulb", "Lampu Pintar", supportsIrCatalog = false),
    SMART_SWITCH("Smart Switch", "Saklar Pintar", supportsIrCatalog = false),
    SMART_CURTAIN("Smart Curtain", "Tirai Pintar", supportsIrCatalog = false),
    SMART_STRIP("Smart Power Strip", "Stopkontak Pintar", supportsIrCatalog = false),
    SENSOR_TEMP("Temperature Sensor", "Sensor Suhu", supportsIrCatalog = false),
    SENSOR_MOTION("Motion Sensor", "Sensor Gerak", supportsIrCatalog = false),
    SENSOR_CONTACT("Contact Sensor", "Sensor Pintu / Jendela", supportsIrCatalog = false),
    SENSOR_MULTI("Multi-Sensor", "Sensor Lingkungan", supportsIrCatalog = false),
    SMART_PUMP("Smart Pump", "Pompa Pintar", supportsIrCatalog = false, isHighRisk = true),
    SMART_THERMOSTAT("Smart Thermostat", "Termostat Pintar", supportsIrCatalog = false),
    ROBOT_VACUUM("Robot Vacuum (IoT)", "Robot Penyedot Debu (IoT)", supportsIrCatalog = false),
    SMART_IR_BRIDGE("Smart IR Bridge", "Bridge IR Pintar", supportsIrCatalog = false),
    SMART_DOOR_LOCK("Smart Door Lock", "Kunci Pintu Pintar", supportsIrCatalog = false, isHighRisk = true),
    SMART_GARAGE_DOOR("Garage Door", "Pintu Garasi Pintar", supportsIrCatalog = false, isHighRisk = true),
    SMART_OVEN("Smart Oven", "Oven Pintar", supportsIrCatalog = false, isHighRisk = true),
    SMART_CIRCUIT_BREAKER("Circuit Breaker", "Pemutus Arus Pintar", supportsIrCatalog = false, isHighRisk = true),
    SMART_GAS_VALVE("Gas Valve", "Katup Gas Pintar", supportsIrCatalog = false, isHighRisk = true),
    EV_CHARGER("EV Charger", "Pengisi Daya EV", supportsIrCatalog = false, isHighRisk = true),
    IOT_GATEWAY("Local Gateway", "Gateway Lokal", supportsIrCatalog = false),
    ;

    companion object {
        fun fromCatalogKey(rawKey: String): DeviceCategory {
            val trimmed = rawKey.trim()
            return entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
                ?: when (trimmed.lowercase()) {
                    "bulb", "light", "dimmer", "led" -> SMART_BULB
                    "plug", "socket", "outlet" -> SMART_PLUG
                    "switch", "relay", "wall_switch" -> SMART_SWITCH
                    "strip", "power_strip", "powerstrip" -> SMART_STRIP
                    "curtain", "blind", "cover", "shutter" -> SMART_CURTAIN
                    "thermostat", "climate", "hvac" -> SMART_THERMOSTAT
                    "vacuum" -> ROBOT_VACUUM
                    "lock", "door_lock" -> SMART_DOOR_LOCK
                    "garage", "garage_door" -> SMART_GARAGE_DOOR
                    "oven", "cooker" -> SMART_OVEN
                    "breaker", "circuit_breaker" -> SMART_CIRCUIT_BREAKER
                    "valve", "gas_valve", "water_valve" -> SMART_GAS_VALVE
                    "ev", "ev_charger" -> EV_CHARGER
                    "gateway", "hub", "bridge" -> IOT_GATEWAY
                    else -> CUSTOM
                }
        }
    }
}

data class IrProfileProvenance(
    val sourceRepo: String,
    val sourcePath: String,
    val commitSha: String,
    val sha256: String,
    val licenseSpdx: String,
)

data class TvCatalogEntry(
    val id: String,
    val brand: String,
    val model: String,
    val assetPath: String,
    val protocolLabel: String,
    val provenance: IrProfileProvenance,
    val category: DeviceCategory = DeviceCategory.TV,
    val carrierFrequencyHz: Int = 38_000,
    val supportedCommands: List<String> = emptyList(),
    val encodingType: String = "Flipper-IR",
)

enum class TvAction {
    POWER,
    INPUT,
    MUTE,
    VOL_UP,
    VOL_DOWN,
    CH_UP,
    CH_DOWN,
    UP,
    DOWN,
    LEFT,
    RIGHT,
    OK,
    MENU,
    HOME,
    EXIT,
    SETTINGS,
    DIGIT_0,
    DIGIT_1,
    DIGIT_2,
    DIGIT_3,
    DIGIT_4,
    DIGIT_5,
    DIGIT_6,
    DIGIT_7,
    DIGIT_8,
    DIGIT_9,
    SLEEP,
    CAPTION,
    DISPLAY,
    RECALL,
    RESET,
    V_GUIDE,
    APP_MENU,
    ACCOUNT,
    RECORD,
    USB,
    SATELLITE,
    NETFLIX,
    YOUTUBE,
    PRIME_VIDEO,
    DISNEY_PLUS,
    PAIR_REMOTE,
    PLAY,
    PAUSE,
    PLAY_PAUSE,
    STOP,
    EJECT,
    PREVIOUS,
    NEXT,
    REWIND,
    FAST_FORWARD,
    EPG,
    INFO,
    SPEED_UP,
    SPEED_DOWN,
    FAN_SPEED,
    OSCILLATE,
    MODE,
    TIMER,
    TIMER_UP,
    TIMER_DOWN,
    TEMP_UP,
    TEMP_DOWN,
    NIGHT_MODE,
    AUTO_MODE,
    SOUND_MODE,
    EQ,
    BASS,
    FOCUS,
    KEYSTONE_UP,
    KEYSTONE_DOWN,
    SHUTTER,
    SHUTTER_DELAYED,
    BRIGHTNESS_UP,
    BRIGHTNESS_DOWN,
    COLOR,
    LIGHT_MODE,
    ;

    companion object {
        private val normalizationRegex = Regex("[^a-z0-9+\\-]+")

        fun fromSignalName(name: String): TvAction? {
            val normalized = name.trim().lowercase().replace(normalizationRegex, "_").trim('_')
            return when (normalized) {
                "power", "on_off", "power_toggle", "power_full", "full_on", "open" -> POWER
                "input", "source", "sources", "hdmi", "src+", "tv_av", "av", "function", "input_source" -> INPUT
                "mute", "mutes" -> MUTE
                "vol_up", "volume_up", "vol+", "vol_plus", "vol_more" -> VOL_UP
                "vol_dn", "vol_down", "volume_down", "vol-", "vol_minus", "vol_less" -> VOL_DOWN
                "ch_up", "ch_next", "channel_up", "ch+", "ch_plus" -> CH_UP
                "ch_down", "ch_prev", "channel_down", "ch-", "ch_minus", "channel_dn" -> CH_DOWN
                "up", "nav_up", "up_arrow", "arrow_up", "dpad_up", "cursor_up" -> UP
                "down", "nav_down", "down_arrow", "arrow_down", "dpad_down", "cursor_down" -> DOWN
                "left", "nav_left", "left_arrow", "arrow_left", "dpad_left", "cursor_left" -> LEFT
                "right", "nav_right", "right_arrow", "arrow_right", "dpad_right", "cursor_right" -> RIGHT
                "ok", "select", "enter", "center", "dpad_center", "confirm" -> OK
                "menu", "setup", "more", "hamberg", "options", "tools" -> MENU
                "home", "smarthub", "apps" -> HOME
                "exit", "back", "return" -> EXIT
                "settings" -> SETTINGS
                "0", "key_0", "num_0" -> DIGIT_0
                "1", "key_1", "num_1" -> DIGIT_1
                "2", "key_2", "num_2" -> DIGIT_2
                "3", "key_3", "num_3" -> DIGIT_3
                "4", "key_4", "num_4" -> DIGIT_4
                "5", "key_5", "num_5" -> DIGIT_5
                "6", "key_6", "num_6" -> DIGIT_6
                "7", "key_7", "num_7" -> DIGIT_7
                "8", "key_8", "num_8" -> DIGIT_8
                "9", "key_9", "num_9" -> DIGIT_9
                "sleep" -> SLEEP
                "caption", "subtitle", "subtitles" -> CAPTION
                "display" -> DISPLAY
                "recall", "toggle_return", "prev_ch", "last_ch" -> RECALL
                "reset" -> RESET
                "v_guide" -> V_GUIDE
                "guide", "epg", "program" -> EPG
                "info" -> INFO
                "app_menu" -> APP_MENU
                "account" -> ACCOUNT
                "record" -> RECORD
                "usb" -> USB
                "satellite", "tv" -> SATELLITE
                "netflix" -> NETFLIX
                "youtube" -> YOUTUBE
                "prime_video" -> PRIME_VIDEO
                "disney_plus" -> DISNEY_PLUS
                "pair_remote" -> PAIR_REMOTE
                "play" -> PLAY
                "pause", "pause_zoom" -> PAUSE
                "play_pause" -> PLAY_PAUSE
                "stop" -> STOP
                "eject", "clock_eject", "open_close" -> EJECT
                "previous", "prev", "chapter_minus", "skip_back" -> PREVIOUS
                "next", "chapter_plus", "skip_forward" -> NEXT
                "rewind", "backward", "reverse", "rew" -> REWIND
                "fast_forward", "forward", "ff" -> FAST_FORWARD
                "speed+", "speed_up" -> SPEED_UP
                "speed-", "speed_down" -> SPEED_DOWN
                "fan_speed", "speed", "velocidad" -> FAN_SPEED
                "oscillate", "swing", "osc", "rotation" -> OSCILLATE
                "mode", "purify" -> MODE
                "timer", "tiempo" -> TIMER
                "timer+", "timer_up" -> TIMER_UP
                "timer-", "timer_down" -> TIMER_DOWN
                "temp_up", "temp+" -> TEMP_UP
                "temp_down", "temp-", "temp_dn" -> TEMP_DOWN
                "night", "night_mode" -> NIGHT_MODE
                "auto_mode", "auto" -> AUTO_MODE
                "sound_mode", "ss_on_off", "audio", "sound_effect" -> SOUND_MODE
                "eq" -> EQ
                "bass" -> BASS
                "focus" -> FOCUS
                "keystone+", "keystone_up" -> KEYSTONE_UP
                "keystone-", "keystone_down" -> KEYSTONE_DOWN
                "shutter", "capture" -> SHUTTER
                "2sec_shutter", "shutter_delayed", "delayed_shutter", "timer_shutter" -> SHUTTER_DELAYED
                "dimmer+", "brightness_up", "bright+", "bright_up" -> BRIGHTNESS_UP
                "dimmer-", "brightness_down", "bright-", "bright_dn" -> BRIGHTNESS_DOWN
                "color", "colors" -> COLOR
                "fade_gobo", "strobe", "show_0", "light_mode" -> LIGHT_MODE
                else -> null
            }
        }
    }
}

data class TvSignal(
    val name: String,
    val action: TvAction?,
    val frame: IrFrame,
)

data class TvProfile(
    val entry: TvCatalogEntry,
    val signals: List<TvSignal>,
) {
    fun findSignal(action: TvAction): TvSignal? = signals.firstOrNull { it.action == action }
    fun findSignalByName(name: String): TvSignal? =
        signals.firstOrNull { it.name.equals(name, ignoreCase = true) }
}

data class PairedDevice(
    val id: Long = 0L,
    val pairingId: String,
    val profileId: String,
    val brand: String,
    val model: String,
    val name: String,
    val room: String,
    val createdAtEpochMs: Long,
    val category: DeviceCategory = DeviceCategory.TV,
    val isFavorite: Boolean = false,
    val protocolLabel: String = "NEC",
)
