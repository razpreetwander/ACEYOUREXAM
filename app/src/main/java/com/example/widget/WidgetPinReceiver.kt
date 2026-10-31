package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class WidgetPinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WidgetHelper.ACTION_PIN_SUCCESS) {
            val providerName = intent.getStringExtra("provider_name") ?: "Widget"
            Toast.makeText(
                context,
                "🎉 $providerName added to Home Screen!",
                Toast.LENGTH_SHORT
            ).show()
            WidgetHelper.updateAllWidgets(context)
        }
    }
}
