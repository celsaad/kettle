package com.casco.kettle.shell.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What Library's pane takes of the stack from 840dp, and how a row opens into it (#686): the navigator's
 * side, with no shell. [ShellPaneTest] draws it.
 */
class DetailPaneTest {
    private val navigator = Navigator()

    private val wide = WindowGroup(WidthGroup.Wide, short = false)
    private val medium = WindowGroup(WidthGroup.Medium, short = false)

    private fun exercise(id: String) = Route(Destination.ExerciseDetail, mapOf("id" to id))

    private fun program(id: String) = Route(Destination.ProgramDetail, mapOf("programId" to id))

    private fun library(section: Section) = Route(Destination.Library, mapOf("section" to section.param))

    private val routes get() = navigator.entries.map { it.route }

    @Test
    fun `the pane takes the run of details directly over the Library tab`() {
        navigator.navigate(library(Section.EXERCISES))
        navigator.push(exercise("swing"))
        navigator.push(program("strength"))

        assertEquals(listOf(exercise("swing"), program("strength")), navigator.paneEntries().map { it.route })
    }

    @Test
    fun `anything else breaks the run, and what is above the break is not the pane's`() {
        navigator.navigate(library(Section.EXERCISES))
        navigator.push(exercise("swing"))
        navigator.push(Route(Destination.Settings))
        navigator.push(exercise("press"))

        assertEquals(listOf(exercise("swing")), navigator.paneEntries().map { it.route })
    }

    @Test
    fun `a detail opened over another tab, or over a sheet, is never the pane's`() {
        navigator.push(exercise("swing"))
        assertEquals(emptyList<StackEntry>(), navigator.paneEntries())

        navigator.navigate(library(Section.WORKOUTS))
        navigator.push(Route(Destination.WorkoutPreview, mapOf("workoutId" to "push")))
        navigator.push(exercise("swing"))
        assertEquals(emptyList<StackEntry>(), navigator.paneEntries())
    }

    @Test
    fun `there is a pane from 840dp over Exercises and Programs, and over Workouts only to hold a detail`() {
        navigator.navigate(library(Section.EXERCISES))
        assertEquals(emptyList<StackEntry>(), navigator.paneIn(wide))
        assertNull(navigator.paneIn(medium))

        navigator.navigate(library(Section.WORKOUTS))
        assertNull(navigator.paneIn(wide))
        navigator.push(exercise("swing"))
        assertEquals(listOf(exercise("swing")), navigator.paneIn(wide)?.map { it.route })

        navigator.navigate(Route(Destination.Today))
        assertNull(navigator.paneIn(wide))
    }

    @Test
    fun `a row opens its detail with a push while the pane is empty`() {
        navigator.navigate(library(Section.EXERCISES))

        navigator.openInPane(exercise("swing"))

        assertEquals(listOf(exercise("swing")), routes)
    }

    @Test
    fun `another row takes the shown detail's place, so back empties the pane`() {
        navigator.navigate(library(Section.EXERCISES))
        navigator.openInPane(exercise("swing"))

        navigator.openInPane(exercise("press"))

        assertEquals(listOf(exercise("press")), routes)
        navigator.back()
        assertEquals(emptyList<Route>(), routes)
    }

    @Test
    fun `a row takes the place of a detail-to-detail run too`() {
        navigator.navigate(library(Section.PROGRAMS))
        navigator.openInPane(exercise("swing"))
        navigator.push(program("strength"))

        navigator.openInPane(program("hypertrophy"))

        assertEquals(listOf(program("hypertrophy")), routes)
    }

    @Test
    fun `the row already showing opens nothing afresh`() {
        navigator.navigate(library(Section.EXERCISES))
        navigator.openInPane(exercise("swing"))
        val shown = navigator.entries

        navigator.openInPane(exercise("swing"))

        assertEquals(shown, navigator.entries)
    }

    @Test
    fun `anything but a detail is pushed over the pane's detail`() {
        navigator.navigate(library(Section.PROGRAMS))
        navigator.openInPane(program("strength"))

        navigator.openInPane(Route(Destination.ProgramGuide))

        assertEquals(listOf(program("strength"), Route(Destination.ProgramGuide)), routes)
    }
}
