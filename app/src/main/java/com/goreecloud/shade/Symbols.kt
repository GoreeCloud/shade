// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The signs from the approved drawings, on a 24 by 24 grid. "f" is a filled shape, a number is the width of a line. */
internal object Symbols {
    val Wifi = symbol("2|M3 9.5a13 13 0 0 1 18 0M6.4 13.2a8 8 0 0 1 11.2 0", "f|M10 17.6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z")
    val Bluetooth = symbol("2|M7 7.5l10 9L12 21V3l5 4.5-10 9")
    val Sun = symbol("f|M7.8 12a4.2 4.2 0 1 0 8.4 0a4.2 4.2 0 1 0 -8.4 0z", "2|M12 3v1.800M12 19.200V21M3 12h1.800M19.200 12H21M5.600 5.600l1.300 1.300M17.100 17.100l1.300 1.300M18.400 5.600l-1.300 1.300M6.900 17.100l-1.300 1.300")
    val Volume = symbol("f|M4 9.500v5h3.500L12 18.500v-13L7.500 9.500z", "2|M15.500 9a4 4 0 0 1 0 6M18 6.500a7.500 7.500 0 0 1 0 11")
    val Torch = symbol("f|M7 3h10v3.2l-2.3 3.3V20a1 1 0 0 1-1 1h-3.4a1 1 0 0 1-1-1V9.500L7 6.200z")
    val Rotate = symbol("2|M9.500 4.500l9 9-4.500 4.500-9-9zM15.500 3.500a8 8 0 0 1 5 6M8.500 20.500a8 8 0 0 1-5-6")
    val Alarm = symbol("2|M4.5 13a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0z", "2|M12 9v4.300l2.700 1.700M4 5.500L6.700 3M20 5.500L17.300 3")
    val Hotspot = symbol("2|M10.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z", "2|M8.500 15.500a5 5 0 1 1 7 0M5.500 18.500a9.200 9.200 0 1 1 13 0")
    val Plane = symbol("f|M12 2.500c.9 0 1.500.8 1.500 1.800v5l7 4.200v2l-7-2.200v4.400l2 1.500V21l-3.500-1-3.500 1v-1.800l2-1.500v-4.400l-7 2.200v-2l7-4.200v-5c0-1 .6-1.800 1.500-1.800z")
    val Moon = symbol("f|M20 14.200A8.300 8.300 0 0 1 9.800 4a8.300 8.300 0 1 0 10.200 10.200z")
    val Saver = symbol("2|M5 19C4 10 9 5 20 4.500 20 15 14 20 7.500 17.500M5 19.500C7.500 14 11 11.500 14.500 9.500")
    val Capture = symbol("2|M7 3.500v13.500h13.500M3.500 7H17v13.500")
    val Key = symbol("f!|M12.300 10.500a4.800 4.800 0 1 0 0 3H15V16h3v-2.500h3v-3zM7.700 13.800a1.800 1.800 0 1 1 0-3.600 1.800 1.800 0 0 1 0 3.600z")
    val Data = symbol("2|M8 20V6M4.500 9.500L8 6l3.500 3.500M16 4v14M12.500 14.500L16 18l3.500-3.500")
    val Down = symbol("2|M7 10l5 5 5-5")
    val Up = symbol("2|M7 14l5-5 5 5")
    val Next = symbol("2|M9.500 6.500L15 12l-5.500 5.500")
    val Settings = symbol("2|M8.8 12a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0z", "2.600|M12 3.500v2.300M12 18.200v2.300M3.500 12h2.300M18.200 12h2.300M6 6l1.600 1.600M16.400 16.400L18 18M18 6l-1.600 1.600M7.600 16.400L6 18")
    val Power = symbol("2|M12 3.500v8M7 6.800a7.500 7.500 0 1 0 10 0")
    val Lock = symbol("2|M8 10.500V8a4 4 0 0 1 8 0v2.500", "f|M7.5 10h9a2.5 2.5 0 0 1 2.5 2.5v5.5a2.5 2.5 0 0 1 -2.5 2.5h-9a2.5 2.5 0 0 1 -2.5 -2.5v-5.5a2.5 2.5 0 0 1 2.5 -2.5z")
    val Snooze = symbol("2|M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0z", "2|M9.500 9h5l-5 6h5")
    val Reply = symbol("2|M9.500 6L4.500 11l5 5M4.500 11H14a5.500 5.500 0 0 1 5.500 5.500V18")
    val Send = symbol("f|M4 12L3.500 5l17.500 7-17.500 7L4 12h8z")
    val Close = symbol("2|M6 6l12 12M18 6L6 18")
    val Check = symbol("2|M5 12.500l4.500 4.500L19 7.500")
    val Rewind = symbol("f|M19 5.500L10 12l9 6.500zM8.500 5.500h-3v13h3z")
    val Play = symbol("f|M8 5l11 7-11 7z")
    val Pause = symbol("f|M7 5h3.500v14H7zM13.500 5H17v14h-3.500z")
    val Forward = symbol("f|M5 5.500l9 6.500-9 6.500zM15.500 5.500H18.500v13h-3z")
    val Back = symbol("2|M15 5l-7 7 7 7")
    val History = symbol("2|M4 12a8 8 0 1 0 2.600-5.900L4 8.500M4 4v4.500h4.500M12 8v4.300l2.800 1.700")
    val Pin = symbol("2|M9 4h6l-1 6 3.500 3.500H6.500L10 10zM12 13.500V20")
    val Server = symbol("2|M6 4.5h12a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2z", "2|M6 13.5h12a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2z", "2.600|M8 7.500h.01M8 16.500h.01")
    val Bell = symbol("f|M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15z", "2|M10 20.5h4")

    val Bolt = symbol("f|M13.500 2.500L5 13.500h5.500L9.500 21.500 19 10h-6z")
    val Timer = symbol("2|M4.5 13.5a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0z", "2|M12 9.500v4M9.500 3h5")
    val Swipe = symbol("2|M7 13l5-5 5 5M7 18.500l5-5 5 5")
    val Camera = symbol("2|M4 8h4l1.500-2.500h5L16 8h4v11H4z", "2|M8.8 13.2a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0z")
    val Call = symbol("f|M7.500 4L10 8.500 8 10.500a12 12 0 0 0 5.500 5.500l2-2L20 16.500V19a1.800 1.800 0 0 1-2 1.800A15 15 0 0 1 3.200 6 1.800 1.800 0 0 1 5 4z")

    private fun symbol(vararg parts: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            for (part in parts) {
                val (kind, shape) = part.split('|', limit = 2)
                val black = SolidColor(Color.Black)
                if (kind.startsWith("f")) {
                    addPath(addPathNodes(shape), if (kind.endsWith("!")) PathFillType.EvenOdd else PathFillType.NonZero, fill = black)
                } else {
                    addPath(addPathNodes(shape), stroke = black, strokeLineWidth = kind.toFloat(), strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
                }
            }
        }.build()
}
