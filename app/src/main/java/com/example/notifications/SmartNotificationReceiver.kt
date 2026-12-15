package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Receives scheduled daily study/streak alarms and device reboot events,
 * evaluates SmartNotificationEngine cleanly, and reschedules the next window.
 */
class SmartNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context?.applicationContext ?: return
        val action = intent?.action ?: return

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                SmartNotificationScheduler.scheduleAll(ctx)
            }

            SmartNotificationScheduler.ACTION_SMART_NOTIF_SLOT -> {
                val slot = intent.getStringExtra(SmartNotificationScheduler.EXTRA_SLOT)
                    ?: SmartNotificationEngine.SLOT_MIDDAY
                val pendingResult = goAsync()
                Thread {
                    try {
                        SmartNotificationEngine.handleScheduledSlot(ctx, slot)
                        SmartNotificationScheduler.rescheduleSlotForTomorrow(ctx, slot)
                    } catch (_: Throwable) {
                    } finally {
                        pendingResult.finish()
                    }
                }.start()
            }
        }
    }
}

/**
 * Dynamically registers a lightweight process-scoped battery observer on ApplicationContext
 * so 15% / 5% / 1% / full-charge Dino nudges fire cleanly without deprecated background broadcasts.
 */
object BatteryEventObserver {
    private val isRegistered = AtomicBoolean(false)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val ctx = context?.applicationContext ?: return
            val act = intent?.action ?: return
            if (act == Intent.ACTION_BATTERY_CHANGED || act == Intent.ACTION_POWER_CONNECTED) {
                val batIntent = if (act == Intent.ACTION_BATTERY_CHANGED) {
                    intent
                } else {
                    ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                } ?: return
                val level = batIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = batIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (level < 0 || scale <= 0) return
                val pct = (level * 100) / scale
                val status = batIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                Thread {
                    try {
                        SmartNotificationEngine.handleBatteryStateChanged(ctx, pct, charging)
                    } catch (_: Throwable) {}
                }.start()
            }
        }
    }

    fun register(context: Context) {
        if (!isRegistered.compareAndSet(false, true)) return
        try {
            val appCtx = context.applicationContext
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
            }
            appCtx.registerReceiver(receiver, filter)
        } catch (_: Throwable) {
            isRegistered.set(false)
        }
    }
}
