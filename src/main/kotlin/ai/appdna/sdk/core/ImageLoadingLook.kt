package ai.appdna.sdk.core

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/**
 * What an onboarding image block draws before its picture arrives, the same on iOS, Android and the console
 * (shared fixture `dto_parsing/image_loading_look.fixture.json`):
 *  - loading → a subtle SHIMMER at the block's own size: a neutral grey at [BASE_ALPHA_PCT]% with a lighter band
 *    ([HIGHLIGHT_ALPHA_PCT]%) sweeping across every [PERIOD_MS] ms;
 *  - loading with Reduce Motion (animations off) → the same base fill, STATIC;
 *  - failed → nothing visible, the block keeps its size so the step does not jump;
 *  - loaded → the picture.
 * Before, a loading image was a flat tinted box with a spinner and a failed one kept the box for good.
 */
object ImageLoadingLook {
    const val BASE_ALPHA_PCT = 8
    const val HIGHLIGHT_ALPHA_PCT = 16
    const val PERIOD_MS = 1200

    /** Neutral grey the fill is drawn in; light and dark steps alike, at a low alpha. */
    val INK = Color(0xFF808080)

    /** `phase`: loading | failure | success. Returns shimmer | static | clear | image. */
    fun resolve(phase: String, reduceMotion: Boolean): String = when (phase) {
        "loading" -> if (reduceMotion) "static" else "shimmer"
        "failure" -> "clear"
        else -> "image"
    }

    /** The three numbers every surface shares, as `base|highlight|period`. */
    fun tokens(): String = "$BASE_ALPHA_PCT|$HIGHLIGHT_ALPHA_PCT|$PERIOD_MS"
}

/**
 * The loading fill, filling whatever size the caller gives it (the image block's own frame). [sweepAt] pins the band
 * (0…1 across the block) instead of animating it; tests draw it mid-block, the screen never sets it.
 */
@Composable
fun ImageLoadingShimmer(modifier: Modifier = Modifier, reduceMotion: Boolean = rememberReduceMotion(), sweepAt: Float? = null) {
    val base = ImageLoadingLook.INK.copy(alpha = ImageLoadingLook.BASE_ALPHA_PCT / 100f)
    if (ImageLoadingLook.resolve("loading", reduceMotion) == "static") {
        Box(modifier.background(base).testTag("image_loading.static"))
        return
    }
    val highlight = ImageLoadingLook.INK.copy(alpha = ImageLoadingLook.HIGHLIGHT_ALPHA_PCT / 100f)
    val progress: androidx.compose.runtime.State<Float> = if (sweepAt != null) {
        androidx.compose.runtime.remember(sweepAt) { androidx.compose.runtime.mutableFloatStateOf(sweepAt) }
    } else {
        rememberInfiniteTransition(label = "image_loading").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(ImageLoadingLook.PERIOD_MS, easing = LinearEasing), RepeatMode.Restart),
            label = "image_loading_sweep",
        )
    }
    Box(
        modifier
            .background(base)
            .drawBehind {
                // A band one block-width wide, travelling from fully left of the block to fully right of it.
                val band = size.width
                val x = -band + (size.width + band) * progress.value
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent, 0.5f to highlight, 1f to Color.Transparent,
                        start = Offset(x, 0f), end = Offset(x + band, 0f),
                    ),
                )
            }
            .testTag("image_loading.shimmer"),
    )
}
