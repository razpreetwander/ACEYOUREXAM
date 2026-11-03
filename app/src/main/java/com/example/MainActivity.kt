package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.MainAppScreen
import com.example.ui.theme.AceYourExamTheme

class MainActivity : ComponentActivity() {
  private var appRepository: AppRepository? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val repository = AppRepository(applicationContext)
    appRepository = repository
    val navigateTo = intent?.getStringExtra("navigate_to")
    setContent {
      AceYourExamTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
          MainAppScreen(repository = repository, initialDestination = navigateTo)
        }
      }
    }
    // Defer heavy I/O and AdMob initialization off the UI startup path
    window.decorView.post {
      Thread {
        try {
          val wasmCache = java.io.File(cacheDir, "WebView/Default/HTTP Cache/Code Cache/wasm")
          if (!wasmCache.exists()) wasmCache.mkdirs()
          val jsCache = java.io.File(cacheDir, "WebView/Default/HTTP Cache/Code Cache/js")
          if (!jsCache.exists()) jsCache.mkdirs()
        } catch (_: Throwable) {}
      }.start()
      try {
        com.example.util.AdMobManager.initialize(application)
      } catch (e: Throwable) {
        android.util.Log.w("MainActivity", "AdMob init warning: ${e.message}")
      }
    }
  }

  override fun onResume() {
    super.onResume()
    appRepository?.onAppForegrounded()
    appRepository?.setUserOnlineStatus(true)
  }

  override fun onPause() {
    super.onPause()
    appRepository?.onAppBackgrounded()
  }

  override fun onStop() {
    super.onStop()
    appRepository?.onAppBackgrounded()
    appRepository?.setUserOnlineStatus(false)
  }
}
