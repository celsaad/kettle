package com.casco.kettle.shell.programguide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_done
import com.casco.kettle.ui.res.programGuide_fields_body
import com.casco.kettle.ui.res.programGuide_fields_title
import com.casco.kettle.ui.res.programGuide_ids_body
import com.casco.kettle.ui.res.programGuide_ids_title
import com.casco.kettle.ui.res.programGuide_importIt_body
import com.casco.kettle.ui.res.programGuide_importIt_title
import com.casco.kettle.ui.res.programGuide_intro
import com.casco.kettle.ui.res.programGuide_multiDay_body
import com.casco.kettle.ui.res.programGuide_multiDay_title
import com.casco.kettle.ui.res.programGuide_openImport
import com.casco.kettle.ui.res.programGuide_overrides_body
import com.casco.kettle.ui.res.programGuide_overrides_intro
import com.casco.kettle.ui.res.programGuide_overrides_title
import com.casco.kettle.ui.res.programGuide_restDays_body
import com.casco.kettle.ui.res.programGuide_restDays_tail
import com.casco.kettle.ui.res.programGuide_restDays_title
import com.casco.kettle.ui.res.programGuide_title
import com.casco.kettle.ui.res.programGuide_write_body
import com.casco.kettle.ui.res.programGuide_write_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the route table draws at `Destination.ProgramGuide`. */
@Composable
fun ProgramGuideRoute() {
    val navigator = LocalNavigator.current
    ProgramGuideScreen(replaceWith = navigator::replace, onDone = { navigator.back() })
}

/**
 * The program guide (#199), prose from the locale bundles only. [replaceWith] opens a route in the
 * guide's place, a parameter so a test hears that Import replaced the guide, not only that it opened.
 */
@Composable
fun ProgramGuideScreen(
    replaceWith: (Route) -> Unit,
    onDone: () -> Unit,
) {
    val colors = KettleTheme.colors
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = MaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = Spacing.three)
                .padding(bottom = Spacing.four)
                .navigationBarsPadding(),
        ) {
            Text(
                stringResource(Res.string.programGuide_title),
                Modifier.semantics { heading() },
                style = KettleType.subtitle,
                color = colors.text,
            )
            Body(Res.string.programGuide_intro, PaddingValues(top = TitleGap))

            Section(Res.string.programGuide_ids_title) { Body(Res.string.programGuide_ids_body) }
            Section(Res.string.programGuide_write_title) {
                Body(Res.string.programGuide_write_body)
                CodeBlock(PROGRAM_SAMPLE)
            }
            Section(Res.string.programGuide_fields_title) { Body(Res.string.programGuide_fields_body) }
            Section(Res.string.programGuide_overrides_title) {
                Body(Res.string.programGuide_overrides_intro)
                CodeBlock(OVERRIDES_SAMPLE)
                Body(Res.string.programGuide_overrides_body)
            }
            Section(Res.string.programGuide_multiDay_title) {
                Body(Res.string.programGuide_multiDay_body)
                CodeBlock(MULTI_DAY_SAMPLE)
            }
            Section(Res.string.programGuide_restDays_title) {
                Body(Res.string.programGuide_restDays_body)
                CodeBlock(REST_DAYS_SAMPLE)
                Body(Res.string.programGuide_restDays_tail)
            }
            Section(Res.string.programGuide_importIt_title) {
                Body(Res.string.programGuide_importIt_body)
                // Replace, not push: both are sheets, so a push would leave the reader two deep and drop
                // them back mid-scroll into a guide they're done with. Replacing means dismissing Import
                // lands on Programs, which is where the imported program has appeared.
                OpenImport { replaceWith(Route(Destination.Import)) }
            }
            Done(onDone)
        }
    }
}

/**
 * The step this page builds up to, as the control rather than as directions to it. Bordered rather
 * than filled: the filled accent button here is Done, and a second solid one would read as its peer.
 */
@Composable
private fun OpenImport(onClick: () -> Unit) =
    Box(
        Modifier
            .padding(top = Spacing.two)
            .heightIn(min = 48.dp)
            .clip(ButtonShape)
            .border(1.dp, KettleTheme.colors.lineStrong, ButtonShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.three),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(Res.string.programGuide_openImport),
            style = KettleType.smallMedium,
            color = KettleTheme.colors.text,
        )
    }

@Composable
private fun Done(onClick: () -> Unit) =
    Box(
        Modifier
            .padding(top = Spacing.four)
            .fillMaxWidth()
            // RN's 52px, as a floor: heightIn, never height, which clips at large text sizes.
            .heightIn(min = 52.dp)
            .clip(ButtonShape)
            .background(KettleTheme.colors.accent)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(Res.string.common_done), style = KettleType.heading, color = KettleTheme.colors.onAccent)
    }

@Composable
private fun Section(
    title: StringResource,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.padding(top = SectionGap)) {
    Text(
        stringResource(title),
        Modifier
            .padding(bottom = TitleGap)
            .semantics { heading() },
        style = KettleType.heading,
        color = KettleTheme.colors.text,
    )
    content()
}

/**
 * A paragraph of the guide, with each `<c>` in its string set as code, in place in the sentence. The
 * intro passes its own [padding]; every other paragraph keeps RN's gap below it.
 */
@Composable
private fun Body(
    id: StringResource,
    padding: PaddingValues = PaddingValues(bottom = ParagraphGap),
) = Text(
    codeSpans(stringResource(id)),
    Modifier.padding(padding),
    style = BodyStyle,
    color = KettleTheme.colors.textSecondary,
)

/**
 * [text] with each `<c>…</c>` in it set as code, what `Trans` does with `components={{ c }}`. The
 * tags travel in the string rather than as cut fragments because they are YAML keys sitting
 * mid-sentence, and a language that orders the clause differently has to be able to move them. They
 * don't nest, and a tag left open runs to the end, as `Trans` renders one.
 */
private fun codeSpans(text: String): AnnotatedString =
    buildAnnotatedString {
        var rest = text
        while (rest.isNotEmpty()) {
            val openAt = rest.indexOf(OPEN)
            if (openAt < 0) {
                append(rest)
                break
            }
            append(rest.substring(0, openAt))
            rest = rest.substring(openAt + OPEN.length)
            val closeAt = rest.indexOf(CLOSE).takeIf { it >= 0 } ?: rest.length
            pushStyle(InlineCode)
            append(rest.substring(0, closeAt))
            pop()
            rest = rest.substring((closeAt + CLOSE.length).coerceAtMost(rest.length))
        }
    }

private const val OPEN = "<c>"
private const val CLOSE = "</c>"

@Composable
private fun CodeBlock(sample: String) {
    val colors = KettleTheme.colors
    Text(
        sample,
        Modifier
            .padding(bottom = ParagraphGap)
            .fillMaxWidth()
            .clip(CodeShape)
            .background(colors.backgroundElement)
            .border(1.dp, colors.border, CodeShape)
            .padding(CodePadding),
        style = CodeStyle,
        color = colors.text,
    )
}

// RN's offsets from the spacing scale, named after what they space: `sectionTitle`, `intro`, `section`,
// `body` and `codeBlock` in RN's program guide styles.
private val TitleGap = Spacing.one + 2.dp
private val SectionGap = Spacing.four - 4.dp
private val ParagraphGap = Spacing.two - 2.dp
private val CodePadding = Spacing.two + 4.dp

private val ButtonShape = RoundedCornerShape(15.dp)
private val CodeShape = RoundedCornerShape(12.dp)

// Not a second type scale: these are RN's program guide's own StyleSheet overrides on ThemedText,
// `body`, `inline` and `codeText`, ported with the screen as RN keeps them with it.
private val BodyStyle: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = KettleType.default.copy(lineHeight = 20.sp)
private val InlineCode = SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
private val CodeStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 18.sp)

// The samples are the file the reader is about to write, not the page's prose, so they are never
// translated: a localised `rest_day` would be refused on import.
private val PROGRAM_SAMPLE =
    """
    version: 1

    programs:
      - id: pull-progression
        name: 6-Week Pull Progression
        weeks:
          - week: 1
            workout: calisthenics-a
            notes: Baseline — see where you land.
          - week: 3
            workout: calisthenics-a
            overrides:
              - exercise: pullups
                config: { sets: 5 }
          - week: 6
            workout: finisher-circuit
            notes: Deload.
    """.trimIndent()

private val OVERRIDES_SAMPLE =
    """
    overrides:
      - exercise: pullups
        config: { sets: 5 }
      - block: finisher-rounds
        config: { rounds: 2 }
    """.trimIndent()

private val MULTI_DAY_SAMPLE =
    """
    weeks:
      - week: 1
        day: Monday
        workout: push-day
      - week: 1
        day: Thursday
        workout: pull-day
    """.trimIndent()

private val REST_DAYS_SAMPLE =
    """
    weeks:
      - week: 1
        day: Day 1
        workout: push-day
      - week: 1
        day: Day 2
        rest_day: true
        notes: Walk, stretch, nothing heavy.
      - week: 1
        day: Day 3
        workout: pull-day
    """.trimIndent()
