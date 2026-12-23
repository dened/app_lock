package com.applock.pixel.domain

enum class EmojiCategory {
    ANIMALS,
    FOOD,
    TRANSPORT,
    TOYS,
    OTHER
}

data class EmojiItem(
    val emoji: String,
    val id: String,
    val category: EmojiCategory,
    val visualGroup: String? = null
)

/**
 * Shared catalog of visually distinct emojis compatible with minSdk = 28 (Unicode <= 11.0).
 * Does not include the Memory gift emoji (🎁).
 */
object EmojiCatalog {

    val items: List<EmojiItem> = listOf(
        // ANIMALS (19)
        EmojiItem("🐶", "dog", EmojiCategory.ANIMALS, visualGroup = "pet_face"),
        EmojiItem("🐱", "cat", EmojiCategory.ANIMALS, visualGroup = "pet_face"),
        EmojiItem("🦊", "fox", EmojiCategory.ANIMALS, visualGroup = "pet_face"),
        EmojiItem("🐼", "panda", EmojiCategory.ANIMALS, visualGroup = "bear_face"),
        EmojiItem("🐨", "koala", EmojiCategory.ANIMALS, visualGroup = "bear_face"),
        EmojiItem("🦁", "lion", EmojiCategory.ANIMALS),
        EmojiItem("🐸", "frog", EmojiCategory.ANIMALS),
        EmojiItem("🐵", "monkey", EmojiCategory.ANIMALS),
        EmojiItem("🦄", "unicorn", EmojiCategory.ANIMALS),
        EmojiItem("🐰", "rabbit", EmojiCategory.ANIMALS),
        EmojiItem("🐝", "bee", EmojiCategory.ANIMALS),
        EmojiItem("🦋", "butterfly", EmojiCategory.ANIMALS),
        EmojiItem("🐢", "turtle", EmojiCategory.ANIMALS),
        EmojiItem("🐙", "octopus", EmojiCategory.ANIMALS),
        EmojiItem("🐳", "whale", EmojiCategory.ANIMALS, visualGroup = "marine_mammal"),
        EmojiItem("🐬", "dolphin", EmojiCategory.ANIMALS, visualGroup = "marine_mammal"),
        EmojiItem("🐧", "penguin", EmojiCategory.ANIMALS, visualGroup = "bird"),
        EmojiItem("🦉", "owl", EmojiCategory.ANIMALS, visualGroup = "bird"),
        EmojiItem("🦖", "trex", EmojiCategory.ANIMALS),

        // FOOD (10)
        EmojiItem("🍎", "apple", EmojiCategory.FOOD, visualGroup = "red_fruit"),
        EmojiItem("🍓", "strawberry", EmojiCategory.FOOD, visualGroup = "red_fruit"),
        EmojiItem("🍉", "watermelon", EmojiCategory.FOOD),
        EmojiItem("🍌", "banana", EmojiCategory.FOOD),
        EmojiItem("🍇", "grapes", EmojiCategory.FOOD),
        EmojiItem("🥕", "carrot", EmojiCategory.FOOD),
        EmojiItem("🍕", "pizza", EmojiCategory.FOOD),
        EmojiItem("🍩", "donut", EmojiCategory.FOOD),
        EmojiItem("🍦", "ice_cream", EmojiCategory.FOOD),
        EmojiItem("🍪", "cookie", EmojiCategory.FOOD),

        // TRANSPORT (7)
        EmojiItem("🚗", "car", EmojiCategory.TRANSPORT, visualGroup = "road_vehicle"),
        EmojiItem("🚌", "bus", EmojiCategory.TRANSPORT, visualGroup = "road_vehicle"),
        EmojiItem("🚂", "train", EmojiCategory.TRANSPORT),
        EmojiItem("🚲", "bicycle", EmojiCategory.TRANSPORT),
        EmojiItem("⛵", "sailboat", EmojiCategory.TRANSPORT),
        EmojiItem("🚁", "helicopter", EmojiCategory.TRANSPORT),
        EmojiItem("🚀", "rocket", EmojiCategory.TRANSPORT),

        // TOYS (9)
        EmojiItem("🎈", "balloon", EmojiCategory.TOYS),
        EmojiItem("⚽", "soccer_ball", EmojiCategory.TOYS),
        EmojiItem("🎯", "bullseye", EmojiCategory.TOYS),
        EmojiItem("🧩", "puzzle", EmojiCategory.TOYS),
        EmojiItem("🎲", "dice", EmojiCategory.TOYS),
        EmojiItem("🧸", "teddy_bear", EmojiCategory.TOYS),
        EmojiItem("🎸", "guitar", EmojiCategory.TOYS, visualGroup = "instrument"),
        EmojiItem("🥁", "drum", EmojiCategory.TOYS, visualGroup = "instrument"),
        EmojiItem("🎨", "palette", EmojiCategory.TOYS),

        // OTHER (11)
        EmojiItem("⭐", "star", EmojiCategory.OTHER),
        EmojiItem("🌙", "moon", EmojiCategory.OTHER),
        EmojiItem("🌈", "rainbow", EmojiCategory.OTHER),
        EmojiItem("🔥", "fire", EmojiCategory.OTHER),
        EmojiItem("🌻", "sunflower", EmojiCategory.OTHER),
        EmojiItem("🍀", "clover", EmojiCategory.OTHER),
        EmojiItem("🍄", "mushroom", EmojiCategory.OTHER),
        EmojiItem("🌵", "cactus", EmojiCategory.OTHER),
        EmojiItem("👑", "crown", EmojiCategory.OTHER),
        EmojiItem("💎", "gem", EmojiCategory.OTHER),
        EmojiItem("🔔", "bell", EmojiCategory.OTHER)
    )

    val allEmojis: List<String> = items.map { it.emoji }

    private val itemsById: Map<String, EmojiItem> = items.associateBy { it.id }

    fun byCategory(category: EmojiCategory): List<EmojiItem> =
        items.filter { it.category == category }

    fun byId(id: String): EmojiItem? = itemsById[id]
}
