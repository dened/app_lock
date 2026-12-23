package com.applock.pixel.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Centralized wrapper around Firebase Analytics and Firebase Crashlytics.
 * All calls are guarded with [runCatching] so diagnostics never crash the app or unit tests.
 */
object AppDiagnostics {

    private const val TAG = "AppDiagnostics"
    private const val MAX_EVENT_NAME_LEN = 40
    private const val MAX_PARAM_KEY_LEN = 40
    private const val MAX_PARAM_VAL_LEN = 100

    @Volatile
    private var analytics: FirebaseAnalytics? = null

    @Volatile
    private var crashlytics: FirebaseCrashlytics? = null

    fun init(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            FirebaseAnalytics.getInstance(appContext).also {
                it.setAnalyticsCollectionEnabled(true)
                analytics = it
            }
        }.onFailure { error ->
            Log.w(TAG, "Failed to initialize FirebaseAnalytics", error)
        }

        runCatching {
            FirebaseCrashlytics.getInstance().also {
                it.isCrashlyticsCollectionEnabled = true
                it.setCustomKey("build_type", if (com.applock.pixel.BuildConfig.DEBUG) "debug" else "release")
                it.setCustomKey("app_id", com.applock.pixel.BuildConfig.APPLICATION_ID)
                crashlytics = it
            }
        }.onFailure { error ->
            Log.w(TAG, "Failed to initialize FirebaseCrashlytics", error)
        }

        logBreadcrumb("AppDiagnostics initialized")
    }

    fun logBreadcrumb(message: String) {
        Log.d(TAG, message)
        runCatching {
            crashlytics?.log(message)
        }
    }

    fun setKey(key: String, value: String) {
        runCatching {
            crashlytics?.setCustomKey(key, value)
        }
    }

    fun setKey(key: String, value: Boolean) {
        runCatching {
            crashlytics?.setCustomKey(key, value)
        }
    }

    fun setKey(key: String, value: Int) {
        runCatching {
            crashlytics?.setCustomKey(key, value)
        }
    }

    fun logEvent(name: String, params: Map<String, Any?> = emptyMap()) {
        val safeName = name.take(MAX_EVENT_NAME_LEN)
        runCatching {
            val bundle = Bundle().apply {
                params.forEach { (rawKey, rawVal) ->
                    if (rawVal == null) return@forEach
                    val key = rawKey.take(MAX_PARAM_KEY_LEN)
                    when (rawVal) {
                        is String -> putString(key, rawVal.take(MAX_PARAM_VAL_LEN))
                        is Int -> putLong(key, rawVal.toLong())
                        is Long -> putLong(key, rawVal)
                        is Double -> putDouble(key, rawVal)
                        is Float -> putDouble(key, rawVal.toDouble())
                        is Boolean -> putString(key, rawVal.toString())
                        else -> putString(key, rawVal.toString().take(MAX_PARAM_VAL_LEN))
                    }
                }
            }
            analytics?.logEvent(safeName, bundle)
        }
        val summary = if (params.isEmpty()) "" else " $params"
        logBreadcrumb("event:$safeName$summary")
    }

    fun recordNonFatal(
        tag: String,
        throwable: Throwable,
        context: Map<String, String> = emptyMap()
    ) {
        Log.e(TAG, "Non-fatal [$tag]: ${throwable.message}", throwable)
        runCatching {
            crashlytics?.let { cr ->
                context.forEach { (k, v) -> cr.setCustomKey(k, v) }
                cr.log("non_fatal[$tag]: ${throwable.javaClass.simpleName}: ${throwable.message}")
                cr.recordException(throwable)
            }
        }
    }
}
