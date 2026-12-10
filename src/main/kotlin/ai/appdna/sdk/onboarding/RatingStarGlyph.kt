package ai.appdna.sdk.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect

/**
 * The rating block's star, drawn as the console draws it: the 24-unit five-point star (points 2…22) filled and outlined
 * with a 2-unit stroke, so the star reaches the edges of its `star_size` box. An empty star is the outline alone, in the
 * empty colour; a half star fills its left half. The Material star the block drew before sits inside a 2-unit margin of
 * its 24-unit box, so a `star_size` 22 star was about 18 dp wide where the console's is about 22.
 */
internal object RatingStarGlyph {
    /** The star's ten corners in its 24-unit box, outer and inner in turn, from the top point. */
    val POINTS = floatArrayOf(
        12f, 2f, 15.09f, 8.26f, 22f, 9.27f, 17f, 14.14f, 18.18f, 21.02f,
        12f, 17.77f, 5.82f, 21.02f, 7f, 14.14f, 2f, 9.27f, 8.91f, 8.26f,
    )
    const val STROKE_UNITS = 2f
    const val MITER_LIMIT = 4f

    fun path(scale: Float): Path = Path().apply {
        moveTo(POINTS[0] * scale, POINTS[1] * scale)
        var i = 2
        while (i < POINTS.size) { lineTo(POINTS[i] * scale, POINTS[i + 1] * scale); i += 2 }
        close()
    }
}

/** One star: [fill] 1 = full, 0.5 = left half, 0 = empty (outline in [emptyColor]). */
@Composable
internal fun RatingStar(fill: Float, filledColor: Color, emptyColor: Color, modifier: Modifier) {
    Canvas(modifier) {
        val scale = size.minDimension / 24f
        val dx = (size.width - 24f * scale) / 2f
        val dy = (size.height - 24f * scale) / 2f
        val star = RatingStarGlyph.path(scale).apply { translate(Offset(dx, dy)) }
        if (fill > 0f) {
            clipRect(right = if (fill >= 1f) size.width else dx + 12f * scale) { drawPath(star, filledColor) }
        }
        drawPath(
            star,
            color = if (fill > 0f) filledColor else emptyColor,
            style = Stroke(width = RatingStarGlyph.STROKE_UNITS * scale, join = StrokeJoin.Miter, miter = RatingStarGlyph.MITER_LIMIT),
        )
    }
}
