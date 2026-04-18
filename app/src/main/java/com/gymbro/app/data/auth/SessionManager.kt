package com.gymbro.app.data.auth

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject

class SessionManager(context: Context) {
    companion object {
        private const val PREF_NAME = "secure_prefs"
        private const val JWT_TOKEN_KEY = "jwt_token"
        private const val TERMS_ACCEPTED_KEY = "terms_accepted"
        private const val USER_THEME_KEY = "user_theme"
    }

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val sharedPreferences = EncryptedSharedPreferences.create(
        context,
        PREF_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveToken(token: String) {
        sharedPreferences.edit().putString(JWT_TOKEN_KEY, token).apply()
    }

    fun getToken(): String? {
        return sharedPreferences.getString(JWT_TOKEN_KEY, null)
    }

    fun clearToken() {
        sharedPreferences.edit().remove(JWT_TOKEN_KEY).apply()
    }

    fun setTermsAccepted(accepted: Boolean) {
        sharedPreferences.edit().putBoolean(TERMS_ACCEPTED_KEY, accepted).apply()
    }

    fun areTermsAccepted(): Boolean {
        return sharedPreferences.getBoolean(TERMS_ACCEPTED_KEY, false)
    }

    fun getUserTheme(): String? {
        return sharedPreferences.getString(USER_THEME_KEY, null)
    }

    fun setUserTheme(theme: String?) {
        sharedPreferences.edit().putString(USER_THEME_KEY, theme).apply()
    }

    fun isTokenValid(): Boolean {
        val token = getToken() ?: return false
        return try {
            val parts = token.split(".")
            if (parts.size != 3) return false
            
            val payload = String(Base64.decode(parts[1], Base64.URL_SAFE))
            val jsonObject = JSONObject(payload)
            val exp = jsonObject.optLong("exp") * 1000 // Convert to ms
            exp > System.currentTimeMillis()
        } catch (e: Exception) {
            false
        }
    }
}
