package com.h4control.effects

// The app's effect code is plain Kotlin but uses a few JVM names. On JS they resolve here
// (same package wins over default imports); on Android this file is not compiled at all.
// JS runs on one thread, so the annotations can be no-ops.

annotation class Volatile
annotation class Synchronized

object System {
    fun currentTimeMillis(): Long = kotlin.js.Date.now().toLong()
    fun identityHashCode(o: Any?): Int = o.hashCode()
}
