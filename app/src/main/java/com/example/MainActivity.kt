package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.example.data.AppRepository
import com.example.ui.MainAppScreen
import com.example.ui.theme.AceYourExamTheme
import com.example.util.DeepLinkHelper

class MainActivity : ComponentActivity() {
  private var appRepository: AppRepository? = null
  private val deepLinkTestIdState = mutableStateOf<String?>(null)
  private val navigateToState = mutableStateOf<String?>(null)
  private val navigateSeqState = mutableIntStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      try {
        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(throwable)
        val stackTrace = android.util.Log.getStackTraceString(throwable)
        val msg = "FATAL CRASH on thread [${thread.name}]: ${throwable.message}\n$stackTrace"
        android.util.Log.e("AceYourExamCrash", msg)
        val file = java.io.File(getExternalFilesDir(null), "last_crash.txt")
        file.writeText(msg)
        val publicLog = java.io.File("/sdcard/Download/AceYourExam_crash.log")
        publicLog.writeText(msg)
      } catch (_: Throwable) {}
      defaultHandler?.uncaughtException(thread, throwable)
    }
    enableEdgeToEdge()
    val repository = AppRepository(applicationContext)
    appRepository = repository
    try {
      com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().setUserId(uid)
      }
    } catch (_: Throwable) {}
    com.example.util.PlayBillingManager.initialize(applicationContext, repository)
    com.example.data.RemoteConfigManager.initAndFetch()
    com.example.util.NotificationHelper.initChannels(applicationContext)
    com.example.notifications.SmartNotificationScheduler.scheduleAll(applicationContext)
    com.example.notifications.BatteryEventObserver.register(applicationContext)

    // Configure global Coil ImageLoader for fast cached SVG/WebP/GIF rendering on all devices
    try {
      val imageLoader = coil.ImageLoader.Builder(applicationContext)
        .memoryCache {
          coil.memory.MemoryCache.Builder(applicationContext)
            .maxSizePercent(0.18)
            .build()
        }
        .diskCache {
          coil.disk.DiskCache.Builder()
            .directory(java.io.File(cacheDir, "image_cache"))
            .maxSizeBytes(64L * 1024L * 1024L)
            .build()
        }
        .respectCacheHeaders(false)
        .components {
          if (android.os.Build.VERSION.SDK_INT >= 28) {
            add(coil.decode.ImageDecoderDecoder.Factory())
          } else {
            add(coil.decode.GifDecoder.Factory())
          }
          add(coil.decode.VideoFrameDecoder.Factory())
          add(coil.decode.SvgDecoder.Factory())
        }
        .crossfade(false)
        .build()
      coil.Coil.setImageLoader(imageLoader)
    } catch (_: Throwable) {}

    intent?.getStringExtra("navigate_to")?.takeIf { it.isNotBlank() }?.let { dest ->
      navigateToState.value = dest
      navigateSeqState.intValue += 1
    }
    deepLinkTestIdState.value = DeepLinkHelper.extractTestIdFromIntent(intent)
    setContent {
      AceYourExamTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
          MainAppScreen(
            repository = repository,
            initialDestination = navigateToState.value,
            initialDestinationSeq = navigateSeqState.intValue,
            initialTestId = deepLinkTestIdState.value
          )
        }
      }
    }
    // Defer background cache prep off the UI startup path
    window.decorView.post {
      Thread {
        try {
          val wasmCache = java.io.File(cacheDir, "WebView/Default/HTTP Cache/Code Cache/wasm")
          if (!wasmCache.exists()) wasmCache.mkdirs()
          val jsCache = java.io.File(cacheDir, "WebView/Default/HTTP Cache/Code Cache/js")
          if (!jsCache.exists()) jsCache.mkdirs()
        } catch (_: Throwable) {}
      }.start()
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    intent.getStringExtra("navigate_to")?.takeIf { it.isNotBlank() }?.let { dest ->
      navigateToState.value = dest
      navigateSeqState.intValue += 1
    }
    DeepLinkHelper.extractTestIdFromIntent(intent)?.let { id ->
      deepLinkTestIdState.value = id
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
