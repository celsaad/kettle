package com.casco.kettle.shell.support

import com.casco.kettle.domain.SupporterState

/** `supporter.json`, as a boundary Support's test can fake. Native is its only writer from M4 (#188). */
interface SupporterFile {
    /** Never throws: a missing, unreadable or refused file is the empty state. */
    fun read(): SupporterState

    /** Whether the write landed, so a tip that won't survive a restart can say so. */
    fun write(state: SupporterState): Boolean
}
