package com.applock.pixel.data.remote

import android.content.Context
import android.os.Build
import android.util.Log
import com.applock.pixel.BuildConfig
import com.applock.pixel.analytics.AppDiagnostics
import com.applock.pixel.data.AppLockRepository
import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.LockProfileRepository
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.service.LockSessionManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Collections

data class RemoteAuthUser(
    val uid: String,
    val email: String?
)

sealed interface RemoteSyncStatus {
    data object NotSignedIn : RemoteSyncStatus
    data object Connecting : RemoteSyncStatus
    data class Synced(val lastSyncMillis: Long) : RemoteSyncStatus
    data class Error(val message: String) : RemoteSyncStatus
}

class FirebaseSyncManager(
    private val context: Context,
    private val appLockRepository: AppLockRepository,
    private val lockProfileRepository: LockProfileRepository,
    private val sessionManager: LockSessionManager,
    private val scope: CoroutineScope
) {
    private val auth: FirebaseAuth? = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    private val firestore: FirebaseFirestore? = runCatching { FirebaseFirestore.getInstance() }.getOrNull()

    private val _authUser = MutableStateFlow<RemoteAuthUser?>(auth?.currentUser?.toRemoteUser())
    val authUser: StateFlow<RemoteAuthUser?> = _authUser.asStateFlow()

    private val _syncStatus = MutableStateFlow<RemoteSyncStatus>(
        if (auth?.currentUser == null) RemoteSyncStatus.NotSignedIn else RemoteSyncStatus.Connecting
    )
    val syncStatus: StateFlow<RemoteSyncStatus> = _syncStatus.asStateFlow()

    private var deviceListener: ListenerRegistration? = null
    private var profilesListener: ListenerRegistration? = null
    private var commandsListener: ListenerRegistration? = null

    private val processingCommandIds: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf())

    @Volatile
    var onRemoteCommand: (suspend (RemoteCommand) -> Result<Unit>)? = null

    @Volatile
    private var currentDeviceId: String? = null

    @Volatile
    private var currentDeviceName: String? = null

    @Volatile
    private var remoteActiveProfileId: String? = null

    @Volatile
    private var latestRemoteProfiles: List<LockProfile>? = null

    @Volatile
    private var hasSeededDeviceDoc = false

    @Volatile
    private var hasSeededProfiles = false

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser?.toRemoteUser()
        _authUser.value = user
        if (user == null) {
            stopListeners()
            _syncStatus.value = RemoteSyncStatus.NotSignedIn
        } else {
            startSyncForUser(user.uid)
        }
    }

    fun start() {
        val firebaseAuth = auth ?: return
        firebaseAuth.addAuthStateListener(authStateListener)
        firebaseAuth.currentUser?.let { user ->
            _authUser.value = user.toRemoteUser()
            startSyncForUser(user.uid)
        }
    }

    suspend fun signIn(email: String, password: String): Result<Unit> {
        val firebaseAuth = auth ?: return Result.failure(
            IllegalStateException("Firebase Auth недоступен")
        )
        return runCatching {
            firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
            Unit
        }
    }

    suspend fun signUp(email: String, password: String): Result<Unit> {
        val firebaseAuth = auth ?: return Result.failure(
            IllegalStateException("Firebase Auth недоступен")
        )
        return runCatching {
            firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).await()
            Unit
        }
    }

    fun signOut() {
        stopListeners()
        auth?.signOut()
        _authUser.value = null
        _syncStatus.value = RemoteSyncStatus.NotSignedIn
    }

    fun syncNow() {
        val uid = auth?.currentUser?.uid ?: return
        startSyncForUser(uid)
    }

    suspend fun pushLockingEnabled(enabled: Boolean) {
        val uid = auth?.currentUser?.uid ?: return
        val db = firestore ?: return
        val deviceId = ensureDeviceId()
        val now = System.currentTimeMillis()
        runCatching {
            db.collection("users").document(uid)
                .collection("devices").document(deviceId)
                .set(
                    mapOf(
                        "lockingEnabled" to enabled,
                        "updatedAt" to now,
                        "lastSeenAt" to now,
                        "updatedBy" to "android"
                    ),
                    SetOptions.merge()
                )
                .await()
            _syncStatus.value = RemoteSyncStatus.Synced(now)
        }.onFailure { error ->
            Log.w(TAG, "Failed to push lockingEnabled", error)
            _syncStatus.value = RemoteSyncStatus.Error(error.localizedMessage ?: "Ошибка синхронизации")
        }
    }

    suspend fun pushDeviceName(name: String) {
        val uid = auth?.currentUser?.uid ?: return
        val db = firestore ?: return
        val deviceId = ensureDeviceId()
        currentDeviceName = name
        val now = System.currentTimeMillis()
        runCatching {
            db.collection("users").document(uid)
                .collection("devices").document(deviceId)
                .set(
                    mapOf(
                        "deviceName" to name,
                        "updatedAt" to now,
                        "lastSeenAt" to now,
                        "updatedBy" to "android"
                    ),
                    SetOptions.merge()
                )
                .await()
            _syncStatus.value = RemoteSyncStatus.Synced(now)
        }.onFailure { error ->
            Log.w(TAG, "Failed to push deviceName", error)
        }
    }

    suspend fun pushProfiles(profiles: List<LockProfile>, activeProfileId: String?) {
        val uid = auth?.currentUser?.uid ?: return
        val db = firestore ?: return
        val deviceId = ensureDeviceId()
        val deviceDocRef = db.collection("users").document(uid)
            .collection("devices").document(deviceId)
        val profilesColRef = deviceDocRef.collection("profiles")
        val now = System.currentTimeMillis()

        runCatching {
            val existingDocs = profilesColRef.get().await()
            val targetIds = profiles.map { it.id }.toSet()
            val batch = db.batch()

            existingDocs.documents.forEach { doc ->
                if (doc.id !in targetIds) {
                    batch.delete(doc.reference)
                }
            }

            profiles.forEach { profile ->
                batch.set(
                    profilesColRef.document(profile.id),
                    RemoteProfileMapper.toMap(profile)
                )
            }

            val resolvedActiveId = activeProfileId
                ?: profiles.firstOrNull { it.isActive }?.id
                ?: profiles.firstOrNull()?.id

            val deviceUpdates = mutableMapOf<String, Any>(
                "updatedAt" to now,
                "lastSeenAt" to now,
                "updatedBy" to "android"
            )
            if (resolvedActiveId != null) {
                remoteActiveProfileId = resolvedActiveId
                deviceUpdates["activeProfileId"] = resolvedActiveId
            }
            batch.set(deviceDocRef, deviceUpdates, SetOptions.merge())
            batch.commit().await()
            _syncStatus.value = RemoteSyncStatus.Synced(now)
        }.onFailure { error ->
            Log.w(TAG, "Failed to push profiles", error)
            _syncStatus.value = RemoteSyncStatus.Error(error.localizedMessage ?: "Ошибка синхронизации")
        }
    }

    suspend fun pushChallengeSession(record: ChallengeSessionRecord) {
        val uid = auth?.currentUser?.uid ?: return
        val db = firestore ?: return
        val deviceId = ensureDeviceId()
        val docId = RemoteStatsMapper.sessionDocId(record)
        runCatching {
            db.collection("users").document(uid)
                .collection("devices").document(deviceId)
                .collection("sessions").document(docId)
                .set(RemoteStatsMapper.toMap(record), SetOptions.merge())
                .await()
        }.onFailure { error ->
            Log.w(TAG, "Failed to push challenge session", error)
        }
    }

    suspend fun clearRemoteStatistics() {
        val uid = auth?.currentUser?.uid ?: return
        val db = firestore ?: return
        val deviceId = ensureDeviceId()
        val sessionsCol = db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .collection("sessions")
        runCatching {
            val docs = sessionsCol.get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }.onFailure { error ->
            Log.w(TAG, "Failed to clear remote statistics", error)
        }
    }

    private suspend fun backfillRecentSessionsIfEmpty(uid: String, deviceId: String) {
        val db = firestore ?: return
        val sessionsCol = db.collection("users").document(uid)
            .collection("devices").document(deviceId)
            .collection("sessions")
        runCatching {
            val existing = sessionsCol.limit(1).get().await()
            if (!existing.isEmpty) return
            val localSessions = appLockRepository.challengeSessionsFlow.first()
                .sortedByDescending { it.startedAt }
                .take(200)
            if (localSessions.isEmpty()) return
            localSessions.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { record ->
                    batch.set(
                        sessionsCol.document(RemoteStatsMapper.sessionDocId(record)),
                        RemoteStatsMapper.toMap(record)
                    )
                }
                batch.commit().await()
            }
        }.onFailure { error ->
            Log.w(TAG, "Failed to backfill challenge sessions", error)
        }
    }

    private fun startSyncForUser(uid: String) {
        val db = firestore ?: return
        stopListeners()
        _syncStatus.value = RemoteSyncStatus.Connecting
        hasSeededDeviceDoc = false
        hasSeededProfiles = false
        remoteActiveProfileId = null
        latestRemoteProfiles = null

        scope.launch {
            val (deviceId, deviceName) = ensureDeviceIdentity()
            val deviceDocRef = db.collection("users").document(uid)
                .collection("devices").document(deviceId)
            val profilesColRef = deviceDocRef.collection("profiles")

            deviceListener = deviceDocRef.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Device listener error", error)
                    _syncStatus.value = RemoteSyncStatus.Error(error.localizedMessage ?: "Ошибка Firestore")
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                scope.launch {
                    if (!snapshot.exists()) {
                        if (!hasSeededDeviceDoc) {
                            hasSeededDeviceDoc = true
                            seedInitialDeviceDoc(uid, deviceId, deviceName)
                        }
                        return@launch
                    }

                    val data = snapshot.data.orEmpty()
                    val remoteLocking = data["lockingEnabled"] as? Boolean
                    if (remoteLocking != null) {
                        val currentSettings = appLockRepository.settingsFlow.first()
                        if (currentSettings.lockingEnabled != remoteLocking) {
                            appLockRepository.setLockingEnabled(remoteLocking, fromRemote = true)
                            AppDiagnostics.logEvent(
                                "remote_locking_applied",
                                mapOf("enabled" to remoteLocking)
                            )
                        }
                    }

                    val remoteName = (data["deviceName"] as? String)?.trim()
                    if (!remoteName.isNullOrEmpty() && remoteName != currentDeviceName) {
                        currentDeviceName = remoteName
                        appLockRepository.setDeviceName(remoteName, fromRemote = true)
                    }

                    val activeId = data["activeProfileId"] as? String
                    if (!activeId.isNullOrBlank()) {
                        val activeChangedInDoc = remoteActiveProfileId != activeId
                        remoteActiveProfileId = activeId
                        val cachedProfiles = latestRemoteProfiles
                        if (activeChangedInDoc && !cachedProfiles.isNullOrEmpty()) {
                            applyRemoteProfiles(cachedProfiles, activeId)
                        }
                    }

                    _syncStatus.value = RemoteSyncStatus.Synced(System.currentTimeMillis())
                }
            }

            backfillRecentSessionsIfEmpty(uid, deviceId)

            profilesListener = profilesColRef.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Profiles listener error", error)
                    _syncStatus.value = RemoteSyncStatus.Error(error.localizedMessage ?: "Ошибка профилей")
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                scope.launch {
                    if (snapshot.isEmpty) {
                        if (!hasSeededProfiles) {
                            hasSeededProfiles = true
                            val localProfiles = lockProfileRepository.getAllProfilesSnapshot()
                            val activeId = localProfiles.firstOrNull { it.isActive }?.id
                                ?: localProfiles.firstOrNull()?.id
                            pushProfiles(localProfiles, activeId)
                        }
                        return@launch
                    }

                    val activeId = remoteActiveProfileId
                    val parsed = snapshot.documents.mapNotNull { doc ->
                        RemoteProfileMapper.fromMap(
                            data = doc.data.orEmpty(),
                            fallbackId = doc.id,
                            activeProfileId = activeId
                        )
                    }
                    if (parsed.isNotEmpty()) {
                        latestRemoteProfiles = parsed
                        applyRemoteProfiles(parsed, activeId)
                        _syncStatus.value = RemoteSyncStatus.Synced(System.currentTimeMillis())
                    }
                }
            }

            val commandsColRef = deviceDocRef.collection("commands")
            commandsListener = commandsColRef
                .whereEqualTo("status", "pending")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Commands listener error", error)
                        return@addSnapshotListener
                    }
                    if (snapshot == null || snapshot.isEmpty) return@addSnapshotListener

                    val docs = snapshot.documents.sortedBy {
                        (it.get("createdAt") as? Number)?.toLong() ?: 0L
                    }
                    scope.launch {
                        for (docSnap in docs) {
                            val docId = docSnap.id
                            if (!processingCommandIds.add(docId)) continue
                            val data = docSnap.data.orEmpty()
                            val command = RemoteCommandMapper.fromMap(data, docId)
                            if (command == null) {
                                markCommandStatus(
                                    docRef = docSnap.reference,
                                    status = "failed",
                                    error = "Некорректный формат команды"
                                )
                                continue
                            }
                            val handler = onRemoteCommand
                            val result = if (handler != null) {
                                withContext(Dispatchers.Main) {
                                    handler(command)
                                }
                            } else {
                                Result.failure(IllegalStateException("Обработчик команд не зарегистрирован"))
                            }
                            result.onSuccess {
                                markCommandStatus(
                                    docRef = docSnap.reference,
                                    status = "executed",
                                    error = null
                                )
                                AppDiagnostics.logEvent(
                                    "remote_command_executed",
                                    mapOf(
                                        "command_id" to command.id,
                                        "command_type" to when (command) {
                                            is RemoteCommand.LaunchGame -> "LAUNCH_GAME:${command.challengeType.name}"
                                            is RemoteCommand.ShowMessage -> "SHOW_MESSAGE"
                                        }
                                    )
                                )
                            }.onFailure { err ->
                                Log.w(TAG, "Failed to execute remote command $docId", err)
                                markCommandStatus(
                                    docRef = docSnap.reference,
                                    status = "failed",
                                    error = err.localizedMessage ?: err.javaClass.simpleName
                                )
                            }
                        }
                    }
                }
        }
    }

    private suspend fun markCommandStatus(
        docRef: com.google.firebase.firestore.DocumentReference,
        status: String,
        error: String?
    ) {
        val updates = mutableMapOf<String, Any>(
            "status" to status,
            "executedAt" to System.currentTimeMillis()
        )
        if (!error.isNullOrBlank()) {
            updates["error"] = error
        }
        runCatching {
            docRef.set(updates, SetOptions.merge()).await()
        }.onFailure { e ->
            Log.w(TAG, "Failed to update command status", e)
        }
    }

    private suspend fun applyRemoteProfiles(
        profiles: List<LockProfile>,
        activeProfileId: String?
    ) {
        val activeChanged = lockProfileRepository.replaceProfilesFromRemote(
            remoteProfiles = profiles,
            requestedActiveProfileId = activeProfileId
        )
        if (activeChanged) {
            sessionManager.onChallengeCompleted()
            AppDiagnostics.logEvent(
                "remote_active_profile_applied",
                mapOf("profile_id" to (activeProfileId ?: ""))
            )
        }
    }

    private suspend fun seedInitialDeviceDoc(
        uid: String,
        deviceId: String,
        deviceName: String
    ) {
        val db = firestore ?: return
        val settings = appLockRepository.settingsFlow.first()
        val localProfiles = lockProfileRepository.getAllProfilesSnapshot()
        val activeId = localProfiles.firstOrNull { it.isActive }?.id
            ?: localProfiles.firstOrNull()?.id
            ?: ""
        val now = System.currentTimeMillis()
        remoteActiveProfileId = activeId

        val deviceData = mapOf(
            "deviceId" to deviceId,
            "deviceName" to deviceName,
            "deviceType" to detectDeviceType(),
            "lockingEnabled" to settings.lockingEnabled,
            "activeProfileId" to activeId,
            "lastSeenAt" to now,
            "updatedAt" to now,
            "updatedBy" to "android",
            "appVersion" to BuildConfig.VERSION_NAME
        )

        runCatching {
            db.collection("users").document(uid)
                .collection("devices").document(deviceId)
                .set(deviceData, SetOptions.merge())
                .await()
            if (localProfiles.isNotEmpty() && !hasSeededProfiles) {
                hasSeededProfiles = true
                pushProfiles(localProfiles, activeId)
            }
            _syncStatus.value = RemoteSyncStatus.Synced(now)
        }.onFailure { error ->
            Log.w(TAG, "Failed to seed initial device doc", error)
            _syncStatus.value = RemoteSyncStatus.Error(error.localizedMessage ?: "Ошибка инициализации")
        }
    }

    private suspend fun ensureDeviceId(): String {
        return ensureDeviceIdentity().first
    }

    private suspend fun ensureDeviceIdentity(): Pair<String, String> {
        val defaultType = detectDeviceType()
        val defaultName = defaultDeviceName()
        val (id, name) = appLockRepository.getOrCreateDeviceIdentity(
            defaultDeviceType = defaultType,
            defaultDeviceName = defaultName
        )
        currentDeviceId = id
        currentDeviceName = name
        return id to name
    }

    private fun detectDeviceType(): String {
        val swDp = context.resources.configuration.smallestScreenWidthDp
        return if (swDp >= 600) "tablet" else "phone"
    }

    private fun defaultDeviceName(): String {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return when {
            model.isEmpty() -> if (detectDeviceType() == "tablet") "Планшет" else "Телефон"
            manufacturer.isNotEmpty() && !model.startsWith(manufacturer, ignoreCase = true) ->
                "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
            else -> model
        }
    }

    private fun stopListeners() {
        deviceListener?.remove()
        deviceListener = null
        profilesListener?.remove()
        profilesListener = null
        commandsListener?.remove()
        commandsListener = null
        processingCommandIds.clear()
    }

    private fun FirebaseUser.toRemoteUser(): RemoteAuthUser = RemoteAuthUser(
        uid = uid,
        email = email
    )

    companion object {
        private const val TAG = "FirebaseSyncManager"
    }
}
