package com.casco.kettle.storage

actual open class IOException actual constructor(
    message: String?,
) : Exception(message)

/** Nothing on iOS throws one: a file the sandbox refuses is an [IOException] there. */
actual open class SecurityException actual constructor(
    message: String?,
) : RuntimeException(message)
