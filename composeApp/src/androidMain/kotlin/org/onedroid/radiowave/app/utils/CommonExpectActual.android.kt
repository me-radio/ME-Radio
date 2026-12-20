package org.onedroid.radiowave.app.utils

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock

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

private const val SLEEP_TIMER_REQUEST_CODE = 7419
private const val SLEEP_TIMER_ACTION = "org.onedroid.radiowave.action.SLEEP_TIMER_FINISHED"
private const val SLEEP_TIMER_PREFS = "me_radio_sleep_timer"
private const val SLEEP_TIMER_END_KEY = "end_time_millis"

actual fun closeAppNow() {
    val activity = activityProvider.invoke()
    val context = activity.applicationContext
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarmManager.cancel(sleepTimerPendingIntent(context))
    context.stopService(Intent(context, org.onedroid.radiowave.app.player.RadioPlaybackService::class.java))
    context.stopService(Intent(context, org.onedroid.radiowave.app.speech.NewsPlaybackService::class.java))
    activity.finishAndRemoveTask()

    // MediaSession controllers can keep the process alive after the activity
    // and started services are stopped. This explicit exit is only used after
    // the user chooses "Close app".
    android.os.Process.killProcess(android.os.Process.myPid())
}

actual fun scheduleSleepTimer(minutes: Int) {
    require(minutes > 0) { "Sleep timer duration must be positive" }
    val activity = activityProvider.invoke()
    val context = activity.applicationContext
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pendingIntent = sleepTimerPendingIntent(context)
    // Use an exact wall-clock alarm so Doze cannot delay timer expiry.
    // setAndAllowWhileIdle() is inexact and may fire after the countdown reaches zero.
    val triggerAt = System.currentTimeMillis() + minutes * 60_000L
    context.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putLong(SLEEP_TIMER_END_KEY, triggerAt)
        .apply()

    val showIntent = PendingIntent.getActivity(
        context,
        SLEEP_TIMER_REQUEST_CODE + 1,
        Intent(context, org.onedroid.radiowave.MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or (
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE
            } else 0
        )
    )
    // Android 12+ may deny exact alarms unless the user has granted
    // the special Alarms & reminders access. Never let that permission
    // denial crash the app: fall back to an idle-allowed inexact alarm.
    val canUseExactAlarm =
        android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()

    if (canUseExactAlarm) {
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAt, showIntent),
                pendingIntent
            )
        } catch (_: SecurityException) {
            scheduleInexactSleepAlarm(alarmManager, minutes, pendingIntent)
        }
    } else {
        scheduleInexactSleepAlarm(alarmManager, minutes, pendingIntent)
    }
}

actual fun cancelSleepTimer() {
    val activity = activityProvider.invoke()
    val context = activity.applicationContext
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pendingIntent = sleepTimerPendingIntent(context)
    alarmManager.cancel(pendingIntent)
    pendingIntent.cancel()
    context.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
        .edit()
        .remove(SLEEP_TIMER_END_KEY)
        .apply()
}

actual fun getSleepTimerRemainingMillis(): Long {
    val activity = activityProvider.invoke()
    val prefs = activity.applicationContext.getSharedPreferences(SLEEP_TIMER_PREFS, Context.MODE_PRIVATE)
    val endTime = prefs.getLong(SLEEP_TIMER_END_KEY, 0L)
    val remaining = (endTime - System.currentTimeMillis()).coerceAtLeast(0L)
    if (remaining == 0L && endTime != 0L) {
        prefs.edit().remove(SLEEP_TIMER_END_KEY).apply()
    }
    return remaining
}

private fun scheduleInexactSleepAlarm(
    alarmManager: AlarmManager,
    minutes: Int,
    pendingIntent: PendingIntent
) {
    val triggerAtElapsed = SystemClock.elapsedRealtime() + minutes * 60_000L
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtElapsed,
            pendingIntent
        )
    } else {
        alarmManager.set(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtElapsed,
            pendingIntent
        )
    }
}

private fun sleepTimerPendingIntent(context: Context): PendingIntent {
    val intent = Intent(context, org.onedroid.radiowave.app.player.SleepTimerReceiver::class.java)
        .setAction(SLEEP_TIMER_ACTION)
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE
        } else 0
    )
    return PendingIntent.getBroadcast(context, SLEEP_TIMER_REQUEST_CODE, intent, flags)
}
