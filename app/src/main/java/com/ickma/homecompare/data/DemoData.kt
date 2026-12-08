package com.ickma.homecompare.data

/** First-launch content, so a new user sees how the app works. Users can delete it. */
object DemoData {
    val defaultChecklist: List<ChecklistItem> =
        listOf(
            ChecklistItem("c-daylight", "Enough daylight"),
            ChecklistItem("c-outlets", "Enough power outlets"),
            ChecklistItem("c-storage", "Storage space"),
            ChecklistItem("c-quiet", "Quiet at night"),
            ChecklistItem("c-kitchen", "Kitchen fits my use"),
        )

    fun create(now: Long): AppData =
        AppData(
            homes =
                listOf(
                    Home(
                        id = "demo-glass-loft",
                        title = "Glass Loft (demo)",
                        priceKind = PriceKind.RENT,
                        price = 2850,
                        size = 670.0,
                        beds = 1,
                        baths = 1.0,
                        address = "Demo address, Sample City",
                        summary = "Open plan with tall windows, kitchen and dining in one room.",
                        rooms =
                            listOf(
                                Room(
                                    id = "demo-glass-loft-main",
                                    name = "Living and kitchen",
                                    panorama = "asset:panoramas/glass_loft.jpg",
                                )
                            ),
                        isDemo = true,
                        createdAt = now,
                        updatedAt = now,
                    ),
                    Home(
                        id = "demo-city-studio",
                        title = "City Studio (demo)",
                        priceKind = PriceKind.RENT,
                        price = 2100,
                        size = 370.0,
                        beds = 0,
                        baths = 1.0,
                        address = "Demo address, Sample City",
                        summary = "Compact furnished studio. Bed, desk and TV in one room.",
                        rooms =
                            listOf(
                                Room(
                                    id = "demo-city-studio-main",
                                    name = "Main room",
                                    panorama = "asset:panoramas/city_studio.jpg",
                                )
                            ),
                        isDemo = true,
                        createdAt = now - 1,
                        updatedAt = now - 1,
                    ),
                ),
            checklist = defaultChecklist,
        )

    /** Photo credits for the demo rooms (CC0, Poly Haven). */
    val credits: Map<String, String> =
        mapOf(
            "asset:panoramas/glass_loft.jpg" to "Glasshouse Interior by Dario Barresi, Poly Haven, CC0",
            "asset:panoramas/city_studio.jpg" to "Hotel Room by Greg Zaal, Poly Haven, CC0",
        )
}
