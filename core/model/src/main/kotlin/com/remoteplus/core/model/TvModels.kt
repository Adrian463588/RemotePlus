package com.remoteplus.core.model

enum class DeviceCategory(
    val labelEn: String,
    val labelId: String,
    val supportsIrCatalog: Boolean = true,
) {
    AC("Air Conditioner", "AC / Pendingin Udara"),
    TV("Television", "Televisi"),
    FAN("Electric Fan", "Kipas Angin"),
    SET_TOP_BOX("Set-top Box", "Set-top Box / Receiver"),
    PROJECTOR("Projector", "Proyektor"),
    DVD_BLURAY("DVD / Blu-ray", "Pemutar DVD / Blu-ray"),
    AV_RECEIVER("AV Receiver", "AV Receiver"),
    SOUNDBAR("Soundbar", "Soundbar / Home Theater"),
    HDMI_SWITCH("HDMI Switch", "HDMI Switch / Converter"),
    CAMERA("Camera", "Kamera"),
    SMART_BOX("Smart Box", "Smart TV Box"),
    LIGHTING("Lighting", "Lampu"),
    AIR_PURIFIER("Air Purifier", "Pemurni Udara"),
    WATER_HEATER("Heater / Water Heater", "Pemanas / Water Heater"),
    CUSTOM("Custom IR Remote", "Remote IR Kustom"),
    SMART_PLUG("Smart Plug", "Colokan Pintar", supportsIrCatalog = false),
    SMART_BULB("Smart Bulb", "Lampu Pintar", supportsIrCatalog = false),
    SMART_SWITCH("Smart Switch", "Saklar Pintar", supportsIrCatalog = false),
    SMART_CURTAIN("Smart Curtain", "Tirai Pintar", supportsIrCatalog = false),
    SMART_STRIP("Smart Power Strip", "Stopkontak Pintar", supportsIrCatalog = false),
    SENSOR_TEMP("Temperature Sensor", "Sensor Suhu", supportsIrCatalog = false),
    SENSOR_MOTION("Motion Sensor", "Sensor Gerak", supportsIrCatalog = false),
    SENSOR_CONTACT("Contact Sensor", "Sensor Pintu / Jendela", supportsIrCatalog = false),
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
    ;

    companion object {
        fun fromSignalName(name: String): TvAction? = when (name.lowercase()) {
            "power" -> POWER
            "input" -> INPUT
            "mute" -> MUTE
            "vol_up" -> VOL_UP
            "vol_dn", "vol_down" -> VOL_DOWN
            "ch_up", "ch_next" -> CH_UP
            "ch_down", "ch_prev" -> CH_DOWN
            "up" -> UP
            "down" -> DOWN
            "left" -> LEFT
            "right" -> RIGHT
            "ok" -> OK
            "menu" -> MENU
            "home" -> HOME
            "exit", "back" -> EXIT
            "settings" -> SETTINGS
            "0" -> DIGIT_0
            "1" -> DIGIT_1
            "2" -> DIGIT_2
            "3" -> DIGIT_3
            "4" -> DIGIT_4
            "5" -> DIGIT_5
            "6" -> DIGIT_6
            "7" -> DIGIT_7
            "8" -> DIGIT_8
            "9" -> DIGIT_9
            "sleep" -> SLEEP
            "caption" -> CAPTION
            "display" -> DISPLAY
            "recall" -> RECALL
            "reset" -> RESET
            "v_guide" -> V_GUIDE
            "app_menu" -> APP_MENU
            "account" -> ACCOUNT
            "record" -> RECORD
            "usb" -> USB
            "satellite" -> SATELLITE
            "netflix" -> NETFLIX
            "youtube" -> YOUTUBE
            "prime_video" -> PRIME_VIDEO
            "disney_plus" -> DISNEY_PLUS
            "pair_remote" -> PAIR_REMOTE
            else -> null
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
