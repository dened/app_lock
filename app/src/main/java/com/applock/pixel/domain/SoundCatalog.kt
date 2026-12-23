package com.applock.pixel.domain

import com.applock.pixel.R

data class SoundItem(
    val id: String,
    val soundName: String,
    val imageName: String,
    val group: String,
    val soundResId: Int,
    val imageResId: Int,
    val displayName: String
)

/**
 * Static catalog binding all 20 CC0 OGG sounds and 3D PNG illustrations directly to
 * R.raw.* and R.drawable.* so R8 shrinkResources preserves every asset in release builds.
 */
object SoundCatalog {

    val items: List<SoundItem> = listOf(
        // animals (6)
        SoundItem(
            id = "dog",
            soundName = "dog_bark",
            imageName = "img_dog",
            group = "animals",
            soundResId = R.raw.dog_bark,
            imageResId = R.drawable.img_dog,
            displayName = "Собака"
        ),
        SoundItem(
            id = "cat",
            soundName = "cat_meow",
            imageName = "img_cat",
            group = "animals",
            soundResId = R.raw.cat_meow,
            imageResId = R.drawable.img_cat,
            displayName = "Кошка"
        ),
        SoundItem(
            id = "cow",
            soundName = "cow_moo",
            imageName = "img_cow",
            group = "animals",
            soundResId = R.raw.cow_moo,
            imageResId = R.drawable.img_cow,
            displayName = "Корова"
        ),
        SoundItem(
            id = "frog",
            soundName = "frog_croak",
            imageName = "img_frog",
            group = "animals",
            soundResId = R.raw.frog_croak,
            imageResId = R.drawable.img_frog,
            displayName = "Лягушка"
        ),
        SoundItem(
            id = "rooster",
            soundName = "rooster_crow",
            imageName = "img_rooster",
            group = "animals",
            soundResId = R.raw.rooster_crow,
            imageResId = R.drawable.img_rooster,
            displayName = "Петух"
        ),
        SoundItem(
            id = "sheep",
            soundName = "sheep_baa",
            imageName = "img_sheep",
            group = "animals",
            soundResId = R.raw.sheep_baa,
            imageResId = R.drawable.img_sheep,
            displayName = "Овца"
        ),

        // transport (5)
        SoundItem(
            id = "car",
            soundName = "car_engine",
            imageName = "img_car",
            group = "transport",
            soundResId = R.raw.car_engine,
            imageResId = R.drawable.img_car,
            displayName = "Машина"
        ),
        SoundItem(
            id = "train",
            soundName = "train_horn",
            imageName = "img_train",
            group = "transport",
            soundResId = R.raw.train_horn,
            imageResId = R.drawable.img_train,
            displayName = "Поезд"
        ),
        SoundItem(
            id = "motorcycle",
            soundName = "motorcycle",
            imageName = "img_motorcycle",
            group = "transport",
            soundResId = R.raw.motorcycle,
            imageResId = R.drawable.img_motorcycle,
            displayName = "Мотоцикл"
        ),
        SoundItem(
            id = "airplane",
            soundName = "airplane",
            imageName = "img_airplane",
            group = "transport",
            soundResId = R.raw.airplane,
            imageResId = R.drawable.img_airplane,
            displayName = "Самолёт"
        ),
        SoundItem(
            id = "bicycle",
            soundName = "bike_bell",
            imageName = "img_bicycle",
            group = "transport",
            soundResId = R.raw.bike_bell,
            imageResId = R.drawable.img_bicycle,
            displayName = "Велосипед"
        ),

        // household (5)
        SoundItem(
            id = "doorbell",
            soundName = "doorbell",
            imageName = "img_doorbell",
            group = "household",
            soundResId = R.raw.doorbell,
            imageResId = R.drawable.img_doorbell,
            displayName = "Звонок в дверь"
        ),
        SoundItem(
            id = "clock",
            soundName = "clock_tick",
            imageName = "img_clock",
            group = "household",
            soundResId = R.raw.clock_tick,
            imageResId = R.drawable.img_clock,
            displayName = "Часы"
        ),
        SoundItem(
            id = "phone",
            soundName = "phone_ring",
            imageName = "img_phone",
            group = "household",
            soundResId = R.raw.phone_ring,
            imageResId = R.drawable.img_phone,
            displayName = "Телефон"
        ),
        SoundItem(
            id = "door",
            soundName = "door_open",
            imageName = "img_door",
            group = "household",
            soundResId = R.raw.door_open,
            imageResId = R.drawable.img_door,
            displayName = "Дверь"
        ),
        SoundItem(
            id = "bell",
            soundName = "bell",
            imageName = "img_bell",
            group = "household",
            soundResId = R.raw.bell,
            imageResId = R.drawable.img_bell,
            displayName = "Колокольчик"
        ),

        // nature (2)
        SoundItem(
            id = "rain",
            soundName = "rain",
            imageName = "img_rain",
            group = "nature",
            soundResId = R.raw.rain,
            imageResId = R.drawable.img_rain,
            displayName = "Дождь"
        ),
        SoundItem(
            id = "water",
            soundName = "water_drops",
            imageName = "img_water",
            group = "nature",
            soundResId = R.raw.water_drops,
            imageResId = R.drawable.img_water,
            displayName = "Капли воды"
        ),

        // instruments (2)
        SoundItem(
            id = "drum",
            soundName = "drum",
            imageName = "img_drum",
            group = "instruments",
            soundResId = R.raw.drum,
            imageResId = R.drawable.img_drum,
            displayName = "Барабан"
        ),
        SoundItem(
            id = "guitar",
            soundName = "guitar",
            imageName = "img_guitar",
            group = "instruments",
            soundResId = R.raw.guitar,
            imageResId = R.drawable.img_guitar,
            displayName = "Гитара"
        )
    )

    private val itemsById: Map<String, SoundItem> = items.associateBy { it.id }
    private val itemsByGroup: Map<String, List<SoundItem>> = items.groupBy { it.group }

    val ids: List<String> = items.map { it.id }

    val groups: List<String> = itemsByGroup.keys.toList()

    /** Groups with at least 4 items, suitable for Level 3 (same-group distractors). */
    val similarEligibleGroups: List<String> = itemsByGroup
        .filter { (_, groupItems) -> groupItems.size >= 4 }
        .keys
        .toList()

    fun byId(id: String): SoundItem? = itemsById[id]

    fun byGroup(group: String): List<SoundItem> = itemsByGroup[group].orEmpty()
}
