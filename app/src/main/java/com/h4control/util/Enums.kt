package com.h4control.util

/** The enum constant called [name], or null when there is none (stored names from older versions). */
inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
    if (name == null) null else enumValues<T>().firstOrNull { it.name == name }
