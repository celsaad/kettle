package com.casco.kettle.shell.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.toLowerCase
import com.casco.kettle.domain.IDLE_END_CHOICES
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.REST_DAY_REMINDER_DAYS
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.languageTag
import com.casco.kettle.shell.i18n.readerLocale
import com.casco.kettle.shell.nav.LocalUncovered
import com.casco.kettle.shell.nav.percentEncode
import com.casco.kettle.shell.support.SupporterFile
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.file_title
import com.casco.kettle.ui.res.settings_appearance
import com.casco.kettle.ui.res.settings_contactCopied
import com.casco.kettle.ui.res.settings_contactEmail
import com.casco.kettle.ui.res.settings_contactEmailDetail
import com.casco.kettle.ui.res.settings_contactIssues
import com.casco.kettle.ui.res.settings_contactIssuesDetail
import com.casco.kettle.ui.res.settings_contactNoApp
import com.casco.kettle.ui.res.settings_contactSubject
import com.casco.kettle.ui.res.settings_dark
import com.casco.kettle.ui.res.settings_followingDevice
import com.casco.kettle.ui.res.settings_idleEnd
import com.casco.kettle.ui.res.settings_idleEndMinutes
import com.casco.kettle.ui.res.settings_idleEndNote
import com.casco.kettle.ui.res.settings_idleEndOff
import com.casco.kettle.ui.res.settings_idleEndOffNote
import com.casco.kettle.ui.res.settings_imperial
import com.casco.kettle.ui.res.settings_kettle
import com.casco.kettle.ui.res.settings_light
import com.casco.kettle.ui.res.settings_metric
import com.casco.kettle.ui.res.settings_pinnedTo
import com.casco.kettle.ui.res.settings_reminder
import com.casco.kettle.ui.res.settings_reminderNote
import com.casco.kettle.ui.res.settings_reminderNote_zero
import com.casco.kettle.ui.res.settings_sounds
import com.casco.kettle.ui.res.settings_soundsNote
import com.casco.kettle.ui.res.settings_switches
import com.casco.kettle.ui.res.settings_system
import com.casco.kettle.ui.res.settings_units
import com.casco.kettle.ui.res.settings_unitsImperialNote
import com.casco.kettle.ui.res.settings_unitsMetricNote
import com.casco.kettle.ui.res.settings_yourFile
import com.casco.kettle.ui.res.settings_yourFileDetail
import com.casco.kettle.ui.res.support_row
import com.casco.kettle.ui.res.support_rowDetail
import com.casco.kettle.ui.res.support_rowDetailTipped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun Appearance(
    preference: ThemePreference,
    onSelect: (ThemePreference) -> Unit,
) = Section(Res.string.settings_appearance) {
    Segmented(APPEARANCE, preference, onSelect)
    val locale = Locale(languageTag(readerLocale()))
    // The control's own words, lowercased, so the sentence names what the user just saw.
    val words = APPEARANCE.associate { (value, label) -> value to stringResource(label).toLowerCase(locale) }
    val device = if (isSystemInDarkTheme()) ThemePreference.DARK else ThemePreference.LIGHT
    Caption(
        if (preference == ThemePreference.SYSTEM) {
            stringResource(Res.string.settings_followingDevice, words.getValue(device))
        } else {
            stringResource(Res.string.settings_pinnedTo, words.getValue(preference))
        },
    )
}

@Composable
internal fun Units(
    units: UnitSystem,
    onSelect: (UnitSystem) -> Unit,
) = Section(Res.string.settings_units) {
    Segmented(UNITS, units, onSelect)
    // Imperial says storage doesn't change, the surprising half: no number in exercises.yaml moves.
    val note =
        if (units ==
            UnitSystem.IMPERIAL
        ) {
            Res.string.settings_unitsImperialNote
        } else {
            Res.string.settings_unitsMetricNote
        }
    Caption(stringResource(note))
}

/**
 * The two on-or-off settings as switches (#416), as the board draws them, under one heading: the
 * session's sounds and the rest-day reminder, which goes, from the heading too, where [onReminder] is
 * null.
 */
@Composable
internal fun Switches(
    preferences: Preferences,
    onSounds: (Boolean) -> Unit,
    onReminder: ((Boolean) -> Unit)?,
) = Section(if (onReminder == null) Res.string.settings_sounds else Res.string.settings_switches) {
    SwitchRow(
        stringResource(Res.string.settings_sounds),
        stringResource(Res.string.settings_soundsNote),
        preferences.sessionSounds,
        onSounds,
    )
    if (onReminder == null) return@Section
    SwitchRow(
        stringResource(Res.string.settings_reminder),
        pluralText(Res.plurals.settings_reminderNote, Res.string.settings_reminderNote_zero, REST_DAY_REMINDER_DAYS),
        preferences.restDayReminder,
        onReminder,
    )
}

/**
 * How long a forgotten session waits on the user, off screen, before it ends by itself (#723). The note
 * says what ending keeps, the part a user would worry about.
 */
@Composable
internal fun IdleEnd(
    minutes: Int,
    onSelect: (Int) -> Unit,
) = Section(Res.string.settings_idleEnd) {
    val options =
        IDLE_END_CHOICES.map { choice ->
            choice to
                if (choice == 0) {
                    stringResource(Res.string.settings_idleEndOff)
                } else {
                    stringResource(Res.string.settings_idleEndMinutes, choice)
                }
        }
    SegmentedText(options, minutes, onSelect)
    Caption(stringResource(if (minutes == 0) Res.string.settings_idleEndOffNote else Res.string.settings_idleEndNote))
}

/**
 * Your file, one row (#416): everything that moves the library or the log in or out lives on the file
 * sheet since #413, so Settings keeps only the way there, named as the sheet is titled.
 */
@Composable
internal fun YourFile(open: () -> Unit) =
    Section(Res.string.settings_yourFile) {
        ActionRow(
            stringResource(Res.string.file_title),
            stringResource(Res.string.settings_yourFileDetail),
            onClick = open,
        )
    }

/**
 * Kettle: Support, then the two ways to reach the developer, as the board draws them in one block. The
 * supporter count is read from the file each time Settings opens or shows again, since native is its
 * writer (#188). A null [supporter] is no tip jar, and no Support row.
 */
@Composable
internal fun KettleSection(
    supporter: SupporterFile?,
    version: String?,
    contact: ContactActions,
    openSupport: () -> Unit,
) = Section(Res.string.settings_kettle) {
    if (supporter != null) SupportRow(supporter, openSupport)
    Contact(version, contact)
}

@Composable
private fun SupportRow(
    supporter: SupporterFile,
    open: () -> Unit,
) {
    var tipped by remember { mutableStateOf(false) }
    // Again each time Settings shows from under the Support sheet a tip was made in: it stays composed there.
    val uncovered = LocalUncovered.current
    LaunchedEffect(supporter, uncovered) { tipped = withContext(Dispatchers.IO) { supporter.read().hasTipped } }
    ActionRow(
        stringResource(Res.string.support_row),
        stringResource(if (tipped) Res.string.support_rowDetailTipped else Res.string.support_rowDetail),
        onClick = open,
    )
}

/**
 * The two ways to reach the developer. Neither collects anything: each hands off to an app the user
 * already has, and the only thing prefilled is the version, printed at the foot of this screen. Where
 * nothing can open the link, it goes to the clipboard, and the row says so, never claiming a copy the
 * clipboard refused.
 */
@Composable
private fun Contact(
    version: String?,
    contact: ContactActions,
) {
    var message by remember { mutableStateOf<String?>(null) }
    val openOrCopy = { url: String, fallback: String ->
        message =
            when {
                contact.openLink(url) -> null
                contact.copy(fallback) -> Strings().getString(Res.string.settings_contactCopied, fallback)
                else -> Strings().getString(Res.string.settings_contactNoApp)
            }
    }
    // Subject only: no body, no device, no logs, or a mail handoff becomes data collection.
    val subject = percentEncode(stringResource(Res.string.settings_contactSubject, version.orEmpty()))
    ActionRow(
        stringResource(Res.string.settings_contactEmail),
        stringResource(Res.string.settings_contactEmailDetail),
    ) {
        openOrCopy("mailto:$FEEDBACK_EMAIL?subject=$subject", FEEDBACK_EMAIL)
    }
    ActionRow(
        stringResource(Res.string.settings_contactIssues),
        stringResource(Res.string.settings_contactIssuesDetail),
    ) {
        openOrCopy(ISSUES_URL, ISSUES_URL)
    }
    message?.let { Outcome(it, accent = false) }
}

private val APPEARANCE =
    listOf(
        ThemePreference.LIGHT to Res.string.settings_light,
        ThemePreference.DARK to Res.string.settings_dark,
        ThemePreference.SYSTEM to Res.string.settings_system,
    )

// No "system" option: the device's measurement system only seeds the first value, and unlike the color
// scheme nothing about it changes while the app is open.
private val UNITS =
    listOf(
        UnitSystem.METRIC to Res.string.settings_metric,
        UnitSystem.IMPERIAL to Res.string.settings_imperial,
    )

/** Constants, not locale keys: a translator who "fixed" either would break the only feedback channel. */
internal const val FEEDBACK_EMAIL = "kettleapp.feedback@gmail.com"
internal const val ISSUES_URL = "https://github.com/celsaad/kettle/issues"
