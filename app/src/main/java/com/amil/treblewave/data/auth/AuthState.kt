package com.amil.treblewave.data.auth

sealed interface AuthState {
    data object SignedOut : AuthState

    data class SignedIn(
        val accountName: String,
        val cookie: String,
        val sapisid: String,
        val visitorData: String? = null
    ) : AuthState
}
