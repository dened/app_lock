package com.applock.pixel.domain.profile

import com.applock.pixel.data.ChallengeType
import java.util.UUID

object ProfilePresets {

    const val DEFAULT_PROFILE_ID = "default_simple_15m"

    fun createDefaultProfile(nowMillis: Long = System.currentTimeMillis()): LockProfile =
        LockProfile(
            id = DEFAULT_PROFILE_ID,
            name = "Классический (15 мин)",
            mode = ProfileMode.SIMPLE,
            stages = listOf(
                LockStage(
                    id = "${DEFAULT_PROFILE_ID}_stage_0",
                    orderIndex = 0,
                    intervalMinutes = 15,
                    repeatCount = LockStage.INFINITE_REPEAT,
                    gameSelector = GameSelector.Fixed(ChallengeType.MATH)
                )
            ),
            finalAction = FinalAction.PARENT_LOCK,
            resetPolicy = ResetPolicy.Daily(resetHour = 0),
            isActive = true,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )

    fun softStart(nowMillis: Long = System.currentTimeMillis()): LockProfile {
        val id = UUID.randomUUID().toString()
        return LockProfile(
            id = id,
            name = "Мягкий старт",
            mode = ProfileMode.SCENARIO,
            stages = listOf(
                LockStage(
                    id = "${id}_0",
                    orderIndex = 0,
                    intervalMinutes = 15,
                    repeatCount = 1,
                    gameSelector = GameSelector.Fixed(ChallengeType.MEMORY)
                ),
                LockStage(
                    id = "${id}_1",
                    orderIndex = 1,
                    intervalMinutes = 10,
                    repeatCount = 1,
                    gameSelector = GameSelector.Weighted(
                        mapOf(
                            ChallengeType.MEMORY to 50,
                            ChallengeType.MATH to 50
                        )
                    )
                ),
                LockStage(
                    id = "${id}_2",
                    orderIndex = 2,
                    intervalMinutes = 3,
                    repeatCount = 5,
                    gameSelector = GameSelector.Fixed(ChallengeType.MATH)
                )
            ),
            finalAction = FinalAction.PARENT_LOCK,
            resetPolicy = ResetPolicy.Daily(resetHour = 0),
            isActive = false,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    fun decreasingInterval(nowMillis: Long = System.currentTimeMillis()): LockProfile {
        val id = UUID.randomUUID().toString()
        return LockProfile(
            id = id,
            name = "Убывающий интервал",
            mode = ProfileMode.SCENARIO,
            stages = listOf(
                LockStage(
                    id = "${id}_0",
                    orderIndex = 0,
                    intervalMinutes = 10,
                    repeatCount = 1,
                    gameSelector = GameSelector.Fixed(ChallengeType.MEMORY)
                ),
                LockStage(
                    id = "${id}_1",
                    orderIndex = 1,
                    intervalMinutes = 7,
                    repeatCount = 1,
                    gameSelector = GameSelector.Weighted(
                        mapOf(
                            ChallengeType.MEMORY to 50,
                            ChallengeType.MATH to 50
                        )
                    )
                ),
                LockStage(
                    id = "${id}_2",
                    orderIndex = 2,
                    intervalMinutes = 5,
                    repeatCount = 2,
                    gameSelector = GameSelector.Fixed(ChallengeType.MATH)
                )
            ),
            finalAction = FinalAction.PARENT_LOCK,
            resetPolicy = ResetPolicy.Daily(resetHour = 0),
            isActive = false,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    fun mathOnly(nowMillis: Long = System.currentTimeMillis()): LockProfile {
        val id = UUID.randomUUID().toString()
        return LockProfile(
            id = id,
            name = "Только арифметика",
            mode = ProfileMode.SIMPLE,
            stages = listOf(
                LockStage(
                    id = "${id}_0",
                    orderIndex = 0,
                    intervalMinutes = 10,
                    repeatCount = LockStage.INFINITE_REPEAT,
                    gameSelector = GameSelector.Fixed(ChallengeType.MATH)
                )
            ),
            finalAction = FinalAction.PARENT_LOCK,
            resetPolicy = ResetPolicy.Daily(resetHour = 0),
            isActive = false,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
    }
}
