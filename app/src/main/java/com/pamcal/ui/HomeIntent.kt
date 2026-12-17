package com.pamcal.ui

import android.content.Context
import android.content.Intent

/**
 * The way back to the calendar from outside it: Android's own Home intent, kept to PamCal.
 *
 * Not `Intent(context, HomeActivity::class.java)`. On Android 8.1 an intent that names the
 * activity, sent by an app, is never taken as a Home start: Android made a second calendar in
 * a new task beside the first one (seen 2026-12-16 after Android settings: two HomeActivity
 * records, the new one drawn from nothing 716 ms after the tap, behind a black frame). The Home
 * intent brings the one calendar forward, clears the screens above it (singleTask), and hands
 * it [Intent.CATEGORY_HOME], which takes it back to rest as the Home key does.
 */
object HomeIntent {
    fun of(context: Context): Intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .setPackage(context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
