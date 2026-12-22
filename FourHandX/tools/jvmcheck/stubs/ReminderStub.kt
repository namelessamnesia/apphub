package com.fourhand.app.notify

/** Заглушка напоминаний: считает вызовы вместо AlarmManager. */
object Reminder {
    @Volatile var calls = 0
    fun apply(ctx: android.content.Context, on: Boolean, hour: Int) { calls++ }
}
