package com.gymbro.app.data.api

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

object ApiClient {
    private const val BASE_URL = "https://finalgym.vercel.app"
    private const val PREF_NAME = "secure_prefs"
    private const val JWT_TOKEN_KEY = "jwt_token"
    private const val CACHE_SIZE = 10 * 1024 * 1024L // 10 MB

    private var apiService: ApiService? = null

    fun getApiService(context: Context): ApiService {
        return apiService ?: synchronized(this) {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            val sharedPreferences = EncryptedSharedPreferences.create(
                context,
                PREF_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )

            val cacheDir = File(context.cacheDir, "http_cache")
            val cache = Cache(cacheDir, CACHE_SIZE)

            val authInterceptor = Interceptor { chain ->
                val token = sharedPreferences.getString(JWT_TOKEN_KEY, null)
                val requestBuilder = chain.request().newBuilder()
                if (token != null) {
                    requestBuilder.addHeader("Authorization", "Bearer $token")
                }
                chain.proceed(requestBuilder.build())
            }

            val cacheInterceptor = Interceptor { chain ->
                val request = chain.request()
                try {
                    chain.proceed(request)
                } catch (e: Exception) {
                    // Show toast on main thread
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(context, "You're offline. Showing last saved data.", Toast.LENGTH_SHORT).show()
                    }

                    val cacheRequest = request.newBuilder()
                        .cacheControl(CacheControl.FORCE_CACHE)
                        .build()
                    chain.proceed(cacheRequest)
                }
            }

            val client = OkHttpClient.Builder()
                .cache(cache)
                .addInterceptor(authInterceptor)
                .addInterceptor(cacheInterceptor)
                .build()

            val retrofit = Retrofit.Builder()
                .baseUrl(BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .client(client)
                .build()

            retrofit.create(ApiService::class.java).also { apiService = it }
        }
    }
}
