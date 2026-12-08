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
)

/** Everything the app saves. One JSON file on the device. */
data class AppData(
    val homes: List<Home> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val settings: Settings = Settings(),
) {
    fun home(id: String?): Home? = homes.firstOrNull { it.id == id }
}
