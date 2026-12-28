package com.casco.kettle.shell.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** Where Start sits: nowhere on a widget too small for two targets, at the end of a wide one, or under the words. */
enum class StartPlace { None, Beside, Below }

/**
 * What fits a widget of a given size (#703). The name always shows; the week and day, Start and the
 * equipment each come with the room for them, whole, rather than cut through by the widget's edge.
 */
data class WidgetLayout(
    val start: StartPlace,
    val nameLines: Int,
    val showDetail: Boolean,
    val showEquipment: Boolean,
    /** How many lines a message in place of a workout has room for. */
    val messageLines: Int,
) {
    companion object {
        /**
         * The layout for [size], with text drawn at [fontScale]. Start is never drawn under its target: at a
         * large text size lines give way to it, and a row too narrow for the name and Start drops Start.
         */
        fun of(
            size: DpSize,
            fontScale: Float,
        ): WidgetLayout {
            val name = NameLine * fontScale
            val detail = DetailLine * fontScale
            val start =
                when {
                    size.height >= Padding * 2 + name + detail + StartBelow -> StartPlace.Below
                    size.width >= BesideWidth * fontScale && size.height >= StartTarget -> StartPlace.Beside
                    else -> StartPlace.None
                }
            val vertical = if (size.height < TightHeight) TightPadding else Padding
            val room = size.height - vertical * 2 - if (start == StartPlace.Below) StartBelow else 0.dp
            // The detail, then the equipment, then a second line of the name.
            val showDetail = room >= name + detail
            val showEquipment = room >= name + detail * 2 && size.width >= EquipmentWidth
            val taken = name + detail * listOf(showDetail, showEquipment).count { it }
            return WidgetLayout(
                start,
                if (room >= taken + name) 2 else 1,
                showDetail,
                showEquipment,
                messageLines = ((size.height - vertical * 2) / detail).toInt().coerceAtLeast(1),
            )
        }

        /** The padding inside [size]'s top and bottom edge. */
        fun verticalPadding(size: DpSize): Dp = if (size.height < TightHeight) TightPadding else Padding

        /** Start's least height and width: over the 44dp a target needs. */
        val StartTarget = 48.dp

        val Padding = 12.dp

        /** Start under the words: its own height and the padding under it, the words having theirs above. */
        private val StartBelow = StartTarget + Padding

        private val TightPadding = 4.dp

        /** One row of cells: the full padding would leave a line of text little room. */
        private val TightHeight = 80.dp

        /**
         * Three of a phone's cells: Start at the end still leaves the name most of the row. By the room, not the
         * count, so two of a tablet's wider cells take it too.
         */
        private val BesideWidth = 180.dp

        /** Three cells wide: under it, a list of equipment is cut off after a word. */
        private val EquipmentWidth = 180.dp

        /** A line of the name (`heading`) and of a detail (`small`), with the font's own padding. */
        private val NameLine = 27.dp
        private val DetailLine = 18.dp
    }
}
