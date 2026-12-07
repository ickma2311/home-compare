package com.ickma.homecompare.data

/** One room of a home, shown as a 360 degree equirectangular photo. */
data class Room(
    val id: String,
    val name: String,
    /** Path under app assets. Equirectangular JPEG, 2:1. */
    val panoramaAsset: String,
    /** Yaw in degrees that turns the photo so the main view is in front of the user. */
    val yawOffsetDeg: Float = 0f,
)

/** A home that the user tours and compares. */
data class Home(
    val id: String,
    val title: String,
    val priceLabel: String,
    val sizeLabel: String,
    val summary: String,
    val rooms: List<Room>,
    val photoCredit: String,
)

/** Demo homes for the first version. Panoramas are CC0 from Poly Haven (see ASSETS.md). */
object HomeCatalog {
    val homes: List<Home> =
        listOf(
            Home(
                id = "glass-loft",
                title = "Glass Loft",
                priceLabel = "$2,850 / month",
                sizeLabel = "1 bed, 62 m²",
                summary = "Open plan with tall windows, kitchen and dining in one room.",
                rooms =
                    listOf(
                        Room(
                            id = "glass-loft-main",
                            name = "Living and kitchen",
                            panoramaAsset = "panoramas/glass_loft.jpg",
                        )
                    ),
                photoCredit = "Glasshouse Interior by Dario Barresi, Poly Haven, CC0",
            ),
            Home(
                id = "city-studio",
                title = "City Studio",
                priceLabel = "$2,100 / month",
                sizeLabel = "Studio, 34 m²",
                summary = "Compact furnished studio. Bed, desk and TV in one room.",
                rooms =
                    listOf(
                        Room(
                            id = "city-studio-main",
                            name = "Main room",
                            panoramaAsset = "panoramas/city_studio.jpg",
                        )
                    ),
                photoCredit = "Hotel Room by Greg Zaal, Poly Haven, CC0",
            ),
        )

    fun find(id: String?): Home? = homes.firstOrNull { it.id == id }
}
