package com.spyvpn.android.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Subscription(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val autoUpdateEnabled: Boolean = true,
    val updateIntervalHours: Int = 12,
    val lastUpdatedAt: Long = 0L,
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireTimestampSec: Long = 0L,
    val profileCount: Int = 0
) {
    val usedBytes: Long get() = uploadBytes + downloadBytes
    val hasTrafficLimit: Boolean get() = totalBytes > 0L
}
