package com.gymbro.app.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface ApiService {
    @POST("api/auth/google")
    suspend fun googleAuth(@Body request: GoogleAuthRequest): GoogleAuthResponse

    @GET("api/dashboard")
    suspend fun getDashboard(): Any // Replace Any with a proper data class later
}
