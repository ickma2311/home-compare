package com.ickma.homecompare.data

/** Where the user is with a home. */
enum class HomeStatus(val label: String) {
    TO_VISIT("To visit"),
    VISITED("Visited"),
    APPLIED("Applied"),
    NOT_FOR_ME("Not for me"),
}

/** Rent (price per month) or buy (total price). */
enum class PriceKind(val label: String, val suffix: String) {
    RENT("Rent", " / month"),
    BUY("Buy", ""),
}

enum class AreaUnit(val label: String) {
    SQFT("ft²"),
    SQM("m²"),
}

/** One room of a home, shown as a 360 degree equirectangular photo (2:1). */
data class Room(
    val id: String,
    val name: String,
    /** `asset:<path in app assets>` or `file:<path under app files dir>`. */
    val panorama: String,
    /** Yaw in degrees that turns the photo so the main view is in front of the user. */
    val yawOffsetDeg: Float = 0f,
)

/** A note on a spot in a 360 room. Direction is relative to the room photo. */
data class Pin(
    val id: String,
    val roomId: String,
    val yawDeg: Float,
    val pitchDeg: Float,
    val text: String,
)

/** A planned visit (viewing) of a home. */
data class Visit(
    val atMillis: Long,
    val contactName: String = "",
    val phone: String = "",
    val email: String = "",
    val note: String = "",
    /** Minutes before the visit for the reminder. Null: no reminder. */
    val reminderMinutesBefore: Int? = 60,
)

data class Home(
    val id: String,
    val title: String,
    val priceKind: PriceKind = PriceKind.RENT,
    /** Whole currency units. Null: not known. */
    val price: Long? = null,
    /** In the unit of [Settings.areaUnit]. Null: not known. */
    val size: Double? = null,
    val beds: Int? = null,
    val baths: Double? = null,
    val address: String = "",
    val listingUrl: String = "",
    val summary: String = "",
    val favorite: Boolean = false,
    val status: HomeStatus = HomeStatus.TO_VISIT,
    /** 0 = not rated, 1 to 5 stars. */
    val rating: Int = 0,
    val notes: String = "",
    /** Ids of the checklist items that this home meets. */
    val checkedItemIds: Set<String> = emptySet(),
    val rooms: List<Room> = emptyList(),
    val pins: List<Pin> = emptyList(),
    val visit: Visit? = null,
    val isDemo: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class ChecklistItem(val id: String, val text: String)

data class Settings(
    val areaUnit: AreaUnit = AreaUnit.SQFT,
    val currencySymbol: String = "$",
    /** Speed of "Look around" in the 360 room, in degrees per second. */
    val lookSpeedDegPerSec: Float = TourSettings.LOOK_SPEED_DEFAULT,
    /** Cross fade between two 360 photos, in milliseconds. 0: the new photo shows at once. */
    val photoFadeMs: Int = TourSettings.FADE_DEFAULT_MS,
    /** Size of the pin labels in the 360 room. 1 is the size of version 0.2.1. */
    val pinLabelScale: Float = TourSettings.PIN_SCALE_DEFAULT,
    /** Close the window of a home when its 360 tour starts. */
    val closeHomeWindowInTour: Boolean = true,
    /** Minimize the home list while the user is in a 360 room. */
    val minimizeListInTour: Boolean = true,
)

/** Limits and steps of the 360 tour settings. No Android code, so unit tests run on the JVM. */
object TourSettings {
    const val LOOK_SPEED_DEFAULT = 12f
    const val LOOK_SPEED_MIN = 4f
    const val LOOK_SPEED_MAX = 30f
    const val LOOK_SPEED_STEP = 2f

    /** 0: the new photo shows at once, with no dark gap. */
    const val FADE_DEFAULT_MS = 0
    const val FADE_MIN_MS = 0
    const val FADE_MAX_MS = 1500
    const val FADE_STEP_MS = 100

    const val PIN_SCALE_DEFAULT = 3f
    const val PIN_SCALE_MIN = 1f
    const val PIN_SCALE_MAX = 5f
    const val PIN_SCALE_STEP = 0.5f

    /** "Turn left" and "Turn right": step and length of one eased turn. */
    const val TURN_STEP_DEG = 45f
    const val TURN_DURATION_MS = 800L

    fun lookSpeed(value: Float): Float =
        if (value.isFinite()) value.coerceIn(LOOK_SPEED_MIN, LOOK_SPEED_MAX) else LOOK_SPEED_DEFAULT

    fun fadeMs(value: Int): Int = value.coerceIn(FADE_MIN_MS, FADE_MAX_MS)

    fun pinScale(value: Float): Float =
        if (value.isFinite()) value.coerceIn(PIN_SCALE_MIN, PIN_SCALE_MAX) else PIN_SCALE_DEFAULT

    fun stepLookSpeed(value: Float, up: Boolean): Float = lookSpeed(value + if (up) LOOK_SPEED_STEP else -LOOK_SPEED_STEP)

    fun stepFadeMs(value: Int, up: Boolean): Int = fadeMs(value + if (up) FADE_STEP_MS else -FADE_STEP_MS)

    fun stepPinScale(value: Float, up: Boolean): Float = pinScale(value + if (up) PIN_SCALE_STEP else -PIN_SCALE_STEP)

    /** Seconds for one full turn of "Look around" at [degPerSec]. */
    fun fullTurnSeconds(degPerSec: Float): Int = Math.round(360f / lookSpeed(degPerSec))
}

/** Everything the app saves. One JSON file on the device. */
data class AppData(
    val homes: List<Home> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val settings: Settings = Settings(),
) {
    fun home(id: String?): Home? = homes.firstOrNull { it.id == id }
}
