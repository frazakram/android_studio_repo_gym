package com.gymbro.app.data.api

data class GoogleAuthRequest(
    val idToken: String
)

data class GoogleAuthResponse(
    val token: String, // The JWT returned by the backend
    val profileComplete: Boolean = false,
    val message: String? = null
)
