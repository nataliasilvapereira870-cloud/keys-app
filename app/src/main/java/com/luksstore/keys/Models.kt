package com.luksstore.keys // ATENÇÃO AO PACKAGE

data class AppButton(
    val id: String = "",
    val label: String = "",
    val color: String = "#FFC107",
    val script: String = "",
    val backupPaths: String = "",
    val order: Int = 0
)

data class KeyEntry(
    val code: String = "",
    val durationMs: Long = 0L,
    val createdAt: Long = 0L,
    val activatedAt: Long = 0L,
    val expiresAt: Long = 0L,
    val deviceIds: List<String> = emptyList(),
    val maxDevices: Int = 1,
    val active: Boolean = false,
    val revoked: Boolean = false,
    val allowScreenshots: Boolean = false, 
    val usedForInvite: Boolean = false,
    val isBonusKey: Boolean = false // NOVO: Diferencia Keys Grátis de Keys Pagas
)
