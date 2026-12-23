package com.applock.pixel.domain

import com.applock.pixel.R

data class AnimalItem(
    val id: String,
    val soundResId: Int,
    val imageResId: Int,
    val displayName: String
)

object AnimalCatalog {

    val items: List<AnimalItem> = listOf(
        AnimalItem(
            id = "dog",
            soundResId = R.raw.dog_bark,
            imageResId = R.drawable.img_dog,
            displayName = "Собака"
        ),
        AnimalItem(
            id = "cat",
            soundResId = R.raw.cat_meow,
            imageResId = R.drawable.img_cat,
            displayName = "Кошка"
        ),
        AnimalItem(
            id = "cow",
            soundResId = R.raw.cow_moo,
            imageResId = R.drawable.img_cow,
            displayName = "Корова"
        ),
        AnimalItem(
            id = "frog",
            soundResId = R.raw.frog_croak,
            imageResId = R.drawable.img_frog,
            displayName = "Лягушка"
        ),
        AnimalItem(
            id = "rooster",
            soundResId = R.raw.rooster_crow,
            imageResId = R.drawable.img_rooster,
            displayName = "Петух"
        ),
        AnimalItem(
            id = "sheep",
            soundResId = R.raw.sheep_baa,
            imageResId = R.drawable.img_sheep,
            displayName = "Овца"
        )
    )

    private val itemsById: Map<String, AnimalItem> = items.associateBy { it.id }

    val ids: List<String> = items.map { it.id }

    fun byId(id: String): AnimalItem? = itemsById[id]
}
