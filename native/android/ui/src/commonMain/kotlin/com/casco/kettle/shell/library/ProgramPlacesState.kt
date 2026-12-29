package com.casco.kettle.shell.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.casco.kettle.domain.ProgramPlaces
import com.casco.kettle.shell.files.LatestFiles
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * The program's place in the log (#611), for every screen that shows it: Today's card, Program detail
 * and Library's rows (#413), so "Active, week 3" and "In your program" never disagree with Today. Read
 * from the logged sessions, not the raw ones: a session of nothing but zeros is a skipped workout, and
 * mustn't move the program on. Worked out again on every change and every full read, the app's return,
 * changed files or not, since the day turning alone can move a rest day on. Null before the library is read.
 */
@Composable
internal fun rememberProgramPlaces(
    files: LatestFiles,
    clock: Clock,
): ProgramPlaces? {
    val library = files.library
    val log = files.sessionLog
    return remember(library, log, files.reads) {
        library?.let { ProgramPlaces(it, log?.logged.orEmpty(), clock.now(), TimeZone.currentSystemDefault()) }
    }
}
