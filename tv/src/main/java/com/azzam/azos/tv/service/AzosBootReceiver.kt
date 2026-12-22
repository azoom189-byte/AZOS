package com.azzam.azos.tv.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.azzam.azos.tv.TvMainActivity
import com.azzam.azos.tv.data.AzosRuntime

class AzosBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AzosRuntime.init(context.applicationContext)
            if (AzosRuntime.config.value.overrideSystemHome) {
                val launch = Intent(context, TvMainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { context.startActivity(launch) }
            }
        }
    }
}
