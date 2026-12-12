package app.whiteruby.wruby

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val WRUBY_KEY_ALIAS = "wruby_youtube_session_v1"
private const val WRUBY_SESSION_PREF = "youtube_session_ciphertext"
private const val WRUBY_SESSION_IV_PREF = "youtube_session_iv"
private const val YOUTUBE_MUSIC_URL = "https://music.youtube.com/"

internal class WRubyAuthStore(context: Context) {
    private val prefs = context.getSharedPreferences("wruby-auth", Context.MODE_PRIVATE)

    fun saveSession(cookie: String) {
        require(cookie.isNotBlank())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(cookie.toByteArray(StandardCharsets.UTF_8))
        prefs.edit()
            .putString(WRUBY_SESSION_PREF, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(WRUBY_SESSION_IV_PREF, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    fun hasSavedSession(): Boolean = runCatching {
        val encrypted = prefs.getString(WRUBY_SESSION_PREF, null) ?: return false
        val iv = prefs.getString(WRUBY_SESSION_IV_PREF, null) ?: return false
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
        )
        val cookie = String(
            cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)),
            StandardCharsets.UTF_8
        )
        hasYouTubeSessionCookies(cookie)
    }.getOrDefault(false)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(WRUBY_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                WRUBY_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}

private fun hasYouTubeSessionCookies(cookie: String): Boolean {
    val names = cookie.split(';')
        .map { it.trim().substringBefore('=').trim() }
        .toSet()
    return names.contains("SAPISID") ||
        names.contains("__Secure-3PAPISID") ||
        names.contains("__Secure-1PAPISID")
}

@Composable
internal fun WRubyAuthGate(
    showWelcome: Boolean,
    onWelcomeContinue: () -> Unit,
    onAuthenticated: () -> Unit
) {
    var loading by remember { mutableStateOf(false) }
    var message by remember {
        mutableStateOf("Entre com sua conta Google no YouTube Music para continuar.")
    }
    val context = LocalContext.current
    val authStore = remember(context) { WRubyAuthStore(context) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF10131A), Color(0xFF263849), Color(0xFF171923))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (showWelcome) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xEE1B2430))
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text("WRuby", color = Color(0xFFB5EAD7), fontSize = 38.sp)
                    Text(
                        "Sua música começa aqui.",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        "Conecte sua conta do YouTube para continuar. A sessão será armazenada localmente e protegida pelo Android Keystore.",
                        color = Color(0xFFB7C3D1)
                    )
                    Button(onClick = onWelcomeContinue, modifier = Modifier.fillMaxWidth()) {
                        Text("Continuar")
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Conectar YouTube Music", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text(message, color = Color(0xFFB7C3D1))
                if (loading) CircularProgressIndicator()
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { viewContext ->
                        WebView(viewContext).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String) {
                                    super.onPageFinished(view, url)
                                    if (url.startsWith(YOUTUBE_MUSIC_URL)) {
                                        val cookies = CookieManager.getInstance()
                                            .getCookie(YOUTUBE_MUSIC_URL).orEmpty()
                                        if (hasYouTubeSessionCookies(cookies)) {
                                            runCatching { authStore.saveSession(cookies) }
                                                .onSuccess {
                                                    loading = false
                                                    message = "Sessão recebida e armazenada com proteção local."
                                                    onAuthenticated()
                                                }
                                                .onFailure {
                                                    loading = false
                                                    message = "Não foi possível proteger a sessão neste dispositivo."
                                                }
                                        } else {
                                            loading = false
                                            message = "Conclua o login do Google no YouTube Music. A conta ainda não foi reconhecida."
                                        }
                                    }
                                }
                            }
                            CookieManager.getInstance().setAcceptCookie(true)
                            loadUrl(YOUTUBE_MUSIC_URL)
                        }
                    },
                    update = { }
                )
                Text(
                    "O WRuby não solicita sua senha diretamente. A autenticação ocorre na página do Google/YouTube.",
                    color = Color(0xFF8998AA),
                    fontSize = 11.sp
                )
            }
        }
    }
}
