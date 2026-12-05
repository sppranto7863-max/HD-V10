package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Finds the installed Quotex app by its label (package name can differ between builds),
 * and opens it. Falls back to the Quotex website if the app is not installed.
 */
object QuotexLauncher {

    fun findLaunchIntent(context: Context): Intent? {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = pm.queryIntentActivities(main, 0).firstOrNull {
            it.loadLabel(pm).toString().contains("quotex", ignoreCase = true) ||
                it.activityInfo.packageName.contains("quotex", ignoreCase = true)
        } ?: return null
        return pm.getLaunchIntentForPackage(match.activityInfo.packageName)
    }

    /** Returns true if the native app was opened, false if the website fallback was used. */
    fun open(context: Context): Boolean {
        val intent = findLaunchIntent(context)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } else {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://qxbroker.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            false
        }
    }
}
