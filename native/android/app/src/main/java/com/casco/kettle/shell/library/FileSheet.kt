package com.casco.kettle.shell.library

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.AssistantBrief
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.export.SheetFileShare
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.files.ShippedContent
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.form.SheetColumn
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.importer.IMPORT_SHARE_FAILED_PARAM
import com.casco.kettle.shell.importer.IMPORT_SOURCE_PARAM
import com.casco.kettle.shell.importer.ImportStart
import com.casco.kettle.shell.importer.briefWords
import com.casco.kettle.shell.importer.packName
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.settings.ActionRow
import com.casco.kettle.shell.settings.BackupActions
import com.casco.kettle.shell.settings.Caption
import com.casco.kettle.shell.settings.ExportActions
import com.casco.kettle.shell.settings.Outcome
import com.casco.kettle.shell.settings.PreferencesSaver
import com.casco.kettle.shell.settings.rememberBackupActions
import com.casco.kettle.shell.settings.rememberCanChooseFolder
import com.casco.kettle.shell.system.shareText
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.build_workoutCount
import com.casco.kettle.ui.res.build_workoutCount_zero
import com.casco.kettle.ui.res.file_assistantBody
import com.casco.kettle.ui.res.file_assistantTitle
import com.casco.kettle.ui.res.file_counts
import com.casco.kettle.ui.res.file_exportLog
import com.casco.kettle.ui.res.file_openFile
import com.casco.kettle.ui.res.file_openFileDetail
import com.casco.kettle.ui.res.file_packs
import com.casco.kettle.ui.res.file_paste
import com.casco.kettle.ui.res.file_pasteDetail
import com.casco.kettle.ui.res.file_shareBrief
import com.casco.kettle.ui.res.file_shareFile
import com.casco.kettle.ui.res.file_summary
import com.casco.kettle.ui.res.file_takeItWithYou
import com.casco.kettle.ui.res.file_title
import com.casco.kettle.ui.res.library_exerciseCount
import com.casco.kettle.ui.res.library_exerciseCount_zero
import com.casco.kettle.ui.res.programs_count
import com.casco.kettle.ui.res.programs_count_zero
import com.casco.kettle.ui.res.settings_backupLimits
import com.casco.kettle.ui.res.settings_backupWhat
import com.casco.kettle.ui.res.settings_exportFailed
import com.casco.kettle.ui.res.settings_exportHistoryDetail
import com.casco.kettle.ui.res.settings_exportHistoryDetail_zero
import com.casco.kettle.ui.res.settings_exportHistoryEmpty
import com.casco.kettle.ui.res.settings_exportLibraryDetail
import com.casco.kettle.ui.res.settings_filesLocal
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The library's file name on disk, shown under the sheet's title so the sheet still says it is one file. */
const val LIBRARY_FILE_NAME = "exercises.yaml"

/** What the file sheet does outside itself: open a route, share a file, and the backup folder's IO. */
class FileSheetActions(
    val open: (Route) -> Unit,
    val export: ExportActions,
    /** Null on a device with no folder picker, where the backup row would promise what can't work. */
    val backup: BackupActions?,
    /** False where no share sheet opened. */
    val shareText: (String) -> Boolean,
    /** The library's JSON Schema, which the brief carries. */
    val schema: () -> String,
)

/** What the route table draws at `Destination.YourFile`: the sheet on SAF, the share sheet and the shell. */
@Composable
fun FileSheetRoute() {
    val activity = LocalActivity.current ?: return
    val navigator = LocalNavigator.current
    val paths = remember { StoragePaths(activity.filesDir) }
    val share = remember { SheetFileShare(activity, paths) }
    val backup = rememberBackupActions(activity, paths)
    val canChooseFolder = rememberCanChooseFolder(activity)
    val content = remember { ShippedContent(activity.assets) }
    val packs = remember { content.packs().map { it.id } }
    val actions =
        remember(backup, navigator) {
            FileSheetActions(
                open = navigator::push,
                export = ExportActions(library = share::library, history = share::history),
                backup = backup.takeIf { canChooseFolder },
                shareText = activity::shareText,
                schema = content::librarySchema,
            )
        }
    FileSheetScreen(LocalLatestFiles.current, packs, actions)
}

/**
 * Your file (#413): everything that moves the library in or out, gathered from Import, Settings and
 * History. The assistant first, since that is the trip the file's format is for; then the three ways
 * in, which open Import on that one source, so its preview and Merge are the only path to a write; then
 * the ways out, and the backup folder. [packIds] are the starter packs, named on their row.
 */
@Composable
fun FileSheetScreen(
    files: LatestFiles,
    packIds: List<String>,
    actions: FileSheetActions,
) {
    val colors = KettleTheme.colors
    val scope = rememberCoroutineScope()
    var failure by remember { mutableStateOf<String?>(null) }
    val share: (suspend () -> String?) -> Unit = { exporter ->
        failure = null
        scope.launch { failure = exporter() }
    }
    val importOn = { start: ImportStart ->
        actions.open(Route(Destination.Import, mapOf(IMPORT_SOURCE_PARAM to start.param)))
    }
    val sessions = files.sessionLog?.sessions.orEmpty()
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            SheetColumn
                .padding(horizontal = Spacing.three)
                .padding(bottom = Spacing.four)
                .navigationBarsPadding(),
        ) {
            Text(
                stringResource(Res.string.file_title),
                Modifier.semantics { heading() },
                style = KettleType.subtitle,
                color = colors.text,
            )
            Text(summary(files.library), style = KettleType.small, color = colors.textSecondary)
            AssistantCard(files.library, actions) {
                actions.open(
                    Route(
                        Destination.Import,
                        mapOf(IMPORT_SOURCE_PARAM to ImportStart.Assistant.param, IMPORT_SHARE_FAILED_PARAM to "true"),
                    ),
                )
            }
            WaysIn(packIds, importOn)
            WaysOut(sessions, actions, share)
            failure?.let { Outcome(stringResource(Res.string.settings_exportFailed, it), accent = true) }
            // What a backup is here: with a picker, what the folder gets; without one, that the files stay in
            // the app until shared. Either way, that the log is a record and not a restore, which someone
            // reinstalling needs to know before, not after.
            val backup = actions.backup
            if (backup != null) {
                val units = deviceUnitSystem(LocalConfiguration.current.locales[0])
                val save = remember(files, units) { PreferencesSaver(files, units, scope) }
                BackupRow(files.preferences?.backupFolderUri, files.sessionLog?.sessions, save, scope, backup)
                Caption(stringResource(Res.string.settings_backupWhat))
            } else {
                Caption(stringResource(Res.string.settings_filesLocal))
            }
            Caption(stringResource(Res.string.settings_backupLimits))
        }
    }
}

/** The three ways in, each Import on that one source; the packs' row names them. */
@Composable
private fun WaysIn(
    packIds: List<String>,
    importOn: (ImportStart) -> Unit,
) = Column(Modifier.padding(top = Spacing.two)) {
    ActionRow(stringResource(Res.string.file_openFile), stringResource(Res.string.file_openFileDetail)) {
        importOn(ImportStart.File)
    }
    ActionRow(stringResource(Res.string.file_paste), stringResource(Res.string.file_pasteDetail)) {
        importOn(ImportStart.Paste)
    }
    ActionRow(
        stringResource(Res.string.file_packs),
        packIds.map { packName(it) }.joinToString(" · "),
    ) { importOn(ImportStart.Packs) }
}

/**
 * Take it with you: the library and the log out through the share sheet. No whole-file YAML view: a
 * big library laid out as one block froze the main thread for seconds, and one exercise's YAML is on
 * Exercise detail.
 */
@Composable
private fun WaysOut(
    sessions: List<Session>,
    actions: FileSheetActions,
    share: (suspend () -> String?) -> Unit,
) {
    Text(
        stringResource(Res.string.file_takeItWithYou),
        Modifier.padding(top = Spacing.four, bottom = Spacing.one).semantics { heading() },
        style = KettleType.heading,
        color = KettleTheme.colors.text,
    )
    ActionRow(stringResource(Res.string.file_shareFile), stringResource(Res.string.settings_exportLibraryDetail)) {
        share(actions.export.library)
    }
    // Disabled rather than hidden with nothing logged, as Settings' row: it answers "is my log
    // exportable?" for someone asking before they start.
    ActionRow(
        stringResource(Res.string.file_exportLog),
        if (sessions.isEmpty()) {
            stringResource(Res.string.settings_exportHistoryEmpty)
        } else {
            pluralText(
                Res.plurals.settings_exportHistoryDetail,
                Res.string.settings_exportHistoryDetail_zero,
                sessions.size,
            )
        },
        enabled = sessions.isNotEmpty(),
    ) { share { actions.export.history(sessions) } }
}

/** "17 exercises · 7 workouts · 2 programs": exercises as Library lists them, rest blocks not among them. */
@Composable
private fun counts(library: Library): String {
    val exercises = library.exercises.count { it.config !is ExerciseConfig.Rest }
    // Placeholders are numbered alphabetically: exercises, programs, workouts.
    return stringResource(
        Res.string.file_counts,
        pluralText(Res.plurals.library_exerciseCount, Res.string.library_exerciseCount_zero, exercises),
        pluralText(Res.plurals.programs_count, Res.string.programs_count_zero, library.programs.size),
        pluralText(Res.plurals.build_workoutCount, Res.string.build_workoutCount_zero, library.workouts.size),
    )
}

/**
 * "exercises.yaml · 17 exercises · 7 workouts · 2 programs", with only the name in its own face. The name
 * stays, under a title that says what the sheet does, because Open a .yaml file and Paste YAML assume you
 * know the library is one file. Until the library is read there is nothing to count.
 */
@Composable
private fun summary(library: Library?): AnnotatedString {
    val text =
        library?.let { stringResource(Res.string.file_summary, counts(it), LIBRARY_FILE_NAME) } ?: LIBRARY_FILE_NAME
    val nameStart = text.indexOf(LIBRARY_FILE_NAME)
    return buildAnnotatedString {
        append(text)
        // A translation may move the name; one that dropped it would just go unstyled.
        if (nameStart >= 0) {
            addStyle(SpanStyle(fontFamily = FontFamily.Monospace), nameStart, nameStart + LIBRARY_FILE_NAME.length)
        }
    }
}

/**
 * The assistant, a card since it's the one thing here that isn't a row of peers: what it does, and
 * Share the brief, which opens the share sheet on the brief itself, as Import's does. The reply comes
 * back by Paste YAML below. Where no share sheet opens, it falls back to Import's assistant source
 * ([onFallback]), opened saying the share sheet didn't, above the copy button that covers it. Off,
 * and drawn dimmed, until [library] is read: the brief is the ids in it.
 */
@Composable
private fun AssistantCard(
    library: Library?,
    actions: FileSheetActions,
    onFallback: () -> Unit,
) {
    val colors = KettleTheme.colors
    val words = briefWords()
    // Once per sheet, as Import's block reads it, rather than off the assets on every press.
    val schema = remember(actions) { actions.schema() }
    val onShare = {
        library?.let {
            if (!actions.shareText(AssistantBrief.build(it, words, schema))) onFallback()
        }
        Unit
    }
    Column(
        Modifier
            .padding(top = Spacing.three)
            .fillMaxWidth()
            .clip(CardShape)
            .background(colors.backgroundElement)
            .border(1.dp, colors.border, CardShape)
            .padding(Spacing.three),
        verticalArrangement = Arrangement.spacedBy(Spacing.two),
    ) {
        Text(
            stringResource(Res.string.file_assistantTitle),
            Modifier.semantics { heading() },
            style = KettleType.heading,
            color = colors.text,
        )
        Text(stringResource(Res.string.file_assistantBody), style = KettleType.small, color = colors.textSecondary)
        // White on `accent`, 4.99:1 (theme-notes.md).
        // A Box, so the label sits in the middle of the 48dp minimum: a Text given the height draws its
        // line at the top. Dimmed whole while the library loads, fill and label alike.
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .alpha(if (library != null) 1f else DISABLED_ALPHA)
                .clip(ButtonShape)
                .background(colors.accent)
                .clickable(enabled = library != null, role = Role.Button, onClick = onShare)
                .padding(vertical = Spacing.two),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(Res.string.file_shareBrief),
                style = KettleType.heading.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onAccent,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val CardShape = RoundedCornerShape(18.dp)
private val ButtonShape = RoundedCornerShape(14.dp)

/** A control that can't act yet, as Settings' rows draw one. */
private const val DISABLED_ALPHA = 0.5f
