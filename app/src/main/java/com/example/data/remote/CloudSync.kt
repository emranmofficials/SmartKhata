package com.example.data.remote

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/** Cloud operations used by SmartKhataRepository. */
interface CloudSync {
    val syncStatus: StateFlow<CloudSyncStatus>
    val lastSyncError: StateFlow<String?>
    fun observeConnectivity(): Flow<Boolean>
    suspend fun flushPendingQueue(userId: String): Result<Int>
    suspend fun restoreFromCloud(userId: String): Result<Int>
    fun setOfflineStatus()
}

/**
 * No-op sync backend for builds without google-services.json. Local Room data stays fully usable;
 * pending changes simply remain queued until a Firebase-configured build is installed.
 */
object OfflineCloudSync : CloudSync {
    private const val MESSAGE = "Cloud sync is unavailable in this offline-only build"

    private val _syncStatus = MutableStateFlow(CloudSyncStatus.OFFLINE)
    override val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(MESSAGE)
    override val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    override fun observeConnectivity(): Flow<Boolean> = flowOf(false)

    override suspend fun flushPendingQueue(userId: String): Result<Int> =
        Result.failure(IllegalStateException(MESSAGE))

    override suspend fun restoreFromCloud(userId: String): Result<Int> =
        Result.failure(IllegalStateException(MESSAGE))

    override fun setOfflineStatus() {
        _syncStatus.value = CloudSyncStatus.OFFLINE
    }
}
