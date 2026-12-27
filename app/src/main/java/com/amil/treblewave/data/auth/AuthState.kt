package com.amil.treblewave.data.auth

data class SavedAccount(
    val id: String,
    val accountName: String,
    val accountHandle: String? = null,
    val avatarUrl: String? = null,
    val cookie: String,
    val sapisid: String,
    val visitorData: String? = null,
    val delegatedSessionId: String? = null,
    val sessionIndex: String = "0",
    val lastUsedAtEpochMs: Long = System.currentTimeMillis()
)

sealed interface AuthState {
    data object SignedOut : AuthState

    data class SignedIn(
        val accountName: String,
        val cookie: String,
        val sapisid: String,
        val visitorData: String? = null,
        val delegatedSessionId: String? = null,
        val sessionIndex: String = "0",
        val accountHandle: String? = null,
        val avatarUrl: String? = null
    ) : AuthState
}
