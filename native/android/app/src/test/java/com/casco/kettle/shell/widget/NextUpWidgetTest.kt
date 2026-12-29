package com.casco.kettle.shell.widget

import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.hasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import com.casco.kettle.domain.SessionParams
import com.casco.kettle.shell.MainActivity
import com.casco.kettle.shell.R
import com.casco.kettle.shell.theme.DarkColors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The widget's words and taps (#703), in Portuguese, where a hardcoded English string shows. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class NextUpWidgetTest {
    private val context = RuntimeEnvironment.getApplication()

    private val queued =
        WidgetState.Queued(
            "Push",
            2,
            "Tuesday",
            listOf("Corda de pular", "My mat"),
            SessionParams.ProgramSlot("plan", 2, "Tuesday"),
        )

    private fun draw(
        state: WidgetState,
        size: DpSize = DpSize(320.dp, 180.dp),
        check: GlanceAppWidgetUnitTest.() -> Unit,
    ) = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(size)
        provideComposable { NextUpWidgetContent(state) }
        check()
    }

    private fun link(uri: String) = Intent(Intent.ACTION_VIEW, uri.toUri(), context, MainActivity::class.java)

    private fun GlanceAppWidgetUnitTest.opens(
        description: String,
        uri: String,
    ) {
        onNode(hasContentDescription(description)).assert(hasStartActivityClickAction(link(uri)))
    }

    @Test
    fun `the workout, its slot and its equipment, the user's words as written`() =
        draw(queued) {
            onNode(hasText("Push")).assertExists()
            onNode(hasText("Semana 2 · Tuesday")).assertExists()
            onNode(hasText("Corda de pular, My mat")).assertExists()
        }

    @Test
    fun `the words open the preview and Start starts it, each with the slot's params`() =
        draw(queued) {
            // Every line drawn, the equipment included: the description is all a reader hears of them.
            opens(
                "Push · Semana 2 · Tuesday · Corda de pular, My mat. Ver os exercícios",
                "kettle:///workout-preview?programId=plan&week=2&day=Tuesday",
            )
            opens("Iniciar Push", "kettle:///session?programId=plan&week=2&day=Tuesday")
        }

    @Test
    fun `two cells by one is all preview`() =
        draw(queued, DpSize(130.dp, 60.dp)) {
            opens(
                "Push · Semana 2 · Tuesday. Ver os exercícios",
                "kettle:///workout-preview?programId=plan&week=2&day=Tuesday",
            )
            onNode(hasContentDescription("Iniciar Push")).assertDoesNotExist()
        }

    @Test
    fun `a rest day opens Today and offers nothing to start`() =
        draw(WidgetState.Rest(1, "Friday")) {
            onNode(hasText("Dia de descanso")).assertExists()
            onNode(hasText("Semana 1 · Friday")).assertExists()
            opens("Dia de descanso · Semana 1 · Friday. Abrir Hoje", "kettle:///")
            onNode(hasText("Iniciar")).assertDoesNotExist()
        }

    @Test
    fun `no workouts opens Library`() =
        draw(WidgetState.NoWorkouts) {
            onNode(hasText("Adicione um treino para vê-lo aqui")).assertExists()
            opens("Adicione um treino para vê-lo aqui. Abrir a Biblioteca", "kettle:///library?section=workouts")
        }

    @Test
    fun `an unreadable library opens Kettle`() = draw(WidgetState.Unreadable) { opens("Abrir o Kettle", "kettle:///") }

    /** Drawn as the launcher draws it, since Glance's own test nodes don't carry a colour. */
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    @Config(qualifiers = "pt-notnight")
    fun `the words are the dark scheme's on a light phone`() {
        val views =
            runBlocking {
                GlanceRemoteViews().compose(context, DpSize(320.dp, 180.dp)) { NextUpWidgetContent(queued) }
            }
        val drawn = views.remoteViews.apply(context, FrameLayout(context))
        val found = ArrayList<View>()
        drawn.findViewsWithText(found, "Push", View.FIND_VIEWS_WITH_TEXT)
        assertEquals(listOf(DarkColors.text.toArgb()), found.map { (it as TextView).currentTextColor })
    }

    @Test
    @Config(qualifiers = "notnight")
    fun `the picker's preview wears theme_json's dark colours on a light phone`() = assertPreviewIsDark()

    @Test
    @Config(qualifiers = "night")
    fun `the picker's preview wears theme_json's dark colours on a dark phone`() = assertPreviewIsDark()

    private fun assertPreviewIsDark() =
        assertEquals(
            with(DarkColors) { listOf(backgroundElement, text, textSecondary, accent, onAccent) }.map { it.toArgb() },
            listOf(
                R.color.widget_background,
                R.color.widget_text,
                R.color.widget_text_secondary,
                R.color.widget_accent,
                R.color.widget_on_accent,
            ).map(context::getColor),
        )
}
