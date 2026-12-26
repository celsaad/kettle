package com.casco.kettle.domain

/** Settings → Appearance: pin a scheme, or follow the device. */
enum class ThemePreference { LIGHT, DARK, SYSTEM }

/**
 * `preferences.json`, the app-owned settings file. [idleEndMinutes] is how long a forgotten session
 * waits on the user, off screen, before it ends by itself (#723): one of [IDLE_END_CHOICES], 0 for
 * Off.
 */
data class Preferences(
    val unitSystem: UnitSystem,
    val themePreference: ThemePreference,
    val restDayReminder: Boolean,
    val sessionSounds: Boolean,
    val backupFolderUri: String?,
    val idleEndMinutes: Int = IDLE_END_DEFAULT_MINUTES,
)

/** Settings' choices for [Preferences.idleEndMinutes], in the order it offers them. 0 is Off. */
@Suppress("MagicNumber") // The choices are the minutes themselves; a name for each would only repeat it.
val IDLE_END_CHOICES = listOf(0, 15, 30, 60)

/** An absent field's, existing installs' included: on by default, since a forgotten session runs for hours. */
const val IDLE_END_DEFAULT_MINUTES = 30

/**
 * What a `preferences.json` says, or null where it says nothing usable: held by `conformance/preferences.yaml`.
 *
 * Read with the YAML loader, since the file is JSON ([serializePreferences]'s, or an older install's)
 * and JSON is YAML 1.2. One wrong field refuses the whole file, and keys it doesn't know are ignored.
 */
fun parsePreferences(text: String): Preferences? {
    val fields = (loadYaml(text) as? YamlLoad.Loaded)?.value as? Map<*, *>
    return fields?.let(::preferencesOf)
}

/**
 * [stored], or where there's none, the defaults: the device's [units] (the only layer
 * that can make that call), the system's scheme, the reminder off and the sounds on. A change starts
 * from this and writes all of it, so the first setting changed also writes down the rest.
 */
fun preferencesOrDefault(
    stored: Preferences?,
    units: UnitSystem,
) = stored
    ?: Preferences(
        units,
        ThemePreference.SYSTEM,
        restDayReminder = false,
        sessionSounds = true,
        backupFolderUri = null,
    )

/**
 * The file as JSON, every field, so an older build reads what Settings writes (#237). The whole
 * file on every write, never just the field that changed.
 */
fun serializePreferences(preferences: Preferences): String =
    listOf(
        "unitSystem" to jsonString(preferences.unitSystem.name.lowercase()),
        THEME to jsonString(preferences.themePreference.name.lowercase()),
        REMINDER to preferences.restDayReminder.toString(),
        SOUNDS to preferences.sessionSounds.toString(),
        BACKUP to (preferences.backupFolderUri?.let(::jsonString) ?: "null"),
        IDLE_END to preferences.idleEndMinutes.toString(),
    ).joinToString(",", "{", "}") { (key, value) -> "${jsonString(key)}:$value" }

private fun preferencesOf(fields: Map<*, *>): Preferences? {
    val unitSystem = UNIT_SYSTEMS[fields["unitSystem"]]
    if (unitSystem == null || !fields.defaultedFieldsValid()) return null
    return Preferences(
        unitSystem = unitSystem,
        themePreference = THEMES[fields[THEME]] ?: ThemePreference.SYSTEM,
        restDayReminder = fields[REMINDER] as? Boolean ?: false,
        sessionSounds = fields[SOUNDS] as? Boolean ?: true,
        backupFolderUri = fields[BACKUP] as String?,
        idleEndMinutes = idleEndOf(fields[IDLE_END]) ?: IDLE_END_DEFAULT_MINUTES,
    )
}

/**
 * Every field but the unit system is defaulted, because each arrived after the file was already being
 * written. A default fills in an absent field only: present, it has to be the right type, and null is
 * allowed in the backup folder alone, which is nullable as well.
 */
private fun Map<*, *>.defaultedFieldsValid(): Boolean =
    listOf(
        !keys.contains(THEME) || THEMES.containsKey(this[THEME]),
        !keys.contains(REMINDER) || this[REMINDER] is Boolean,
        !keys.contains(SOUNDS) || this[SOUNDS] is Boolean,
        this[BACKUP] == null || this[BACKUP] is String,
        !keys.contains(IDLE_END) || idleEndOf(this[IDLE_END]) != null,
    ).all { it }

/** One of Settings' choices, which a file holds as a JSON number: anything else is no choice. */
private fun idleEndOf(value: Any?): Int? =
    (value as? Number)?.toDouble()?.let { minutes -> IDLE_END_CHOICES.firstOrNull { it.toDouble() == minutes } }

private const val THEME = "themePreference"
private const val REMINDER = "restDayReminder"
private const val SOUNDS = "sessionSounds"
private const val BACKUP = "backupFolderUri"
private const val IDLE_END = "idleEndMinutes"

private val UNIT_SYSTEMS = mapOf("metric" to UnitSystem.METRIC, "imperial" to UnitSystem.IMPERIAL)

private val THEMES = ThemePreference.entries.associateBy { it.name.lowercase() }
