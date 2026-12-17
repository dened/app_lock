package com.applock.pixel.ui.lock

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import com.applock.pixel.AppLockApplication
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.ChallengeType

class LockActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""
        val lockMode = intent.getStringExtra(EXTRA_LOCK_MODE) ?: MODE_INSTANT
        val challengeTypeName = intent.getStringExtra(EXTRA_CHALLENGE_TYPE) ?: ChallengeType.MATH.name
        val challengeType = runCatching { ChallengeType.valueOf(challengeTypeName) }
            .getOrDefault(ChallengeType.MATH)

        val appLabel = resolveAppLabel(targetPackage)
        val app = application as AppLockApplication

        setContent {
            val settings by app.repository.settingsFlow.collectAsState(initial = AppLockSettings())

            BackHandler {
                goHome()
            }

            MaterialTheme {
                when (lockMode) {
                    MODE_CHALLENGE -> {
                        when (challengeType) {
                            ChallengeType.MATH -> {
                                MathChallengeScreen(
                                    appLabel = appLabel,
                                    maxAddend = settings.mathMaxAddend,
                                    addendCount = settings.mathAddendCount,
                                    requiredCount = settings.mathRequiredCount,
                                    onCompleted = {
                                        app.sessionManager.onChallengeCompleted(targetPackage)
                                        finish()
                                    }
                                )
                            }
                            ChallengeType.MEMORY -> {
                                MemoryChallengeScreen(
                                    appLabel = appLabel,
                                    onCompleted = {
                                        app.sessionManager.onChallengeCompleted(targetPackage)
                                        finish()
                                    }
                                )
                            }
                        }
                    }
                    else -> {
                        BiometricPatternLockScreen(
                            appLabel = appLabel,
                            expectedPatternHash = settings.patternHash,
                            biometricEnabled = settings.biometricEnabled,
                            onUnlocked = {
                                app.sessionManager.markInstantUnlocked(targetPackage)
                                finish()
                            }
                        )
                    }
                }
            }
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        if (pkg.isBlank()) return "Приложение"
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_LOCK_MODE = "extra_lock_mode"
        const val EXTRA_CHALLENGE_TYPE = "extra_challenge_type"

        const val MODE_INSTANT = "mode_instant"
        const val MODE_CHALLENGE = "mode_challenge"
    }
}
