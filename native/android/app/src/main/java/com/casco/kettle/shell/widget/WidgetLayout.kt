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
) {
    companion object {
        /**
         * The layout for [size], with text drawn at [fontScale]: at a large text size the lines are what
         * give way, never Start's target.
         */
        fun of(
            size: DpSize,
            fontScale: Float,
        ): WidgetLayout {
            val name = NameLine * fontScale
            val detail = DetailLine * fontScale
            val start =
                when {
                    size.height >= Padding * 2 + name + detail + Gap + StartTarget -> StartPlace.Below
                    size.width >= BesideWidth && size.height >= StartTarget -> StartPlace.Beside
                    else -> StartPlace.None
                }
            val vertical = if (size.height < TightHeight) TightPadding else Padding
            val room = size.height - vertical * 2 - if (start == StartPlace.Below) Gap + StartTarget else 0.dp
            // The detail, then the equipment, then a second line of the name.
            val showDetail = room >= name + detail
            val showEquipment = room >= name + detail * 2 && size.width >= EquipmentWidth
            val taken = name + detail * listOf(showDetail, showEquipment).count { it }
            return WidgetLayout(start, if (room >= taken + name) 2 else 1, showDetail, showEquipment)
        }

        /** The padding inside [size]'s top and bottom edge. */
        fun verticalPadding(size: DpSize): Dp = if (size.height < TightHeight) TightPadding else Padding

        /** Start's least height and width: over the 44dp a target needs. */
        val StartTarget = 48.dp

        val Padding = 12.dp
        val Gap = 8.dp

        private val TightPadding = 4.dp

        /** One row of cells: the full padding would leave a line of text little room. */
        private val TightHeight = 80.dp

        /** Three cells wide: Start at the end still leaves the name most of the row. */
        private val BesideWidth = 180.dp

        /** Three cells wide: under it, a list of equipment is cut off after a word. */
        private val EquipmentWidth = 180.dp

        /** A line of the name's 18sp and the detail's 13sp, with the font's own padding. */
        private val NameLine = 24.dp
        private val DetailLine = 18.dp
    }
}
