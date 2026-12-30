package com.casco.kettle.shell.system

import android.util.Log

/** [ShellLog] on logcat. */
internal val Logcat = ShellLog { tag, message, error -> Log.w(tag, message, error) }
