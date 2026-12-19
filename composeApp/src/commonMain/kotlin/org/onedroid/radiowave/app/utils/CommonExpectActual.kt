package org.onedroid.radiowave.app.utils

expect fun shareLink(url: String)

expect fun closeAppNow()

expect fun scheduleSleepTimer(minutes: Int)

expect fun cancelSleepTimer()

expect fun getSleepTimerRemainingMillis(): Long
