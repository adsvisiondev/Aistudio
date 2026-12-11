package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "warp_profiles")
data class WarpProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val protocolId: String,
    val regionId: String,
    val privateKey: String,
    val publicKey: String,
    val peerPublicKey: String,
    val endpointHost: String,
    val endpointPort: Int,
    val addressV4: String,
    val addressV6: String,
    val mtu: Int,
    val jc: Int,
    val jmin: Int,
    val jmax: Int,
    val s1: Int,
    val s2: Int,
    val dohUrl: String,
    val warpClientId: String,
    val licenseKey: String,
    val isActive: Boolean,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "connection_logs")
data class ConnectionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val regionId: String,
    val protocolId: String,
    val endpoint: String,
    val durationSec: Long,
    val bytesTotal: Long,
    val dnsQueriesResolved: Long,
    val startedAtMs: Long
)
