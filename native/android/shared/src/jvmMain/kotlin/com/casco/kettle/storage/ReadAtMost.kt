package com.casco.kettle.storage

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * This stream's bytes, or null once it holds more than [limit]: a file too large to take is never held
 * whole, whatever size its provider reported.
 */
fun InputStream.readAtMost(limit: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val read = read(buffer)
        if (read < 0) return out.toByteArray()
        if (out.size() + read > limit) return null
        out.write(buffer, 0, read)
    }
}
