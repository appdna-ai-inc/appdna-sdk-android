package ai.appdna.sdk.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import kotlin.math.roundToInt

/**
 * How a paywall (`layout.presentation`) or a modal in-app message (`content.presentation`) is presented over the app:
 * full screen (the default, unchanged), a bottom sheet or a centred card, with its backdrop. Mirror of iOS
 * `SurfacePresentation` and the console's `resolvePresentation`; pinned by the shared `surface_presentation` fixture.
 */
data class SurfacePresentationConfig(
    val style: String? = null,
    val height: String? = null,
    val backdrop: String? = null,
    val backdropColor: String? = null,
    val backdropOpacity: Double? = null,
    val cornerRadius: Double? = null,
    val grabHandle: Boolean? = null,
    val dragToDismiss: Boolean? = null,
    val tapBackdropToDismiss: Boolean? = null,
) {
    companion object {
        fun fromMap(raw: Any?): SurfacePresentationConfig? {
            val m = raw as? Map<*, *> ?: return null
            return SurfacePresentationConfig(
                style = m["style"] as? String,
                height = m["height"] as? String,
                backdrop = m["backdrop"] as? String,
                backdropColor = m["backdrop_color"] as? String,
                backdropOpacity = (m["backdrop_opacity"] as? Number)?.toDouble(),
                cornerRadius = (m["corner_radius"] as? Number)?.toDouble(),
                grabHandle = m["grab_handle"] as? Boolean,
                dragToDismiss = m["drag_to_dismiss"] as? Boolean,
                tapBackdropToDismiss = m["tap_backdrop_to_dismiss"] as? Boolean,
            )
        }
    }
}

data class ResolvedSurfacePresentation(
    /** "fullscreen" | "bottom_sheet" | "centered_card" */
    val style: String,
    /** "fit" | "medium" | "large" */
    val height: String,
    val blur: Boolean,
    val backdropColor: String,
    val backdropOpacity: Double,
    val cornerRadius: Double,
    val grabHandle: Boolean,
    val dragToDismiss: Boolean,
    val tapBackdropToDismiss: Boolean,
) {
    val isFullscreen: Boolean get() = style == "fullscreen"

    companion object {
        const val MEDIUM_FRACTION = 0.5f
        const val LARGE_FRACTION = 0.9f
        private val STYLES = setOf("fullscreen", "bottom_sheet", "centered_card")
        private val HEIGHTS = setOf("fit", "medium", "large")

        fun resolve(c: SurfacePresentationConfig?, dismissible: Boolean): ResolvedSurfacePresentation {
            val style = c?.style?.takeIf { it in STYLES } ?: "fullscreen"
            val height = c?.height?.takeIf { it in HEIGHTS } ?: "fit"
            val op = c?.backdropOpacity?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.4
            val r = c?.cornerRadius?.takeIf { it.isFinite() }?.coerceIn(0.0, 40.0) ?: if (style == "centered_card") 16.0 else 20.0
            val raw = c?.backdropColor?.trim()?.removePrefix("#")
            val hex = if (raw != null && (raw.length == 6 || raw.length == 8) && raw.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) "#" + raw.uppercase() else "#000000"
            return ResolvedSurfacePresentation(
                style = style, height = height, blur = c?.backdrop == "blur",
                backdropColor = hex, backdropOpacity = op,
                cornerRadius = if (style == "fullscreen") 0.0 else r,
                grabHandle = style == "bottom_sheet" && (c?.grabHandle ?: true),
                dragToDismiss = style == "bottom_sheet" && dismissible && (c?.dragToDismiss ?: true),
                tapBackdropToDismiss = style != "fullscreen" && dismissible && (c?.tapBackdropToDismiss ?: true),
            )
        }
    }
}

object SurfacePresentationTags {
    const val BACKDROP = "appdna_surface_backdrop"
    const val SHEET = "appdna_surface_sheet"
    const val CARD = "appdna_surface_card"
    const val GRAB_HANDLE = "appdna_surface_grab_handle"
}

/**
 * Draws [content] presented as a sheet or a card over a dim (or blurred) backdrop; full screen draws [content] alone.
 * [greedy] content (a paywall, which scrolls) takes the medium / large height even when `fit` is asked for.
 */
@Composable
fun PresentedSurface(
    presentation: ResolvedSurfacePresentation,
    onDismiss: () -> Unit,
    greedy: Boolean = false,
    fill: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    if (presentation.isFullscreen) { content(); return }
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(280)) }
    val backdrop = StyleEngine.parseColor(presentation.backdropColor).copy(alpha = presentation.backdropOpacity.toFloat())
    // #2463 — a Blur backdrop blurs the app behind the window where the platform can (Android 12+, cross-window blur
    // on), as iOS's material does; then the colour stays at its authored opacity. Elsewhere: the stronger dim.
    val windowBlurred = rememberWindowBlurBehind(presentation.blur)
    val backdropAlpha = BlurBackdrop.alpha(presentation.blur, presentation.backdropOpacity, windowBlurred)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxH = maxHeight * (if (presentation.height == "medium") ResolvedSurfacePresentation.MEDIUM_FRACTION else ResolvedSurfacePresentation.LARGE_FRACTION)
        val fixed = presentation.height != "fit" || greedy
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = shown.value }
                .background(backdrop.copy(alpha = backdropAlpha))
                .testTag(SurfacePresentationTags.BACKDROP)
                .clickable(remember { MutableInteractionSource() }, indication = null) {
                    if (presentation.tapBackdropToDismiss) onDismiss()
                },
        )
        val radius = presentation.cornerRadius.dp
        if (presentation.style == "bottom_sheet") {
            val slide = (1f - shown.value) * constraints.maxHeight
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .widthIn(max = 600.dp).fillMaxWidth()
                    .offset { IntOffset(0, (slide + drag.value.coerceAtLeast(0f)).roundToInt()) }
                    .clip(RoundedCornerShape(topStart = radius, topEnd = radius))
                    .background(fill)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { }
                    .pointerInput(presentation.dragToDismiss) {
                        if (!presentation.dragToDismiss) return@pointerInput
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (drag.value > 120.dp.toPx()) onDismiss() else scope.launch { drag.animateTo(0f) }
                            },
                        ) { _, dy -> scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } }
                    }
                    .then(if (fixed) Modifier.height(maxH) else Modifier.heightIn(max = maxH))
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag(SurfacePresentationTags.SHEET),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (presentation.grabHandle) {
                    Box(
                        Modifier.padding(top = 8.dp, bottom = 4.dp).size(width = 36.dp, height = 5.dp)
                            .clip(RoundedCornerShape(50)).background(Color.Gray.copy(alpha = 0.45f))
                            .testTag(SurfacePresentationTags.GRAB_HANDLE),
                    )
                }
                Box(Modifier.fillMaxWidth()) { content() }
            }
        } else {
            Box(
                Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
                    .widthIn(max = 600.dp).fillMaxWidth()
                    .graphicsLayer { val s = 0.94f + 0.06f * shown.value; scaleX = s; scaleY = s }
                    .then(if (fixed) Modifier.height(maxH) else Modifier.heightIn(max = maxH))
                    .clip(RoundedCornerShape(radius))
                    .clickable(remember { MutableInteractionSource() }, indication = null) { }
                    .testTag(SurfacePresentationTags.CARD),
            ) { content() }
        }
    }
}


/**
 * #2463 — the backdrop colour's alpha. A Blur backdrop on a window the platform really blurs keeps the authored opacity
 * (the blur does the work, as on iOS); a Blur the platform cannot draw falls back to a stronger dim (+0.25), as before.
 */
object BlurBackdrop {
    fun alpha(blur: Boolean, opacity: Double, windowBlurred: Boolean): Float =
        if (blur && !windowBlurred) (opacity.toFloat() + 0.25f).coerceAtMost(1f) else opacity.toFloat()

    /** Blur radius behind the window, in px, for a given density (iOS's ultra-thin material reads as about 20pt). */
    fun radiusPx(density: Float): Int = (20f * density).toInt()
}

/**
 * Sets FLAG_BLUR_BEHIND on the window this surface is drawn in (a paywall activity, a message dialog) when [enabled]
 * and the device supports cross-window blur; clears it when the surface leaves. Returns whether the window is blurred.
 */
@Composable
private fun rememberWindowBlurBehind(enabled: Boolean): Boolean {
    val view = LocalView.current
    val window: android.view.Window? = remember(view) {
        (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            ?: generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }
                .filterIsInstance<android.app.Activity>().firstOrNull()?.window
    }
    val supported = enabled && window != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        (view.context.getSystemService(android.content.Context.WINDOW_SERVICE) as? android.view.WindowManager)?.isCrossWindowBlurEnabled == true
    DisposableEffect(supported, window) {
        if (supported && window != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = BlurBackdrop.radiusPx(view.resources.displayMetrics.density) }
        }
        onDispose {
            if (supported && window != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
        }
    }
    return supported
}
