package com.applock.pixel.data

import kotlinx.serialization.Serializable

@Serializable
enum class ChallengeType {
    MATH,
    MEMORY,
    WHAT_CHANGED,
    MUSICAL_ANIMALS,
    WHAT_SOUNDED
}

data class ChallengeMetadata(
    val type: ChallengeType,
    val displayName: String,
    val requiresAudio: Boolean,
    val defaultStars: Int,
    val isPlayable: Boolean
)

object ChallengeRegistry {

    private val metadataList: List<ChallengeMetadata> = listOf(
        ChallengeMetadata(
            type = ChallengeType.MATH,
            displayName = "Арифметика",
            requiresAudio = false,
            defaultStars = 3,
            isPlayable = true
        ),
        ChallengeMetadata(
            type = ChallengeType.MEMORY,
            displayName = "Мемо",
            requiresAudio = false,
            defaultStars = 1,
            isPlayable = true
        ),
        ChallengeMetadata(
            type = ChallengeType.WHAT_CHANGED,
            displayName = "Что изменилось?",
            requiresAudio = false,
            defaultStars = 5,
            isPlayable = false
        ),
        ChallengeMetadata(
            type = ChallengeType.MUSICAL_ANIMALS,
            displayName = "Музыкальные зверята",
            requiresAudio = true,
            defaultStars = 5,
            isPlayable = false
        ),
        ChallengeMetadata(
            type = ChallengeType.WHAT_SOUNDED,
            displayName = "Что прозвучало?",
            requiresAudio = true,
            defaultStars = 5,
            isPlayable = false
        )
    )

    private val metadataByType: Map<ChallengeType, ChallengeMetadata> =
        metadataList.associateBy { it.type }

    val all: List<ChallengeMetadata>
        get() = metadataList

    val playable: List<ChallengeType>
        get() = metadataList.filter { it.isPlayable }.map { it.type }

    fun metadata(type: ChallengeType): ChallengeMetadata =
        metadataByType.getValue(type)

    fun displayName(type: ChallengeType): String = metadata(type).displayName

    fun requiresAudio(type: ChallengeType): Boolean = metadata(type).requiresAudio

    fun defaultStars(type: ChallengeType): Int = metadata(type).defaultStars

    fun isPlayable(type: ChallengeType): Boolean = metadata(type).isPlayable
}

val ChallengeType.displayName: String
    get() = ChallengeRegistry.displayName(this)

val ChallengeType.requiresAudio: Boolean
    get() = ChallengeRegistry.requiresAudio(this)

val ChallengeType.defaultStars: Int
    get() = ChallengeRegistry.defaultStars(this)

val ChallengeType.isPlayable: Boolean
    get() = ChallengeRegistry.isPlayable(this)
