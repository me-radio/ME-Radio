package org.onedroid.radiowave.app.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

actual fun shareLink(url: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, url)
        type = "text/plain"
    }
    val shareIntent = Intent.createChooser(sendIntent, "Share Stream Link")
    activityProvider.invoke().startActivity(shareIntent)
}

private var activityProvider: () -> Activity = {
    throw IllegalArgumentException("Error")
}

fun setActivityProvider(provider: () -> Activity) {
    activityProvider = provider
}

private const val SLEEP_TIMER_PREFS = "me_radio_sleep_timer"
private const val SLEEP_TIMER_END_KEY = "end_time_millis"

private val sleepTimerHandler = Handler(Looper.getMainLooper())
private var sleepTimerRunnable: Runnable? = null

private fun clearSleepTimerCallback() {
    sleepTimerRunnable?.let(sleepTimerHandler::removeCallbacks)
    sleepTimerRunnable = null
}

private fun finishSleepTimer(context: Context) {
    context.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .remove(SLEEP_TIMER_END_KEY)
        .apply()

    context.stopService(Intent(context, org.onedroid.radiowave.app.player.RadioPlaybackService::class.java))
    context.stopService(Intent(context, org.onedroid.radiowave.app.speech.NewsPlaybackService::class.java))

    val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    activityManager.appTasks.forEach { task ->
        runCatching { task.finishAndRemoveTask() }
    }

    // Stop the process after both playback services and app tasks are closed.
    android.os.Process.killProcess(android.os.Process.myPid())
}

private fun armSleepTimer(context: Context, endTimeMillis: Long) {
    clearSleepTimerCallback()
    val delayMillis = (endTimeMillis - System.currentTimeMillis()).coerceAtLeast(0L)
    sleepTimerRunnable = Runnable {
        finishSleepTimer(context.applicationContext)
    }.also { sleepTimerHandler.postDelayed(it, delayMillis) }
}

actual fun closeAppNow() {
    val activity = activityProvider.invoke()
    val context = activity.applicationContext
    clearSleepTimerCallback()
    context.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .remove(SLEEP_TIMER_END_KEY)
        .apply()
    activity.finishAndRemoveTask()
    finishSleepTimer(context)
}

actual fun scheduleSleepTimer(minutes: Int) {
    require(minutes > 0) { "Sleep timer duration must be positive" }
    val context = activityProvider.invoke().applicationContext
    val endTimeMillis = System.currentTimeMillis() + minutes.toLong() * 60_000L

    context.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putLong(SLEEP_TIMER_END_KEY, endTimeMillis)
        .apply()

    // A regular Handler countdown needs no AlarmManager or exact-alarm permission.
    // The saved deadline lets the UI restore the remaining time after recreation.
    armSleepTimer(context, endTimeMillis)
}

actual fun cancelSleepTimer() {
    val context = activityProvider.invoke().applicationContext
    clearSleepTimerCallback()
    context.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .remove(SLEEP_TIMER_END_KEY)
        .apply()
}

actual fun getSleepTimerRemainingMillis(): Long {
    val context = activityProvider.invoke().applicationContext
    val prefs = context.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
    val endTimeMillis = prefs.getLong(SLEEP_TIMER_END_KEY, 0L)
    if (endTimeMillis == 0L) return 0L

    val remainingMillis = endTimeMillis - System.currentTimeMillis()

    // An expired timer may remain in preferences if Android killed the process.
    // Clear it on startup instead of posting a zero-delay callback that closes
    // the app immediately when the user tries to launch it.
    if (remainingMillis <= 0L) {
        clearSleepTimerCallback()
        prefs.edit().remove(SLEEP_TIMER_END_KEY).apply()
        return 0L
    }

    if (sleepTimerRunnable == null) {
        armSleepTimer(context, endTimeMillis)
    }
    return remainingMillis
}
