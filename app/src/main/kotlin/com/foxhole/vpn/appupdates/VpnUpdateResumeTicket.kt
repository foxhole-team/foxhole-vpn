package com.foxhole.vpn.appupdates

internal data class VpnUpdateResumeTicket(
    val profileId: String,
    val configurationDigest: String,
    val targetVersionCode: Long,
    val createdAtMillis: Long,
)
