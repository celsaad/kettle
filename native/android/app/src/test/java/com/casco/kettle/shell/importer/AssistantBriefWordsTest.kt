package com.casco.kettle.shell.importer

import com.casco.kettle.domain.AssistantBrief
import com.casco.kettle.domain.Library
import com.casco.kettle.shell.files.ShippedContent
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.import_brief_exercisesLabel
import com.casco.kettle.ui.res.import_brief_inventoryHeading
import com.casco.kettle.ui.res.import_brief_none
import com.casco.kettle.ui.res.import_brief_programsLabel
import com.casco.kettle.ui.res.import_brief_prompt
import com.casco.kettle.ui.res.import_brief_schemaHeading
import com.casco.kettle.ui.res.import_brief_workoutsLabel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The ownership line from the decision log, as a test rather than a comment: the app supplies the
 * file format and the user's own ids, and never a word about training. `:shared`'s
 * `AssistantBriefTest` holds the brief's layout with stand-in words; this holds the words the app
 * actually ships, which is where "ask for a hypertrophy block" would be added to make the output
 * nicer. Built over an empty library, so every word left is the app's, not the user's.
 */
@RunWith(RobolectricTestRunner::class)
class AssistantBriefWordsTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun asksForAFormatAndNeverForTrainingContent() {
        val strings = Strings()
        val words =
            AssistantBrief.Words(
                prompt = strings.getString(Res.string.import_brief_prompt),
                inventoryHeading = strings.getString(Res.string.import_brief_inventoryHeading),
                exercisesLabel = strings.getString(Res.string.import_brief_exercisesLabel),
                workoutsLabel = strings.getString(Res.string.import_brief_workoutsLabel),
                programsLabel = strings.getString(Res.string.import_brief_programsLabel),
                none = strings.getString(Res.string.import_brief_none),
                schemaHeading = strings.getString(Res.string.import_brief_schemaHeading),
            )
        val empty = Library(1, emptyList(), emptyList(), emptyList())
        val brief = AssistantBrief.build(empty, words, ShippedContent(app.assets).librarySchema()).lowercase()

        val training = listOf("program for", "hypertrophy", "strength training", "sets of", "beginner", "goal")
        assertEquals(emptyList<String>(), training.filter { it in brief })
    }
}
