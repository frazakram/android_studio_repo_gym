package com.gymbro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.browser.customtabs.CustomTabsIntent
import android.net.Uri
import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.Checkbox
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import android.content.res.Configuration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.webkit.ValueCallback
import androidx.activity.result.contract.ActivityResultContracts
import android.webkit.CookieManager
import androidx.compose.ui.viewinterop.AndroidView
import android.view.ViewGroup
import com.gymbro.app.data.api.ApiClient
import com.gymbro.app.data.api.GoogleAuthRequest
import com.gymbro.app.utils.GoogleAuthHelper
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import com.gymbro.app.data.auth.SessionManager
import com.gymbro.app.ui.theme.GymBroTheme
import com.gymbro.app.utils.MediaPermissionHelper

class MainActivity : ComponentActivity() {
    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var sessionManager: SessionManager
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private lateinit var imagePickerLauncher: ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionManager = SessionManager(this)
        permissionLauncher = MediaPermissionHelper.registerLauncher(this)
        
        imagePickerLauncher = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            fileUploadCallback?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
            fileUploadCallback = null
        }

        enableEdgeToEdge()

        setContent {
            var isLoggedIn by remember { mutableStateOf(sessionManager.isTokenValid()) }
            var showOnboarding by remember { mutableStateOf(false) }

            val handleFileChooser: (ValueCallback<Array<Uri>>) -> Unit = { callback ->
                fileUploadCallback?.onReceiveValue(null)
                fileUploadCallback = callback
                MediaPermissionHelper.requestMediaPermissions(permissionLauncher)
                imagePickerLauncher.launch("image/*")
            }

            val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val userTheme = sessionManager.getUserTheme()
            var isDark by remember { 
                mutableStateOf(userTheme?.let { it == "dark" } ?: systemDark) 
            }

            val toggleTheme = {
                val newDark = !isDark
                isDark = newDark
                sessionManager.setUserTheme(if (newDark) "dark" else "light")
            }

            GymBroTheme(darkTheme = isDark) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        showOnboarding -> {
                            OnboardingScreen(
                                onOnboardingComplete = {
                                    showOnboarding = false
                                    isLoggedIn = true
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        isLoggedIn -> {
                            DashboardScreen(
                                sessionManager = sessionManager,
                                isDark = isDark,
                                onLogout = {
                                    sessionManager.clearToken()
                                    isLoggedIn = false
                                },
                                onUploadClick = {
                                    MediaPermissionHelper.requestMediaPermissions(permissionLauncher)
                                },
                                onShowFileChooser = handleFileChooser,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            LoginScreen(
                                sessionManager = sessionManager,
                                isDark = isDark,
                                onLoginSuccess = { token, profileComplete ->
                                    sessionManager.saveToken(token)
                                    if (profileComplete) {
                                        isLoggedIn = true
                                    } else {
                                        showOnboarding = true
                                    }
                                },
                                onShowFileChooser = handleFileChooser,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoginScreen(
    sessionManager: SessionManager,
    isDark: Boolean,
    onLoginSuccess: (String, Boolean) -> Unit,
    onShowFileChooser: (ValueCallback<Array<Uri>>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loginUrl = "https://finalgym.vercel.app/login"
    
    var termsChecked by remember { mutableStateOf(false) }
    val showTermsCheckbox = !sessionManager.areTermsAccepted()
    var webView: WebView? by remember { mutableStateOf(null) }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val url = request?.url?.toString() ?: ""
                            // Intercept login/logout/google auth and handle it natively
                            if (url.contains("accounts.google.com") || url.contains("/api/auth/google/start")) {
                                if (showTermsCheckbox && !termsChecked) {
                                    Toast.makeText(context, "Please agree to the Terms & Conditions", Toast.LENGTH_SHORT).show()
                                    return true
                                }
                                scope.launch {
                                    val idToken = GoogleAuthHelper.signIn(context)
                                    if (idToken != null) {
                                        try {
                                            val apiService = ApiClient.getApiService(context)
                                            val response = apiService.googleAuth(GoogleAuthRequest(idToken))
                                            
                                            if (!sessionManager.areTermsAccepted()) {
                                                sessionManager.setTermsAccepted(true)
                                            }
                                            onLoginSuccess(response.token, response.profileComplete)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Backend authentication failed", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                return true
                            }
                            return false
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            view?.evaluateJavascript(
                                if (isDark) "document.documentElement.classList.add('dark')"
                                else "document.documentElement.classList.remove('dark')", null
                            )
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?
                        ): Boolean {
                            fileChooserParams?.createIntent()?.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            filePathCallback?.let { onShowFileChooser(it) }
                            return true
                        }
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.userAgentString = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                    loadUrl(loginUrl)
                    webView = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showTermsCheckbox) 48.dp else 0.dp)
        )

        if (showTermsCheckbox) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xFF080C14))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = termsChecked,
                        onCheckedChange = { termsChecked = it }
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    val annotatedString = buildAnnotatedString {
                        withStyle(style = SpanStyle(color = Color.White.copy(alpha = 0.7f))) {
                            append("I agree to the ")
                        }
                        pushStringAnnotation(tag = "URL", annotation = "https://finalgym.vercel.app/terms")
                        withStyle(
                            style = SpanStyle(
                                color = Color(0xFF7C3AED),
                                fontWeight = FontWeight.Bold,
                                textDecoration = TextDecoration.Underline
                            )
                        ) {
                            append("Terms & Conditions")
                        }
                        pop()
                    }

                    ClickableText(
                        text = annotatedString,
                        onClick = { offset ->
                            annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset)
                                .firstOrNull()?.let { annotation ->
                                    val intent = CustomTabsIntent.Builder().build()
                                    intent.launchUrl(context, Uri.parse(annotation.item))
                                }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun OnboardingScreen(
    onOnboardingComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "Onboarding Flow")
        Button(onClick = onOnboardingComplete) {
            Text(text = "Complete Profile")
        }
    }
}

@Composable
fun DashboardScreen(
    sessionManager: SessionManager,
    isDark: Boolean,
    onLogout: () -> Unit,
    onUploadClick: () -> Unit,
    onShowFileChooser: (ValueCallback<Array<Uri>>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val token = sessionManager.getToken()
    val dashboardUrl = "https://finalgym.vercel.app/dashboard"
    var webView: WebView? by remember { mutableStateOf(null) }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString() ?: ""
                        if (url.contains("/logout") || url.contains("/login") || url.contains("accounts.google.com")) {
                            // Clear cookies on logout to ensure session is wiped from WebView
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.removeAllCookies(null)
                            cookieManager.flush()

                            onLogout()
                            return true
                        }
                        return false
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(
                            if (isDark) "document.documentElement.classList.add('dark')"
                            else "document.documentElement.classList.remove('dark')", null
                        )
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowFileChooser(
                        webView: WebView?,
                        filePathCallback: ValueCallback<Array<Uri>>?,
                        fileChooserParams: FileChooserParams?
                    ): Boolean {
                        fileChooserParams?.createIntent()?.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        filePathCallback?.let { onShowFileChooser(it) }
                        return true
                    }
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.userAgentString = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                
                // Inject the JWT token into a cookie so the web app recognizes the session
                token?.let {
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setCookie(dashboardUrl, "session=$it; Path=/; Secure; HttpOnly")
                }
                
                loadUrl(dashboardUrl)
                webView = this
            }
        },
        modifier = modifier.fillMaxSize()
    )
}

@Preview(showBackground = true)
@Composable
fun DashboardPreview() {
    val context = LocalContext.current
    GymBroTheme(darkTheme = false) {
        DashboardScreen(
            sessionManager = SessionManager(context),
            isDark = false,
            onLogout = {},
            onUploadClick = {},
            onShowFileChooser = {}
        )
    }
}
