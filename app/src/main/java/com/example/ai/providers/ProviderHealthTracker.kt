package com.example.ai.providers

import com.example.data.local.ProviderUsageDao
import com.example.data.local.ProviderUsageEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class ProviderHealthTracker(
    private val usageDao: ProviderUsageDao? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val map = ConcurrentHashMap<String, ProviderTelemetry>()
    private val _telemetry = MutableStateFlow<Map<String, ProviderTelemetry>>(emptyMap())
    val telemetry: StateFlow<Map<String, ProviderTelemetry>> = _telemetry.asStateFlow()

    init {
        AiProviderId.entries.forEach { provider ->
            map[provider.id] = ProviderTelemetry(providerId = provider.id)
        }
        _telemetry.value = map.toMap()
        if (usageDao != null) {
            scope.launch {
                val persisted = runCatching { usageDao.getAll() }.getOrDefault(emptyList())
                if (persisted.isNotEmpty()) {
                    persisted.forEach { row ->
                        val existing = map[row.providerId] ?: ProviderTelemetry(providerId = row.providerId)
                        map[row.providerId] = existing.copy(
                            totalRequests = row.totalRequests,
                            successCount = row.successCount,
                            failureCount = row.failureCount,
                            rateLimitHits = row.rateLimitHits,
                            totalTokensEstimated = row.totalTokensEstimated,
                            lastLatencyMs = row.lastLatencyMs,
                            lastStatusCode = row.lastStatusCode,
                            lastErrorSummary = row.lastErrorSummary,
                            lastUsedMillis = row.lastUsedMillis
                        )
                    }
                    _telemetry.value = map.toMap()
                }
            }
        }
    }

    fun get(providerId: AiProviderId): ProviderTelemetry =
        map[providerId.id] ?: ProviderTelemetry(providerId = providerId.id)

    fun canAttempt(providerId: AiProviderId, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val current = get(providerId)
        return !current.isInCooldown(nowMillis)
    }

    fun markConfiguredState(providerId: AiProviderId, configured: Boolean) {
        val cur = get(providerId)
        val nextHealth = if (!configured) {
            ProviderHealthState.NOT_CONFIGURED
        } else if (cur.health == ProviderHealthState.NOT_CONFIGURED) {
            ProviderHealthState.READY
        } else {
            cur.health
        }
        updateEntry(cur.copy(health = nextHealth), persist = false)
    }

    fun recordSuccess(
        providerId: AiProviderId,
        latencyMs: Long,
        estimatedTokens: Long = 0L
    ) {
        val cur = get(providerId)
        val now = System.currentTimeMillis()
        val updated = cur.copy(
            health = ProviderHealthState.ACTIVE,
            totalRequests = cur.totalRequests + 1,
            successCount = cur.successCount + 1,
            totalTokensEstimated = cur.totalTokensEstimated + estimatedTokens.coerceAtLeast(0L),
            lastLatencyMs = latencyMs.coerceAtLeast(1L),
            lastStatusCode = 200,
            lastErrorSummary = "",
            lastUsedMillis = now,
            cooldownUntilMillis = 0L
        )
        updateEntry(updated, persist = true)
    }

    fun recordFailure(
        providerId: AiProviderId,
        reason: ProviderFailureReason,
        httpCode: Int,
        errorMessageBn: String,
        latencyMs: Long = 0L
    ) {
        val cur = get(providerId)
        val now = System.currentTimeMillis()
        val isRateLimit = reason == ProviderFailureReason.RATE_LIMITED || reason == ProviderFailureReason.QUOTA_ZERO
        val cooldownMs = when (reason) {
            ProviderFailureReason.RATE_LIMITED -> 60_000L
            ProviderFailureReason.QUOTA_ZERO -> 120_000L
            ProviderFailureReason.APP_CHECK_ERROR -> 45_000L
            else -> 0L
        }
        val nextHealth = when (reason) {
            ProviderFailureReason.RATE_LIMITED,
            ProviderFailureReason.QUOTA_ZERO -> ProviderHealthState.RATE_LIMITED
            ProviderFailureReason.AUTH_ERROR -> ProviderHealthState.UNAUTHENTICATED
            ProviderFailureReason.NO_CREDENTIALS -> ProviderHealthState.NOT_CONFIGURED
            ProviderFailureReason.NETWORK_OFFLINE -> ProviderHealthState.OFFLINE
            ProviderFailureReason.APP_CHECK_ERROR -> ProviderHealthState.COOLDOWN
            else -> ProviderHealthState.DEGRADED
        }
        val updated = cur.copy(
            health = nextHealth,
            totalRequests = cur.totalRequests + 1,
            failureCount = cur.failureCount + 1,
            rateLimitHits = cur.rateLimitHits + if (isRateLimit) 1 else 0,
            lastLatencyMs = latencyMs.coerceAtLeast(0L),
            lastStatusCode = httpCode,
            lastErrorSummary = errorMessageBn.take(180),
            lastUsedMillis = now,
            cooldownUntilMillis = if (cooldownMs > 0L) now + cooldownMs else cur.cooldownUntilMillis
        )
        updateEntry(updated, persist = true)
    }

    fun resetCooldowns() {
        map.keys.forEach { id ->
            val cur = map[id] ?: return@forEach
            val nextHealth = if (cur.health == ProviderHealthState.RATE_LIMITED ||
                cur.health == ProviderHealthState.COOLDOWN ||
                cur.health == ProviderHealthState.OFFLINE
            ) {
                ProviderHealthState.READY
            } else {
                cur.health
            }
            map[id] = cur.copy(
                health = nextHealth,
                cooldownUntilMillis = 0L
            )
        }
        _telemetry.value = map.toMap()
    }

    fun clearAllStats() {
        AiProviderId.entries.forEach { p ->
            map[p.id] = ProviderTelemetry(providerId = p.id)
        }
        _telemetry.value = map.toMap()
        if (usageDao != null) {
            scope.launch { runCatching { usageDao.clearAll() } }
        }
    }

    private fun updateEntry(updated: ProviderTelemetry, persist: Boolean) {
        map[updated.providerId] = updated
        _telemetry.value = map.toMap()
        if (persist && usageDao != null) {
            scope.launch {
                runCatching {
                    usageDao.upsert(
                        ProviderUsageEntity(
                            providerId = updated.providerId,
                            totalRequests = updated.totalRequests,
                            successCount = updated.successCount,
                            failureCount = updated.failureCount,
                            rateLimitHits = updated.rateLimitHits,
                            totalTokensEstimated = updated.totalTokensEstimated,
                            lastLatencyMs = updated.lastLatencyMs,
                            lastStatusCode = updated.lastStatusCode,
                            lastErrorSummary = updated.lastErrorSummary,
                            lastUsedMillis = updated.lastUsedMillis
                        )
                    )
                }
            }
        }
    }

    companion object {
        fun estimateTokens(text: String): Long =
            if (text.isBlank()) 0L else maxOf(1L, text.length / 4L)
    }
}
