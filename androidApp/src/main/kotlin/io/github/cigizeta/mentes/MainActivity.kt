package io.github.cigizeta.mentes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.cigizeta.mentes.settings.KeystoreTokenStore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tokenStore = KeystoreTokenStore(applicationContext)
        setContent { App(tokenStore) }
    }
}
