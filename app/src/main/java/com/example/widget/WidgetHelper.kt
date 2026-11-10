package com.example.widget

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.example.MainActivity
import java.util.Locale

object WidgetHelper {
    const val PREFS_NAME = "ace_your_exam_prefs"
    const val ACTION_PIN_SUCCESS = "com.example.widget.ACTION_PIN_SUCCESS"
    const val ACTION_WIDGET_CLICK = "com.example.widget.ACTION_WIDGET_CLICK"
    const val ACTION_FOCUS_CLICK = "com.example.widget.ACTION_FOCUS_CLICK"
    const val ACTION_QUICK_CHECKIN = "com.example.widget.ACTION_QUICK_CHECKIN"

    data class WidgetData(
        val userName: String,
        val userGoal: String,
        val streak: Int,
        val diamonds: Int,
        val todayFocusMinutes: Int,
        val subtitleWide: String,
        val subtitleSquare: String,
        val isTodayCompleted: Boolean
    )

    fun getWidgetData(context: Context): WidgetData {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val activeUid = (prefs.getString("local_user_uid", "1") ?: "1").trim().ifEmpty { "1" }
        val userName = prefs.getString("user_name", "Aman Deep") ?: "Aman Deep"
        val userGoal = prefs.getString("user_goal", "UPSC") ?: "UPSC"
        val streak = prefs.getInt(
            "streak_count_$activeUid",
            prefs.getInt("${activeUid}_streak_count", prefs.getInt("user_streak", 1))
        ).coerceAtLeast(1)
        val isGuest = prefs.getBoolean("is_guest_mode", true)
        val activeEmail = (prefs.getString("google_signed_in_email", null)
            ?: prefs.getString("user_email", null)
            ?: prefs.getString("last_access_control_email", null)
            ?: "").trim().lowercase(Locale.ROOT)
        val diamonds = if (isGuest) {
            prefs.getInt("user_diamonds", 0)
        } else {
            val byEmail = if (activeEmail.isNotBlank() && activeEmail.contains("@")) {
                prefs.getInt("diamonds_int_email_$activeEmail", -1)
            } else -1
            val byUid = prefs.getInt("diamonds_int_uid_$activeUid", -1)
            maxOf(0, byEmail, byUid, prefs.getInt("user_diamonds", 0))
        }
        val todayFocusMinutes = prefs.getInt("today_focus_minutes", 45)
        val isTodayCompleted = prefs.getBoolean("today_checked_in", true)

        val wideQuote = when {
            streak >= 70 -> "It's a bird, it's a plane!\nIT'S REX!"
            streak >= 50 -> "Cosmic speed unlocked!\nRex is unstoppable!"
            streak >= 30 -> "Super Dino charged!\nCruising to victory!"
            streak >= 14 -> "Skateboard blazing!\nDodging every meteor!"
            streak >= 7 -> "Fire power active!\nRex is flying high!"
            streak >= 4 -> "Level 4 reached!\nMama, watch me fly!"
            else -> "Day 1 ignited!\nRex is awakening!"
        }

        val squareQuote = when {
            streak <= 4 -> "Mama, help"
            streak <= 10 -> "Fossil reviving..."
            streak <= 25 -> "Rex is heating up!"
            streak <= 60 -> "Rocket Dino active!"
            else -> "Rex in orbit! 🚀"
        }

        return WidgetData(
            userName = userName,
            userGoal = userGoal,
            streak = streak,
            diamonds = diamonds,
            todayFocusMinutes = todayFocusMinutes,
            subtitleWide = wideQuote,
            subtitleSquare = squareQuote,
            isTodayCompleted = isTodayCompleted
        )
    }

    fun updateAllWidgets(context: Context) {
        try {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return

            // 1. Update Wide Streak Widgets
            val wideComponent = ComponentName(context, DinoWideStreakWidgetProvider::class.java)
            val wideIds = appWidgetManager.getAppWidgetIds(wideComponent)
            if (wideIds.isNotEmpty()) {
                val intent = Intent(context, DinoWideStreakWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, wideIds)
                }
                context.sendBroadcast(intent)
            }

            // 2. Update Square Streak Widgets
            val squareComponent = ComponentName(context, DinoSquareStreakWidgetProvider::class.java)
            val squareIds = appWidgetManager.getAppWidgetIds(squareComponent)
            if (squareIds.isNotEmpty()) {
                val intent = Intent(context, DinoSquareStreakWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, squareIds)
                }
                context.sendBroadcast(intent)
            }
        } catch (_: Exception) {}
    }

    fun getWidgetCount(context: Context, providerClass: Class<*>): Int {
        return try {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return 0
            val provider = ComponentName(context, providerClass)
            appWidgetManager.getAppWidgetIds(provider).size
        } catch (_: Exception) {
            0
        }
    }

    fun isWidgetAdded(context: Context, providerClass: Class<*>): Boolean {
        return getWidgetCount(context, providerClass) > 0
    }

    fun isPinningSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            return appWidgetManager?.isRequestPinAppWidgetSupported == true
        }
        return false
    }

    private fun unwrapActivityContext(context: Context): Context {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return context
    }

    fun openHomeScreenShortcutSettings(context: Context) {
        val pkg = context.packageName
        val manufacturer = Build.MANUFACTURER.lowercase(Locale.US)
        try {
            when {
                manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> {
                    val miuiIntent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                        setClassName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.permissions.PermissionsEditorActivity"
                        )
                        putExtra("extra_pkgname", pkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(miuiIntent)
                    return
                }
                manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> {
                    val vivoIntent = Intent().apply {
                        setClassName(
                            "com.iqoo.secure",
                            "com.iqoo.secure.ui.phoneoptimize.FloatWindowManager"
                        )
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(vivoIntent)
                    return
                }
            }
        } catch (_: Exception) {}

        try {
            val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", pkg, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "Open Phone Settings -> Apps -> AceYourExam -> Permissions", Toast.LENGTH_LONG).show()
        }
    }

    fun pinWidget(context: Context, providerClass: Class<*>): Boolean {
        val activeContext = unwrapActivityContext(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(activeContext)
                ?: activeContext.getSystemService(AppWidgetManager::class.java)
                ?: return false
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                val providerComponent = ComponentName(activeContext, providerClass)
                val friendlyName = if (providerClass == DinoWideStreakWidgetProvider::class.java) {
                    "Rex Astronaut Streak Widget"
                } else {
                    "Desert Fossil Streak Widget"
                }
                val successIntent = Intent(activeContext, WidgetPinReceiver::class.java).apply {
                    action = ACTION_PIN_SUCCESS
                    `package` = activeContext.packageName
                    putExtra("provider_name", friendlyName)
                }

                // System launchers attach EXTRA_APPWIDGET_ID to the callback PendingIntent,
                // so FLAG_MUTABLE on an explicit component Intent is required on Android 12+ (API 31+)
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                }

                val successPendingIntent = PendingIntent.getBroadcast(
                    activeContext,
                    providerClass.name.hashCode(),
                    successIntent,
                    flags
                )

                val previewBundle = try {
                    val remoteViews = if (providerClass == DinoWideStreakWidgetProvider::class.java) {
                        DinoWideStreakWidgetProvider.buildRemoteViews(activeContext)
                    } else {
                        DinoSquareStreakWidgetProvider.buildRemoteViews(activeContext)
                    }
                    Bundle().apply {
                        putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, remoteViews)
                    }
                } catch (_: Exception) {
                    null
                }

                val requested = try {
                    appWidgetManager.requestPinAppWidget(providerComponent, previewBundle, successPendingIntent)
                } catch (_: Exception) {
                    try {
                        appWidgetManager.requestPinAppWidget(providerComponent, null, successPendingIntent)
                    } catch (_: Exception) {
                        false
                    }
                }

                updateAllWidgets(activeContext)
                return requested
            }
        }
        return false
    }

    fun getAppOpenPendingIntent(context: Context, targetScreen: String = "widgets"): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", targetScreen)
        }
        return PendingIntent.getActivity(
            context,
            targetScreen.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
