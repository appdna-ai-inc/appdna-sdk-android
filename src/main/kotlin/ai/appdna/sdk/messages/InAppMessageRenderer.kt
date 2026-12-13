package ai.appdna.sdk.messages

import ai.appdna.sdk.core.authoredImageSemantics
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.testTag
import ai.appdna.sdk.core.SurfaceColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.core.NetworkImage
import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.core.FontResolver
import ai.appdna.sdk.core.LottieBlock
import ai.appdna.sdk.core.LottieBlockView
import ai.appdna.sdk.core.RiveBlock
import ai.appdna.sdk.core.RiveBlockView
import ai.appdna.sdk.core.VideoBlock as CoreVideoBlock
import ai.appdna.sdk.core.VideoBlockView as CoreVideoBlockView
import ai.appdna.sdk.core.ConfettiOverlay
import ai.appdna.sdk.core.HapticEngine
import ai.appdna.sdk.core.IconView
import ai.appdna.sdk.core.resolveIcon
import ai.appdna.sdk.core.applyBlurBackdrop
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.launch
// Accessibility string resources for in-app message chrome.
import ai.appdna.sdk.R

/**
 * Complete in-app message renderer for Android.
 * Renders banner, modal, fullscreen, and tooltip message types
 * with configurable styling (text_color, button_color, corner_radius, background_color).
 */

@Composable
fun InAppMessageView(
    config: MessageConfig,
    onCTATap: () -> Unit,
    onDismiss: () -> Unit,
    // Optional override; defaults to system setting.
    // Callers (MessageManager / PendingMessageListener) wrap the renderer in a
    // ComposeView that does not host MaterialTheme, so we self-host both the
    // dark-mode read and the MaterialTheme seeding here.
    isDark: Boolean = isSystemInDarkTheme(),
) {
    // Interpolate text fields via TemplateEngine before rendering
    val ctx = ai.appdna.sdk.core.TemplateEngine.buildContext(ai.appdna.sdk.core.TemplateSurface.OTHER)
    val e = ai.appdna.sdk.core.TemplateEngine
    val interpolated = config.content.copy(
        title = config.content.title?.let { e.interpolate(it, ctx) },
        body = config.content.body?.let { e.interpolate(it, ctx) },
        cta_text = config.content.cta_text?.let { e.interpolate(it, ctx) },
        secondary_cta_text = config.content.secondary_cta_text?.let { e.interpolate(it, ctx) },
        dismiss_text = config.content.dismiss_text?.let { e.interpolate(it, ctx) },
    )

    // Apply dark overrides BEFORE handing to the
    // type-specific sub-views, so they see the final resolved colors/images
    // for the current scheme. Mirrors iOS `MessageRenderer.body` which calls
    // `interpolatedContent.resolved(for: colorScheme)`.
    val content = interpolated.resolved(isDark)

    // Seed a MaterialTheme color scheme from the resolved
    // content colors so child Material widgets pick up the brand colors. The
    // sub-views still resolve per-token colors directly off `content` so
    // un-styled spots use the platform fallback rather than a brand color
    // when authors leave a field blank.
    // From the message's own background when it has one, so unset text stays readable in either phone appearance.
    val surface = ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Plain(content.background_color)
    val baseScheme = if (ai.appdna.sdk.onboarding.GoogleMapsAttribution.needsLightInk(surface, isDark)) darkColorScheme() else lightColorScheme()
    val seeded = baseScheme.copy(
        primary = content.button_color?.let { StyleEngine.parseColor(it) } ?: baseScheme.primary,
        surface = content.background_color?.let { StyleEngine.parseColor(it) } ?: baseScheme.surface,
        background = content.background_color?.let { StyleEngine.parseColor(it) } ?: baseScheme.background,
        onSurface = content.text_color?.let { StyleEngine.parseColor(it) } ?: baseScheme.onSurface,
        onBackground = content.text_color?.let { StyleEngine.parseColor(it) } ?: baseScheme.onBackground,
        onPrimary = content.button_text_color?.let { StyleEngine.parseColor(it) } ?: baseScheme.onPrimary,
    ).let {
        // No tonal-elevation tint: a Material card whose colour is `surface` is overlaid with `surfaceTint` by its
        // elevation, which drew an authored white banner or tooltip grey-purple. Tinting the surface with itself
        // leaves it unchanged (a transparent tint would not: `copy(alpha)` turns it into black), so a message's fill
        // is exactly its `background_color`, as on iOS and in the console preview; the elevation stays a shadow.
        it.copy(surfaceTint = it.surface)
    }

    // whether the user may dismiss right now: starts from the policy, flips once `dismiss_delay`
    // has passed, never flips when `dismiss_allowed` is false. Gates the ✕, `dismiss_text`, the backdrop
    // tap and the system back button for all four types.
    val dismissPolicy = MessageDismissPolicy.of(content)
    var dismissUnlocked by remember(dismissPolicy) { mutableStateOf(dismissPolicy.dismissableAtOpen) }
    LaunchedEffect(dismissPolicy) {
        dismissPolicy.unlockAfterSeconds?.let { seconds ->
            delay((seconds * 1000).toLong())
            dismissUnlocked = true
        }
    }
    // Back is ALWAYS consumed here, so the hosting dialog's own cancel never runs: when the user may
    // dismiss, back dismisses through `onDismiss` (the tracked path, as the ✕ does); when not, it does
    // nothing. The hosts make their dialog non-cancelable for the same reason.
    BackHandler(enabled = true) {
        if (dismissUnlocked) onDismiss()
    }

    MaterialTheme(colorScheme = seeded) {
        ai.appdna.sdk.onboarding.SurfaceTheme(surface) {
            when (config.message_type) {
                MessageType.BANNER -> BannerMessageView(content, onCTATap, onDismiss, dismissUnlocked)
                MessageType.MODAL -> ModalMessageView(content, onCTATap, onDismiss, dismissUnlocked)
                MessageType.FULLSCREEN -> FullscreenMessageView(content, onCTATap, onDismiss, dismissUnlocked)
                MessageType.TOOLTIP -> TooltipMessageView(content, onCTATap, onDismiss, dismissUnlocked)
            }
        }
    }
}

/**
 * a close control (the ✕, `dismiss_text`) drawn and tappable only while the user may dismiss.
 * Hidden by alpha rather than removed so one that appears after `dismiss_delay` does not shift the
 * layout; its semantics are cleared so TalkBack does not announce an invisible button.
 */
private fun Modifier.messageDismissControl(visible: Boolean): Modifier =
    if (visible) this else this.alpha(0f).clearAndSetSemantics {}

// MARK: - Banner

@Composable
private fun BannerMessageView(
    content: MessageContent,
    onCTATap: () -> Unit,
    onDismiss: () -> Unit,
    dismissUnlocked: Boolean = true,
) {
    val isTop = content.banner_position != "bottom"
    var isVisible by remember { mutableStateOf(false) }
    val currentView = LocalView.current
    val dismissScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        isVisible = true
        // iOS parity — haptic on appear,
        // matches iOS BannerView.swift:29.
        HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
        content.auto_dismiss_seconds?.let { seconds ->
            if (seconds > 0) {
                delay(seconds * 1000L)
                isVisible = false
                delay(300L)
                onDismiss()
            }
        }
    }

    val textColor = content.text_color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified
    val buttonColor = content.button_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF6366F1)
    // Fall back to MaterialTheme.surface so dark
    // mode picks up the seeded scheme color rather than hard-coded white.
    val bgColor = content.background_color?.let { StyleEngine.parseColor(it) } ?: MaterialTheme.colorScheme.surface
    val cornerRadius = content.corner_radius ?: 12

    Box(modifier = Modifier.fillMaxSize()) {
        // Calibrated spring matches iOS
        // BannerView.swift:30 `withAnimation(.spring(response: 0.4,
        // dampingFraction: 0.8))`. Compose default spring is
        // `StiffnessMediumLow / NoBouncy` — non-bouncy + slower-settling.
        val bannerSpring = spring<IntOffset>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
        val bannerFadeSpring = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
        AnimatedVisibility(
            visible = isVisible,
            enter = slideInVertically(
                initialOffsetY = { if (isTop) -it else it },
                animationSpec = bannerSpring,
            ) + fadeIn(animationSpec = bannerFadeSpring),
            exit = slideOutVertically(
                targetOffsetY = { if (isTop) -it else it },
                animationSpec = bannerSpring,
            ) + fadeOut(animationSpec = bannerFadeSpring),
            modifier = Modifier.align(if (isTop) Alignment.TopCenter else Alignment.BottomCenter),
        ) {
            Card(
                modifier = Modifier
                    // At most the surface column (560dp) wide, centred.
                    .widthIn(max = (SurfaceColumn.MAX_WIDTH + 32f).dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(if (isTop) PaddingValues(top = 8.dp) else PaddingValues(bottom = 8.dp)),
                shape = RoundedCornerShape(cornerRadius.dp),
                colors = CardDefaults.cardColors(containerColor = bgColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Text content
                        Column(modifier = Modifier.weight(1f)) {
                            content.title?.let {
                                ai.appdna.sdk.core.RichText(
                                    text = it,
                                    // #2704 — `text_wrap: "balance"`: the title wraps balanced (`LineBreak.Heading`), as iOS `BalancedWrap`.
                                    style = androidx.compose.material3.LocalTextStyle.current.merge(ai.appdna.sdk.core.TextWrap.style(content.text_wrap)),
                                    // 11 M-35
                                    // — apply title_font_size + font_family
                                    // (parsed but previously ignored).
                                    // Banner title default 15sp matches
                                    // iOS BannerView.swift:49 `.subheadline.bold`
                                    // (.subheadline = 15pt). Was 14.
                                    fontSize = (content.title_font_size ?: 15.0).sp,
                                    // A line height that scales with the size: the theme's default is shorter than a large title, so wrapped lines overlapped.
                                    lineHeight = ((content.title_font_size ?: 15.0) * 1.2).sp,
                                    fontFamily = FontResolver.resolve(content.font_family),
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    // Banner title acts as
                                    // the heading for the message surface.
                                    modifier = Modifier.semantics { heading() },
                                )
                            }
                            content.body?.let {
                                ai.appdna.sdk.core.RichText(
                                    text = it,
                                    fontSize = (content.body_font_size ?: 12.0).sp,
                                    // A line height that scales with the size: the theme's default is shorter than a large title, so wrapped lines overlapped.
                                    lineHeight = ((content.body_font_size ?: 12.0) * 1.2).sp,
                                    fontFamily = FontResolver.resolve(content.font_family),
                                    color = if (textColor != Color.Unspecified)
                                        textColor.copy(alpha = 0.7f)
                                    else Color.Gray,
                                )
                            }
                        }

                        // CTA button with optional icon
                        content.cta_text?.let { ctaText ->
                            Button(
                                onClick = {
                                    // Fire the on_button_tap haptic like modal/fullscreen +
                                    // iOS BannerView; banner CTA silently dropped a configured haptic.
                                    HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
                                    onCTATap()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                                // CTA shape uses
                                // `content.button_corner_radius ?? 8` matching
                                // iOS BannerView.swift:78. Was reusing the
                                // banner card corner_radius — silently dropped
                                // every console-set button_corner_radius.
                                shape = RoundedCornerShape((content.button_corner_radius ?: 8).dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                // CTA icon
                                val ctaIcon = resolveIcon(content.cta_icon)
                                if (ctaIcon != null) {
                                    IconView(ref = ctaIcon, defaultSize = 12f)
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(ctaText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Dismiss button
                        val dismissCd = stringResource(R.string.appdna_a11y_message_close)
                        IconButton(
                            enabled = dismissUnlocked,
                            onClick = {
                                // \u2014 flip visible + delay 300ms so the slide/fade exit plays
                                // before the ComposeView is torn down, matching iOS BannerView + Android's
                                // own banner auto-dismiss path (was tearing down synchronously \u2192 instant).
                                dismissScope.launch {
                                    isVisible = false
                                    delay(300L)
                                    onDismiss()
                                }
                            },
                            // \u2014 close X uses Material Close
                            // icon (was Text glyph); mirrors iOS SF Symbol
                            // `xmark`. a11y label attached for TalkBack.
                            // a 44dp target (was 24dp), the glyph in the ink at 60%.
                            modifier = Modifier
                                .size(ai.appdna.sdk.generated.RenderDefaults.surfaceCloseTarget.dp)
                                .messageDismissControl(dismissUnlocked)
                                .semantics { contentDescription = dismissCd }
                                .testTag(MessageChromeTags.CLOSE),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = null,
                                tint = if (textColor != Color.Unspecified) textColor.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.size(ai.appdna.sdk.generated.RenderDefaults.surfaceCloseGlyph.dp),
                            )
                        }
                    }

                    // Secondary CTA (Gap #18)
                    content.secondary_cta_text?.let { secondaryText ->
                        TextButton(
                            onClick = { onDismiss() },
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                        ) {
                            Text(
                                text = secondaryText,
                                color = if (textColor != Color.Unspecified)
                                    textColor.copy(alpha = 0.6f)
                                else Color(0xFF1A1A1A).copy(alpha = 0.6f),
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Modal

@Composable
private fun ModalMessageView(
    content: MessageContent,
    onCTATap: () -> Unit,
    onDismiss: () -> Unit,
    dismissUnlocked: Boolean = true,
    /** Inside `PresentedSurface`: no backdrop of its own, and the card fills the sheet / card it is drawn in. */
    bare: Boolean = false,
) {
    // A modal authored as a bottom sheet or a card on its own backdrop draws inside PresentedSurface.
    if (!bare) {
        val presented = content.presentation?.style?.let {
            ai.appdna.sdk.core.ResolvedSurfacePresentation.resolve(content.presentation, dismissible = MessageDismissPolicy.of(content).allowed)
        }?.takeIf { !it.isFullscreen }
        if (presented != null) {
            ai.appdna.sdk.core.PresentedSurface(
                presentation = presented,
                onDismiss = { if (dismissUnlocked) onDismiss() },
                fill = content.background_color?.let { StyleEngine.parseColor(it) } ?: Color.White,
            ) { ModalMessageView(content, onCTATap, onDismiss, dismissUnlocked, bare = true) }
            return
        }
    }
    val textColor = content.text_color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified
    val buttonColor = content.button_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF6366F1)
    // Fall back to MaterialTheme.surface so dark
    // mode picks up the seeded scheme color rather than hard-coded white.
    val bgColor = content.background_color?.let { StyleEngine.parseColor(it) } ?: MaterialTheme.colorScheme.surface
    // corner_radius default 12 matches iOS ModalView.swift:134
    // `content.corner_radius ?? 12`. Was 20 — modal cards rendered with
    // dramatically rounder corners than iOS.
    val cornerRadius = content.corner_radius ?: 12
    val currentView = LocalView.current
    var showConfetti by remember { mutableStateOf(false) }

    // Haptic on appear
    LaunchedEffect(Unit) {
        HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
        // Auto-trigger confetti on appear
        if (content.particle_effect?.trigger == "on_appear") {
            showConfetti = true
        }
    }

    // Backdrop
    val backdropInteractionSource = remember { MutableInteractionSource() }
    Box(
        modifier = if (bare) Modifier.fillMaxWidth() else Modifier
            .fillMaxSize()
            .then(
                // Blur backdrop for glassmorphism
                if (content.blur_backdrop != null) {
                    // iOS ModalView keeps a 0.3 black dim UNDER the blur material; Android
                    // had only the blur tint (no dark dim). Layer the dim then the blur, matching iOS.
                    Modifier
                        .background(Color.Black.copy(alpha = 0.3f))
                        .applyBlurBackdrop(content.blur_backdrop, 0f)
                } else {
                    // Non-blur scrim = black @ 0.4, matching iOS ModalView:21 (was 0.5).
                    Modifier.background(Color.Black.copy(alpha = 0.4f))
                }
            )
            // Null indication suppresses Material
            // ripple on the dimmed scrim, matching iOS ModalView.swift:23
            // `.onTapGesture` (no ripple). Was flashing a ripple highlight
            // over the dim layer on tap-to-dismiss.
            .clickable(
                interactionSource = backdropInteractionSource,
                indication = null,
                // a backdrop tap dismisses only while the user may.
                onClick = { if (dismissUnlocked) onDismiss() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Modal card
        Card(
            modifier = if (bare) Modifier.fillMaxWidth() else Modifier
                // The card is at most the surface column (560dp) wide, centred, so it does
                // not stretch across a tablet or an unfolded foldable.
                .widthIn(max = (SurfaceColumn.MAX_WIDTH + 64f).dp)
                .fillMaxWidth()
                // 24dp clear of the screen's top and bottom once the card is as tall as the room (a card that
                // fits is centred, so this moves nothing).
                .padding(horizontal = 32.dp, vertical = 24.dp)
                .clickable(enabled = false, onClick = {}), // Prevent click-through
            shape = RoundedCornerShape(if (bare) 0.dp else cornerRadius.dp),
            colors = CardDefaults.cardColors(containerColor = bgColor),
        ) {
            // the hero is edge-to-edge at the top of the card (clipped by the card's
            // corner radius); the ✕ overlays the card's top-end corner — over the hero when there is one —
            // so there is no empty band above the title; 24dp inner padding; title 22 / body 17 defaults.
            val chrome = messageChrome(content)
            val modalHero = MessageHeroMedia.of(content)
            val pad = ai.appdna.sdk.generated.RenderDefaults.messageModalPadding
            Box {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            /*
             * The hero and copy SCROLL and the buttons stay pinned at the card's foot. The card used to be one column,
             * so a message taller than the room (a long body, or content blocks) grew past the screen or the sheet and
             * its CTA was cut off with nothing to scroll. `weight(1f, fill = false)` gives the copy only the height it
             * needs while it fits (exactly the old card) and the rest of the room, scrolling, once it does not.
             */
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .testTag(MessageChromeTags.COPY_AREA),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Hero: a Lottie, then a Rive, then a video, then the image (MessageHeroMedia); a blank URL is no hero.
                if (modalHero != null) Box(Modifier.fillMaxWidth().testTag(MessageChromeTags.HERO)) {
                    when (modalHero.kind) {
                    "lottie" -> {
                        LottieBlockView(
                            block = LottieBlock(
                                lottie_url = modalHero.url,
                                autoplay = true,
                                loop = true,
                                height = 180f,
                            )
                        )
                    }
                    "rive" -> {
                        RiveBlockView(
                            block = RiveBlock(
                                rive_url = modalHero.url,
                                height = 180f,
                            )
                        )
                    }
                    "video" -> {
                        // Muted and looping with no controls, as iOS draws it.
                        CoreVideoBlockView(
                            block = CoreVideoBlock(
                                video_url = modalHero.url,
                                video_thumbnail_url = content.video_thumbnail_url ?: content.image_url,
                                video_height = 180f,
                                video_corner_radius = 0f,
                                autoplay = true,
                                loop = true,
                                muted = true,
                                controls = false,
                            )
                        )
                    }
                    "image" -> {
                        NetworkImage(
                            url = modalHero.url,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                // No description can be authored for this image, so it is decorative: TalkBack skips it (AuthoredImageAccessibility).
                                .authoredImageSemantics(null),
                            // Edge-to-edge: the hero fills the card's top band.
                            contentScale = ContentScale.Crop,
                        )
                    }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = pad.dp, end = pad.dp, top = pad.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                // Title — with no hero the ✕ sits in the corner beside it, so the title keeps clear of it.
                content.title?.let {
                    val titleSize = content.title_font_size ?: ai.appdna.sdk.generated.RenderDefaults.messageTitleFontSize.toDouble()
                    // With no hero the ✕ (44dp, 6dp in from the corner) reaches 26dp into the 24dp padding,
                    // so the title keeps 28dp clear on both sides (symmetric: it stays centred).
                    Box(Modifier.padding(horizontal = if (modalHero == null) 28.dp else 0.dp)) {
                    ai.appdna.sdk.core.RichText(
                        text = it,
                        // #2704 — `text_wrap: "balance"`: the title wraps balanced (`LineBreak.Heading`), as iOS `BalancedWrap`.
                        style = androidx.compose.material3.LocalTextStyle.current.merge(ai.appdna.sdk.core.TextWrap.style(content.text_wrap)),
                        fontSize = titleSize.sp,
                        // A line height that scales with the size: the theme's default is shorter than a large title, so wrapped lines overlapped.
                        lineHeight = (titleSize * 1.2).sp,
                        fontFamily = FontResolver.resolve(content.font_family),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = textColor,
                        // Modal message title is the screen
                        // heading for accessibility.
                        modifier = Modifier.semantics { heading() },
                    )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Body
                content.body?.let {
                    val bodySize = content.body_font_size ?: ai.appdna.sdk.generated.RenderDefaults.messageBodyFontSize.toDouble()
                    ai.appdna.sdk.core.RichText(
                        text = it,
                        fontSize = bodySize.sp,
                        lineHeight = (bodySize * 1.3).sp,
                        fontFamily = FontResolver.resolve(content.font_family),
                        textAlign = TextAlign.Center,
                        color = if (textColor != Color.Unspecified)
                            textColor.copy(alpha = 0.75f)
                        else ai.appdna.sdk.core.SurfaceChrome.color(chrome.ink2),
                    )
                }

                // Content blocks: feature rows, badges, images, side-by-side buttons, a legal line.
                if (content.content_blocks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    MessageBlocksView(content.content_blocks, onCTATap, onDismiss)
                }
                } // end copy
            } // end scrolling hero + copy

                // The buttons, pinned under the copy: the same padding the one column had, split at the CTA.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = pad.dp, end = pad.dp, bottom = pad.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                // CTA button with optional icon
                content.cta_text?.let { ctaText ->
                    Spacer(modifier = Modifier.height(24.dp))
                    MessagePrimaryCta(content, chrome, ctaText, buttonColor, onClick = {
                        // Haptic on CTA tap
                        HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
                        onCTATap()
                    })
                }

                // Secondary CTA: a quiet text link, not a second button (Gap #18 icon kept).
                content.secondary_cta_text?.let { secondaryText ->
                    Spacer(modifier = Modifier.height(4.dp))
                    MessageQuietLink(secondaryText, chrome, onClick = { onDismiss() }, tag = MessageChromeTags.SECONDARY, icon = content.secondary_cta_icon)
                }

                // Dismiss text
                content.dismiss_text?.let { dismissText ->
                    Spacer(modifier = Modifier.height(4.dp))
                    MessageQuietLink(
                        dismissText, chrome, onClick = onDismiss, tag = MessageChromeTags.DISMISS_TEXT,
                        enabled = dismissUnlocked,
                        modifier = Modifier.messageDismissControl(dismissUnlocked),
                    )
                }
                }
            }
            val modalDismissCd = stringResource(R.string.appdna_a11y_message_close)
            MessageCloseButton(
                content = content,
                tokens = chrome,
                overHero = modalHero != null,
                contentDescription = modalDismissCd,
                onClick = onDismiss,
                enabled = dismissUnlocked,
                modifier = Modifier
                    .align(if (content.closeButtonLeading) Alignment.TopStart else Alignment.TopEnd)
                    .padding(6.dp)
                    .messageDismissControl(dismissUnlocked),
            )
            }
        }

        // Confetti overlay
        if (showConfetti && content.particle_effect != null) {
            ConfettiOverlay(
                effect = content.particle_effect,
                trigger = showConfetti,
            )
        }
    }
}

// MARK: - Fullscreen

/**
 * The full-screen message's hero: Lottie, Rive or video (preferred), else the static image, each
 * followed by its gap. Drawn above the copy in the column, or alone in the leading pane of a split.
 */
@Composable
private fun ColumnScope.FullscreenMessageHero(content: MessageContent) {
            // A Lottie, then a Rive, then a video, then the image (MessageHeroMedia); a blank URL is no hero.
            val hero = MessageHeroMedia.of(content)
            if (hero != null) when (hero.kind) {
                "lottie" -> {
                    LottieBlockView(
                        block = LottieBlock(
                            lottie_url = hero.url,
                            autoplay = true,
                            loop = true,
                            height = 280f,
                        )
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
                "rive" -> {
                    RiveBlockView(
                        block = RiveBlock(
                            rive_url = hero.url,
                            height = 280f,
                        )
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
                "video" -> {
                    CoreVideoBlockView(
                        block = CoreVideoBlock(
                            video_url = hero.url,
                            video_thumbnail_url = content.video_thumbnail_url ?: content.image_url,
                            video_height = 280f,
                            video_corner_radius = 16f,
                            autoplay = true,
                            // It loops with no controls, as iOS draws it.
                            loop = true,
                            muted = true,
                            controls = false,
                        )
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
                "image" -> {
                    NetworkImage(
                        url = hero.url,
                        modifier = Modifier
                            .size(300.dp)
                            .clip(RoundedCornerShape(16.dp))
                            // No description can be authored for this image, so it is decorative: TalkBack skips it (AuthoredImageAccessibility).
                            .authoredImageSemantics(null),
                        contentScale = ContentScale.Fit,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

}

@Composable
private fun FullscreenMessageView(
    content: MessageContent,
    onCTATap: () -> Unit,
    onDismiss: () -> Unit,
    dismissUnlocked: Boolean = true,
) {
    val textColor = content.text_color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified
    val buttonColor = content.button_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF6366F1)
    // Fall back to MaterialTheme.surface so dark
    // mode picks up the seeded scheme color rather than hard-coded white.
    val bgColor = content.background_color?.let { StyleEngine.parseColor(it) } ?: MaterialTheme.colorScheme.surface
    val cornerRadius = content.corner_radius ?: 14
    val currentView = LocalView.current
    var showConfetti by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // iOS parity — haptic on appear,
        // matches iOS FullscreenView.swift:145.
        HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
        if (content.particle_effect?.trigger == "on_appear") {
            showConfetti = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        /*
         * The copy lays out in the surface column (`min(width, 560)`, centred); on a wide
         * window (regular width, ≥ 720dp, wider than tall) a message with hero media AND copy splits:
         * the hero in a leading pane, the title, body and buttons in the trailing one. The rule is
         * shared with iOS and the console (`surface_layout` fixture).
         */
        val hasHero = MessageHeroMedia.of(content) != null
        val chrome = messageChrome(content)
        val hasCopy = content.title != null || content.body != null || content.cta_text != null
        ai.appdna.sdk.core.SurfaceMeasure(modifier = Modifier.fillMaxSize()) { _ ->
        ai.appdna.sdk.core.SurfacePanes(
            splits = ai.appdna.sdk.core.SurfaceLayout.messageSplits("fullscreen", hasHero, hasCopy),
            lead = {
                Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).testTag("appdna_split_lead"),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { FullscreenMessageHero(content) }
                }
            },
        ) { split ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            /*
             * The copy SCROLLS and the CTA stays pinned at the foot. The copy used to sit between two `weight(1f)`
             * spacers, so a message taller than the screen (a long body, or content blocks under it) pushed the CTA
             * off the bottom with nothing to scroll: the message could not be acted on. The copy now takes the room
             * the spacers took, is centred in it while it fits (exactly the old layout), and scrolls once it does not.
             */
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
            val copyAreaMinHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MessageChromeTags.COPY_AREA)
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = copyAreaMinHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
            if (!split) FullscreenMessageHero(content)

            // Title
            content.title?.let {
                ai.appdna.sdk.core.RichText(
                    text = it,
                    // #2704 — `text_wrap: "balance"`: the title wraps balanced (`LineBreak.Heading`), as iOS `BalancedWrap`.
                    style = androidx.compose.material3.LocalTextStyle.current.merge(ai.appdna.sdk.core.TextWrap.style(content.text_wrap)),
                    // 11 M-35
                    // Fullscreen title 34sp matches iOS FullscreenView
                    // .swift:64 `.largeTitle.bold` (.largeTitle = 34pt).
                    // Was 32.
                    // 22sp default (`messageTitleFontSize`); an authored size wins.
                    fontSize = (content.title_font_size ?: ai.appdna.sdk.generated.RenderDefaults.messageTitleFontSize.toDouble()).sp,
                    // A line height that scales with the size: the theme's default is shorter than a large title, so wrapped lines overlapped.
                    lineHeight = ((content.title_font_size ?: ai.appdna.sdk.generated.RenderDefaults.messageTitleFontSize.toDouble()) * 1.2).sp,
                    fontFamily = FontResolver.resolve(content.font_family),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = textColor,
                    // Fullscreen message title is the
                    // screen heading for accessibility.
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Body
            content.body?.let {
                ai.appdna.sdk.core.RichText(
                    text = it,
                    // Fullscreen body 17sp matches iOS FullscreenView
                    // .swift:73 `.body` font (.body = 17pt). Was 16.
                    fontSize = (content.body_font_size ?: ai.appdna.sdk.generated.RenderDefaults.messageBodyFontSize.toDouble()).sp,
                    // A line height that scales with the size: the theme's default is shorter than a large title, so wrapped lines overlapped.
                    lineHeight = ((content.body_font_size ?: ai.appdna.sdk.generated.RenderDefaults.messageBodyFontSize.toDouble()) * 1.3).sp,
                    fontFamily = FontResolver.resolve(content.font_family),
                    textAlign = TextAlign.Center,
                    color = if (textColor != Color.Unspecified)
                        textColor.copy(alpha = 0.75f)
                    else ai.appdna.sdk.core.SurfaceChrome.color(chrome.ink2),
                )
            }

            // Content blocks: feature rows, badges, images, side-by-side buttons, a legal line.
            if (content.content_blocks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Box(Modifier.padding(horizontal = 24.dp)) { MessageBlocksView(content.content_blocks, onCTATap, onDismiss) }
            }
            } // end copy column
            } // end copy area

            // the CTA is anchored to the bottom (above the navigation bar inset),
            // `ctaHeight` tall, `button_corner_radius` (default 14), 17sp semibold; secondary / dismiss are
            // quiet text links under it.
            content.cta_text?.let { ctaText ->
                MessagePrimaryCta(content, chrome, ctaText, buttonColor, onClick = {
                    HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
                    onCTATap()
                })
            }

            content.secondary_cta_text?.let { secondaryText ->
                Spacer(modifier = Modifier.height(4.dp))
                MessageQuietLink(secondaryText, chrome, onClick = { onDismiss() }, tag = MessageChromeTags.SECONDARY, icon = content.secondary_cta_icon)
            }

            content.dismiss_text?.let { dismissText ->
                Spacer(modifier = Modifier.height(4.dp))
                MessageQuietLink(
                    dismissText, chrome, onClick = onDismiss, tag = MessageChromeTags.DISMISS_TEXT,
                    enabled = dismissUnlocked,
                    modifier = Modifier.messageDismissControl(dismissUnlocked),
                )
            }

            Spacer(modifier = Modifier.navigationBarsPadding().height(24.dp))
        }
        } // end SurfacePanes main pane
        } // end SurfaceMeasure

        // Close button
        val fullscreenCloseCd = stringResource(R.string.appdna_a11y_message_close)
        // a 44dp target with a 30dp `closeDisc` (plain → no disc), below the status bar.
        MessageCloseButton(
            content = content,
            tokens = chrome,
            overHero = false,
            contentDescription = fullscreenCloseCd,
            onClick = onDismiss,
            enabled = dismissUnlocked,
            modifier = Modifier
                .align(if (content.closeButtonLeading) Alignment.TopStart else Alignment.TopEnd)
                .statusBarsPadding()
                .padding(8.dp)
                .messageDismissControl(dismissUnlocked),
        )

        // Confetti overlay
        if (showConfetti && content.particle_effect != null) {
            ConfettiOverlay(
                effect = content.particle_effect,
                trigger = showConfetti,
            )
        }
    }
}

// MARK: - Tooltip

@Composable
private fun TooltipMessageView(
    content: MessageContent,
    onCTATap: () -> Unit,
    onDismiss: () -> Unit,
    dismissUnlocked: Boolean = true,
) {
    val textColor = content.text_color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified
    val buttonColor = content.button_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF6366F1)
    // Fall back to MaterialTheme.surface so dark
    // mode picks up the seeded scheme color rather than hard-coded white.
    val bgColor = content.background_color?.let { StyleEngine.parseColor(it) } ?: MaterialTheme.colorScheme.surface
    val cornerRadius = content.corner_radius ?: 12
    val currentView = LocalView.current
    var isDismissed by remember { mutableStateOf(false) }
    val dismissScope = rememberCoroutineScope()

    // iOS parity:
    // - haptic on appear (iOS TooltipView.swift:23)
    // - auto_dismiss_seconds timer (iOS TooltipView.swift:28-33)
    LaunchedEffect(Unit) {
        HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
        content.auto_dismiss_seconds?.let { seconds ->
            if (seconds > 0) {
                delay(seconds * 1000L)
                if (!isDismissed) {
                    isDismissed = true
                    onDismiss()
                }
            }
        }
    }

    // Tooltip is a NON-BLOCKING popover, not a
    // modal. iOS TooltipView.swift:20 uses `Color.black.opacity(0.01)`
    // (tap-through transparent) with NO `.onTapGesture` on the backdrop.
    // Android was rendering 30% opaque scrim AND tap-outside-to-dismiss —
    // visually + behaviorally a modal. Drop both: scrim opacity → 0
    // (transparent, no visual change) + remove `clickable(onDismiss)` so
    // host-app taps fall through. Dismiss remains via inline xmark / cta /
    // auto-dismiss — same surface area as iOS.
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Entry transition matches iOS
        // TooltipView.swift:15-26 `if isVisible { … }.transition(.move(edge:
        // .bottom).combined(with: .opacity))`. Drives a `var isVisible by
        // remember` flipped to true via LaunchedEffect on first composition,
        // so the tooltip slides up + fades in instead of popping in instant.
        var tooltipVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { tooltipVisible = true }
        AnimatedVisibility(
            visible = tooltipVisible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
            ) + fadeIn(
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
            ),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(bottom = 32.dp),
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 280.dp),
                shape = RoundedCornerShape(cornerRadius.dp),
                colors = CardDefaults.cardColors(containerColor = bgColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Title row with xmark close button — matches iOS
                    // TooltipView.swift:56-63 `HStack { Text(title); xmark }`.
                    content.title?.let {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ai.appdna.sdk.core.RichText(
                                text = it,
                                // #2704 — `text_wrap: "balance"`: the title wraps balanced (`LineBreak.Heading`), as iOS `BalancedWrap`.
                                style = androidx.compose.material3.LocalTextStyle.current.merge(ai.appdna.sdk.core.TextWrap.style(content.text_wrap)),
                                // Tooltip title default 15sp matches
                                // iOS TooltipView.swift:44 `.subheadline.bold`
                                // (.subheadline = 15pt). Was 14.
                                fontSize = (content.title_font_size ?: 15.0).sp,
                                // A line height that scales with the size: the theme's default is shorter than a large title, so wrapped lines overlapped.
                                lineHeight = ((content.title_font_size ?: 15.0) * 1.2).sp,
                                fontFamily = FontResolver.resolve(content.font_family),
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Start,
                                color = textColor,
                                // Tooltip title acts as the
                                // heading for the tooltip content.
                                modifier = Modifier.weight(1f).semantics { heading() },
                            )
                            // iOS parity
                            // inline xmark close button mirrors iOS
                            // TooltipView.swift:56-63 so the user has a
                            // visible affordance even if backdrop tap is
                            // blocked or unclear.
                            IconButton(onClick = {
                                // Animate the fade/scale-out before teardown (matches iOS
                                // TooltipView), rather than tearing the ComposeView down instantly.
                                dismissScope.launch {
                                    tooltipVisible = false
                                    delay(300L)
                                    onDismiss()
                                }
                            }, enabled = dismissUnlocked, modifier = Modifier
                                // a 44dp target (was 24dp).
                                .size(ai.appdna.sdk.generated.RenderDefaults.surfaceCloseTarget.dp)
                                .messageDismissControl(dismissUnlocked)
                                .testTag(MessageChromeTags.CLOSE)) {
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close",
                                    tint = if (textColor != Color.Unspecified)
                                        textColor.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    modifier = Modifier.size(ai.appdna.sdk.generated.RenderDefaults.surfaceCloseGlyph.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    // Body — mirror iOS TooltipView.swift:47-51 (no
                    // multilineTextAlignment → leading); centering the
                    // tooltip body diverged from iOS card.
                    content.body?.let {
                        ai.appdna.sdk.core.RichText(
                            text = it,
                            fontSize = (content.body_font_size ?: 12.0).sp,
                            // A line height that scales with the size: the theme's default is shorter than a large title, so wrapped lines overlapped.
                            lineHeight = ((content.body_font_size ?: 12.0) * 1.2).sp,
                            fontFamily = FontResolver.resolve(content.font_family),
                            color = if (textColor != Color.Unspecified)
                                textColor.copy(alpha = 0.7f)
                            else Color.Gray,
                        )
                    }

                    // CTA button with optional icon — corner_radius follows
                    // button_corner_radius (was reusing the tooltip card
                    // corner_radius, diverging from banner/modal/fullscreen).
                    content.cta_text?.let { ctaText ->
                        Spacer(modifier = Modifier.height(12.dp))
                        // The tooltip CTA is a colored TEXT-LINK on iOS (TooltipView:
                        // `button_color` colors the TEXT, no fill/shape), NOT a filled pill like the
                        // other three message types. Android had unified it into a filled Button, so
                        // `button_color` meant the opposite (background fill, white text). Match iOS:
                        // unfilled TextButton, button_color as the text color.
                        TextButton(
                            onClick = {
                                // on_button_tap haptic like modal/fullscreen + iOS TooltipView.
                                HapticEngine.triggerIfEnabled(currentView, content.haptic?.triggers?.on_button_tap, content.haptic)
                                onCTATap()
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                        ) {
                            // CTA icon
                            val ctaIcon = resolveIcon(content.cta_icon)
                            if (ctaIcon != null) {
                                IconView(ref = ctaIcon, defaultSize = 12f)
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(ctaText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = buttonColor)
                        }
                    }

                    // Secondary CTA with optional icon (Gap #18)
                    content.secondary_cta_text?.let { secondaryText ->
                        TextButton(onClick = { onDismiss() }) {
                            val secondaryIcon = resolveIcon(content.secondary_cta_icon)
                            if (secondaryIcon != null) {
                                IconView(ref = secondaryIcon, defaultSize = 13f)
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = secondaryText,
                                color = if (textColor != Color.Unspecified)
                                    textColor.copy(alpha = 0.6f)
                                else Color(0xFF1A1A1A).copy(alpha = 0.6f),
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            // Pointer arrow (Gap #17).
            // — soft drop-shadow matches iOS TooltipView shadow(0.08 opacity).
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .shadow(
                        elevation = 2.dp,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(2.dp),
                        ambientColor = Color.Black.copy(alpha = 0.08f),
                        spotColor = Color.Black.copy(alpha = 0.08f),
                    )
                    .rotate(45f)
                    .offset(y = (-6).dp)
                    .background(bgColor),
            )
        }
        } // AnimatedVisibility — entry transition
    }
}


/**
 * A message's `content_blocks`, drawn by the same block renderer onboarding steps and screens use. A block button's
 * action maps onto the message ([MessageBlockAction]): `next` / `continue` runs the message's primary action,
 * `dismiss` / `skip` / `close` closes it; a `link` is opened by the block renderer itself and keeps the message open.
 */
@Composable
internal fun MessageBlocksView(blocks: List<ai.appdna.sdk.onboarding.ContentBlock>, onCTATap: () -> Unit, onDismiss: () -> Unit) {
    val toggleValues = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val inputValues = remember { androidx.compose.runtime.mutableStateMapOf<String, Any>() }
    // Centred, as the message's title and body are and as iOS's VStack places them: a badge or a hugging block sits
    // in the middle of the card, not against its leading edge (the release-2 walk showed the badge left on Android).
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (block in blocks) {
            ai.appdna.sdk.onboarding.RenderBlock(
                block = block,
                onAction = { action ->
                    when (MessageBlockAction.resolve(action)) {
                        MessageBlockAction.PRIMARY -> onCTATap()
                        MessageBlockAction.DISMISS -> onDismiss()
                        MessageBlockAction.LINK, MessageBlockAction.IGNORED -> Unit
                    }
                },
                toggleValues = toggleValues,
                inputValues = inputValues,
            )
        }
    }
}

/** How a block action resolves inside a message. Mirror of iOS `MessageBlockAction`; pinned by `message_content_blocks`. */
enum class MessageBlockAction(val value: String) {
    PRIMARY("primary"), DISMISS("dismiss"), LINK("link"), IGNORED("ignored");
    companion object {
        fun resolve(action: String): MessageBlockAction = when (action) {
            "next", "continue" -> PRIMARY
            "dismiss", "skip", "close" -> DISMISS
            "link", "open_url" -> LINK
            else -> IGNORED
        }
    }
}
