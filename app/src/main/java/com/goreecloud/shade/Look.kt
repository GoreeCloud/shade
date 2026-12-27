// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme

/** The approved Dusk colors. */
@Immutable
internal data class Dusk(
    val night: Boolean, val page: Color, val ink: Color, val soft: Color, val line: Color, val tone: Color, val on: Color, val onInk: Color,
    val dock: Color, val dockInk: Color, val dockTone: Color, val dockOn: Color, val dockOnInk: Color, val field: Color,
)

private val Day = Dusk(
    false, Color(0xFFFBF9FF), Color(0xFF1D1742), Color(0xFF574D7C), Color(0xFFE3DDF7), Color(0xFFECE6FF), Color(0xFF543DE0), Color.White,
    Color(0xFF1D1742), Color(0xFFF1EDFF), Color(0xFF352B78), Color(0xFFACA3FF), Color(0xFF1C0A78), Color.White,
)
private val Night = Dusk(
    true, Color(0xFF100D2E), Color(0xFFF1EDFF), Color(0xFFC4BBE8), Color(0xFF2B245C), Color(0xFF282159), Color(0xFFACA3FF), Color(0xFF1C0A78),
    Color(0xFF2B2468), Color(0xFFF1EDFF), Color(0xFF40378C), Color(0xFFACA3FF), Color(0xFF1C0A78), Color(0xFF241D52),
)
internal val LocalDusk = staticCompositionLocalOf { Day }

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) = Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Figtree, inside the app so that nothing is fetched. License: assets/licenses/Figtree-OFL.txt. */
internal val Figtree = FontFamily(figtree(FontWeight.Normal), figtree(FontWeight.Medium), figtree(FontWeight.SemiBold), figtree(FontWeight.Bold))

/** Someone who switched animations off in Android gets none here. */
internal fun calm(context: Context) = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

@Composable
internal fun ShadeLook(night: Boolean, calm: Boolean, content: @Composable () -> Unit) {
    val dusk = if (night) Night else Day
    GoreeCloudExpressiveTheme(customAccent = Color(0xFF543DE0), darkTheme = night, reduceMotion = calm) {
        CompositionLocalProvider(LocalDusk provides dusk, LocalTextStyle provides TextStyle(fontFamily = Figtree, color = dusk.ink), content = content)
    }
}

private fun shape(d: String): Path = PathParser().parsePathString(d).toPath()

/** The sky over the water behind the clock, by day and by night. It is drawn on a 384 wide grid, [tall] high. */
@Composable
internal fun BoxScope.Scene(tall: Float, night: Boolean) {
    val y = (tall * .8f).toInt()
    val hills = shape("M0 ${y - 14}C40 ${y - 40} 70 ${y - 34} 104 ${y - 12}C140 ${y - 46} 176 ${y - 44} 214 ${y - 6}L236 ${y + 6}H0z")
    val far = shape("M384 ${y - 30}C350 ${y - 36} 330 ${y - 8} 300 ${y - 2}L250 ${y + 4}H384z")
    val near = shape("M0 ${y + 4}C60 ${y - 18} 96 ${y - 4} 150 ${y + 4}z")
    val glow = shape("M262 ${y + 5}h48M270 ${y + 13}h34M256 ${y + 22}h52")
    val moon = shape("M6 -22A23 23 0 1 0 21 9A19 19 0 0 1 6 -22z")
    val sky = if (night) listOf(Color(0xFF0D0A2C), Color(0xFF241B66), Color(0xFF4A3A9E)) else listOf(Color(0xFF33237F), Color(0xFF8A4FC4), Color(0xFFFF9E7A))
    val hill = if (night) Color(0xFF2F2478) else Color(0xFF7B45A8)
    val front = if (night) Color(0xFF1D1656) else Color(0xFF4A2C86)
    val sea = if (night) Color(0xFF141046) else Color(0xFF2B1F6B)
    val shine = if (night) Color(0xFF8E80DC) else Color(0xFFFFC58E)
    Canvas(Modifier.matchParentSize()) {
        drawRect(Brush.verticalGradient(0f to sky[0], .62f to sky[1], 1f to sky[2]))
        // Wide screens get a wider picture. The height always fits.
        val wide = size.width / 384f
        val high = size.height / tall
        clipRect {
            scale(wide, high, Offset.Zero) {
                val even = high / wide
                if (night) {
                    for ((sx, sy, r) in STARS) drawOval(Color.White, Offset(sx - r * even, sy * tall / 200 - r), Size(2 * r * even, 2 * r), alpha = .8f)
                    translate(306f, if (tall < 200) 86f else 112f) { scale(even, 1f, Offset.Zero) { drawPath(moon, Color(0xFFF4EFFF)) } }
                } else drawOval(Color(0xFFFFE9B0), Offset(286 - 38 * even, y - 48f), Size(76 * even, 76f))
                drawPath(hills, hill); drawPath(far, hill); drawPath(near, front)
                drawRect(sea, Offset(0f, y.toFloat()), Size(384f, tall - y + 2))
                drawPath(glow, shine, alpha = .75f, style = Stroke(3f, cap = StrokeCap.Round))
            }
        }
    }
}

private val STARS = listOf(
    Triple(30f, 30f, 1.2f), Triple(96f, 18f, 1f), Triple(168f, 40f, 1.4f), Triple(214f, 22f, 1f), Triple(250f, 64f, 1.2f),
    Triple(350f, 26f, 1f), Triple(366f, 84f, 1.4f), Triple(190f, 92f, 1f), Triple(140f, 70f, 1f),
)
