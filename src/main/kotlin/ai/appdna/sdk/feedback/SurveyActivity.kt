package ai.appdna.sdk.feedback

// Re-wrap interpolated options as ImmutableList for Compose stability.
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material3.IconButton
import ai.appdna.sdk.core.authoredImageSemantics
import kotlinx.collections.immutable.toImmutableList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.core.NetworkImage
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ai.appdna.sdk.feedback.views.*
// Accessibility string resources for survey chrome.
import ai.appdna.sdk.R
import ai.appdna.sdk.core.FontResolver
import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.core.LottieBlock
import ai.appdna.sdk.core.LottieBlockView
import ai.appdna.sdk.core.ConfettiOverlay
import ai.appdna.sdk.core.HapticEngine
import ai.appdna.sdk.core.applyBlurBackdrop
import androidx.compose.ui.platform.LocalView

/**
 * Activity to render survey UI using Jetpack Compose.
 * Supports bottom_sheet, modal, and fullscreen presentations.
 */
class SurveyActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge so Compose receives IME inset changes
        // via `imePadding()` + `safeDrawingPadding()` modifiers in SurveyScreen.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)

        val surveyId = intent.getStringExtra(EXTRA_SURVEY_ID) ?: run {
            finish()
            return
        }

        val launch = pendingLaunch
        this.launch = launch
        val config = launch?.config ?: run {
            // Process-death recovery.
            // After OS killed the process, the static `pendingSurveyConfig`
            // is gone but the OS recreates this Activity from savedInstanceState.
            // Notify analytics + delegate before silent finish() so the host
            // can recover (e.g. show retry banner).
            // A survey submitted before the process died was completed and reported then: nothing to dismiss.
            if (savedInstanceState != null && !savedInstanceState.getBoolean(STATE_SUBMITTED)) {
                try {
                    ai.appdna.sdk.AppDNA.track("survey_dismissed", mapOf(
                        "survey_id" to surveyId,
                        "reason" to "process_death",
                    ) + ai.appdna.sdk.AppDNA.servedSurveyContentStamp(surveyId))
                    ai.appdna.sdk.AppDNA.surveys.surveyListener?.onSurveyDismissed(surveyId)
                } catch (e: Throwable) {
                    ai.appdna.sdk.Log.warning { "Survey process-death recovery delegate fire failed: ${e.message}" }
                }
            }
            finish()
            return
        }

        val qaCallback = questionAnsweredCallback
        val presentation = config.appearance.presentation

        // Apply presentation style
        when (presentation) {
            "bottom_sheet" -> {
                window.setBackgroundDrawableResource(android.R.color.transparent)
            }
            "modal" -> {
                window.setBackgroundDrawableResource(android.R.color.transparent)
            }
            // "fullscreen" -> default full activity
        }

        // Submit reports Completed at once; the thank-you stays up on its own and [onThankYouDone] closes it. Closing
        // it sooner (Back, a tap outside) goes through the same lifecycle, which never turns it into a dismissal.
        val lifecycle = launch.lifecycle
        val onComplete: (List<SurveyAnswer>) -> Unit = { answers -> lifecycle.submit(answers) }
        val onDismiss: (Int) -> Unit = { answeredCount ->
            cleanup()
            lifecycle.dismiss(answeredCount)
        }
        val onThankYouDone: () -> Unit = {
            cleanup()
            lifecycle.close()
        }

        // System back: when on a question past the first, decrement
        // instead of dismissing. iOS SurveyRenderer pops the question stack on
        // swipe-back; Android maps that to the system back button. The Compose
        // recomposition reads `currentQuestionIndex` from the companion field
        // which is updated by SurveyScreen's "Back" button click handler too.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val cb = surveyBackHandler
                if (cb != null && cb.invoke()) return
                // `dismiss_allowed: false`: Back on the first screen does nothing until Submit (iOS: the sheet refuses a
                // swipe). The ✕, "Not now" and a tap outside are already hidden or ignored for such a survey.
                if (SurveyDismissLock.locked(config.appearance.dismissAllowed, lifecycle.submitted)) return
                // No question to step back to → dismiss.
                isEnabled = false
                @Suppress("DEPRECATION")
                onBackPressedDispatcher.onBackPressed()
                // Read live answered count
                // from provider so dismiss event reports real progress
                // (parity with iOS SurveyRenderer.swift:253-255 which
                // reads `answers.count` at the dismiss callsite).
                val answered = surveyAnsweredCountProvider?.invoke() ?: 0
                cleanup()
                lifecycle.dismiss(answered)
            }
        })

        setContent {
            // Read system color scheme at the
            // Compose root and propagate to renderers so dark-mode overrides
            // on the survey theme apply when the user has dark mode enabled.
            val isDark = isSystemInDarkTheme()
            // Build a MaterialTheme color scheme seeded with
            // the resolved (light/dark-merged) survey theme colors when the
            // console author supplied them, so child Material widgets
            // (TextField, ProgressIndicator, etc.) pick up the brand colors
            // without each composable having to re-thread them. The renderer
            // still resolves per-token colors via [SurveyAppearance.resolveTheme]
            // for full fidelity.
            val resolved = config.appearance.resolveTheme(isDark)
            // From the survey's own background when it has one, so unset text stays readable in either phone appearance.
            val surface = ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Plain(resolved?.backgroundColor)
            val baseScheme = if (ai.appdna.sdk.onboarding.GoogleMapsAttribution.needsLightInk(surface, isDark)) darkColorScheme() else lightColorScheme()
            val seeded = baseScheme.copy(
                primary = resolved?.accentColor?.let { parseColor(it) } ?: baseScheme.primary,
                surface = resolved?.backgroundColor?.let { parseColor(it) } ?: baseScheme.surface,
                background = resolved?.backgroundColor?.let { parseColor(it) } ?: baseScheme.background,
                onSurface = resolved?.textColor?.let { parseColor(it) } ?: baseScheme.onSurface,
                onBackground = resolved?.textColor?.let { parseColor(it) } ?: baseScheme.onBackground,
            )
            MaterialTheme(colorScheme = seeded) {
                when (presentation) {
                    "bottom_sheet" -> BottomSheetSurveyWrapper(config, onComplete, onDismiss, qaCallback, isDark, onThankYouDone)
                    "modal" -> ModalSurveyWrapper(config, onComplete, onDismiss, qaCallback, isDark, onThankYouDone)
                    else -> SurveyScreen(config, onComplete, onDismiss, qaCallback, isDark, onThankYouDone = onThankYouDone)
                }
            }
        }
    }

    /** What this activity was launched for; null after a process death. */
    private var launch: Launch? = null

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SUBMITTED, launch?.lifecycle?.submitted == true)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Finished by something other than the survey (a task cleared by the host) while the thank-you was up.
        if (isFinishing) launch?.lifecycle?.close()
    }

    private fun cleanup() {
        // Only this activity's own launch: a survey shown as this one closes has already queued the next.
        if (pendingLaunch === launch) pendingLaunch = null
        finish()
    }

    internal class Launch(val config: SurveyConfig, val lifecycle: SurveyLifecycle)

    companion object {
        private const val EXTRA_SURVEY_ID = "survey_id"
        private const val STATE_SUBMITTED = "appdna_survey_submitted"
        private var pendingLaunch: Launch? = null

        /** Test seam: the launched survey's lifecycle. */
        internal fun pendingLifecycleForTest(): SurveyLifecycle? = pendingLaunch?.lifecycle

        /** Test seam: end the launched survey with [result], as the activity does, without composing it. */
        internal fun finishLaunchedForTest(result: SurveyResult) {
            val launch = pendingLaunch ?: return
            pendingLaunch = null
            when (result) {
                is SurveyResult.Completed -> { launch.lifecycle.submit(result.answers); launch.lifecycle.close() }
                is SurveyResult.Dismissed -> launch.lifecycle.dismiss(result.answeredCount)
            }
        }
        internal var questionAnsweredCallback: ((String, String, Any) -> Unit)? = null

        /**
         * Set by SurveyScreen so the Activity's back-press
         * callback can decrement question index instead of dismissing the
         * Activity. Returns true when the question pointer was decremented;
         * false means we're on the first (or only) question and the host
         * should fall through to dismiss.
         */
        @Volatile internal var surveyBackHandler: (() -> Boolean)? = null

        /**
         * Provider for live answered count so
         * Activity-level system-back dismiss can pass the real count to
         * `SurveyResult.Dismissed(answeredCount)` instead of hardcoding 0.
         * iOS SurveyRenderer.swift:253-255 reads `answers.count` at the
         * dismiss callsite. Without this, Android `survey_dismissed` events
         * always reported `questions_answered: 0` regardless of partial
         * progress — broke abandonment funnels mixing platforms.
         */
        @Volatile internal var surveyAnsweredCountProvider: (() -> Int)? = null

        /**
         * Drop pending captures
         * on SDK shutdown so SurveyConfig + callback closures don't leak.
         * Called from `AppDNA.shutdown()`.
         */
        @JvmStatic
        internal fun clearActiveLaunches() {
            pendingLaunch?.lifecycle?.abandon()
            pendingLaunch = null
            questionAnsweredCallback = null
            surveyBackHandler = null
            surveyAnsweredCountProvider = null
        }

        @JvmStatic
        fun launch(context: Context, surveyId: String, config: SurveyConfig, callback: (SurveyResult) -> Unit) =
            launch(context, surveyId, config, onClosed = {}, callback = callback)

        /** [callback] is told the result once, at Submit or at the dismissal; [onClosed] when a thank-you leaves. */
        internal fun launch(
            context: Context,
            surveyId: String,
            config: SurveyConfig,
            onClosed: () -> Unit,
            callback: (SurveyResult) -> Unit,
        ) {
            pendingLaunch = Launch(config, SurveyLifecycle(callback, onClosed))
            val intent = Intent(context, SurveyActivity::class.java).apply {
                putExtra(EXTRA_SURVEY_ID, surveyId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

@Composable
fun SurveyScreen(
    config: SurveyConfig,
    onComplete: (List<SurveyAnswer>) -> Unit,
    onDismiss: (Int) -> Unit,
    onQuestionAnswered: ((String, String, Any) -> Unit)? = null,
    // Optional override; defaults to the system
    // setting when not supplied. Activity callers pass an explicit value so
    // the resolved theme matches the MaterialTheme color scheme they seeded.
    isDark: Boolean = isSystemInDarkTheme(),
    /**
     * A bottom sheet sizes to the question on screen: the survey takes its content's height and the question
     * area scrolls only once the sheet's cap is reached. Full screen and the modal keep filling their window with the
     * question centred.
     */
    fitContent: Boolean = false,
    /** The thank-you has been read: take the survey off the screen. [onComplete] was called at Submit. */
    onThankYouDone: () -> Unit = {},
) {
    var currentIndex by remember { mutableIntStateOf(0) }
    // `survey_question_answered` once per question answered, not once per keystroke.
    val answerEvents = remember { SurveyAnswerEvents() }
    val answers = remember { mutableStateMapOf<String, SurveyAnswer>() }

    // Saveable: an activity recreated in the thank-you (dark mode, language, font size) shows the thank-you again, not
    // question 1 of a survey already submitted.
    var showCompletion by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // The thank-you's text, chosen at submit from the respondent's branch (SurveyThankYou).
    var completionText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    // Survey intro Lottie 2s gating.
    // iOS SurveyRenderer.swift:157-161 holds an `showIntro` state that flips
    // to false 2s after the first render, replacing the intro animation with
    // the first question. Without this gate, Android stacked the intro Lottie
    // on top of question 1 indefinitely.
    var showIntro by remember {
        mutableStateOf(config.appearance.introLottieUrl != null && !showCompletion)
    }
    LaunchedEffect(Unit) {
        if (showIntro) {
            kotlinx.coroutines.delay(2000L)
            showIntro = false
        }
    }

    val currentView = LocalView.current
    // The hold closes the survey; it reports nothing (Submit did). Restarts with the thank-you after a recreation.
    val thankYouDone by rememberUpdatedState(onThankYouDone)
    LaunchedEffect(showCompletion) {
        if (showCompletion) {
            val animated = config.appearance.thankyouLottieUrl != null || config.appearance.thankyouParticleEffect != null
            kotlinx.coroutines.delay(SurveyThankYou.holdMs(animated))
            thankYouDone()
        }
    }
    val visibleQuestions by remember {
        derivedStateOf {
            config.questions.filter { q ->
                val showIf = q.showIf ?: return@filter true
                // A show_if whose questionId is blank references no real question
                // (half-configured condition, or one left on the first question
                // where nothing precedes it) — treat as no condition and SHOW,
                // else the survey silently renders with no visible questions.
                if (showIf.questionId.isNullOrBlank()) return@filter true
                val prev = answers[showIf.questionId] ?: return@filter false
                showIf.answerIn.any { ai.appdna.sdk.core.ConditionEvaluator.valuesEqual(prev.answer, it) }
            }
        }
    }

    // Register a back-handler so the Activity's
    // OnBackPressedDispatcher can decrement question index instead of
    // dismissing. Cleared on dispose so the handler doesn't survive
    // SurveyScreen recompositions across surveys.
    DisposableEffect(Unit) {
        val back: () -> Boolean = {
            // Back to the first question of the previous screen (several questions can share one). The thank-you has
            // no question to step back to: Back closes it.
            val first = SurveyPages.range(visibleQuestions, currentIndex).first
            if (first > 0 && !showCompletion) {
                currentIndex = SurveyPages.start(visibleQuestions, first - 1)
                true
            } else {
                false
            }
        }
        SurveyActivity.surveyBackHandler = back
        // Expose live answered count so the
        // Activity-level system-back dismiss callsite can pass the real
        // count to SurveyResult.Dismissed instead of hardcoding 0.
        val count: () -> Int = { answers.size }
        SurveyActivity.surveyAnsweredCountProvider = count
        onDispose {
            // Only this survey's own: the next one may already have set its own.
            if (SurveyActivity.surveyBackHandler === back) SurveyActivity.surveyBackHandler = null
            if (SurveyActivity.surveyAnsweredCountProvider === count) SurveyActivity.surveyAnsweredCountProvider = null
        }
    }
    // The questions on this screen: `currentIndex` is a screen's first question, and consecutive visible questions
    // with its page share the screen (SurveyPages). A question with no page is a screen of its own.
    val pageRange: IntRange = if (currentIndex < visibleQuestions.size) SurveyPages.range(visibleQuestions, currentIndex)
        else currentIndex until currentIndex
    val pageStarts = SurveyPages.starts(visibleQuestions)
    val pageNumber = (pageStarts.indexOfLast { it <= pageRange.first }.takeIf { it >= 0 } ?: 0) + 1
    val pageCount = maxOf(1, pageStarts.size)

    // Resolve the theme for the current scheme.
    // In dark mode, fields set on `theme.dark` override the matching field
    // on `theme.light`; unset dark fields fall back to light (sparse merge).
    // Mirrors iOS `SurveyRenderer.theme` accessor.
    val theme = config.appearance.resolveTheme(isDark)
    // Scheme-aware fallback colors so an unstyled survey still
    // looks correct in dark mode (matches iOS defaults #1a1a1a / #FFFFFF).
    val bgColor = theme?.backgroundColor?.let { parseColor(it) }
        ?: if (isDark) Color(0xFF1A1A1A) else Color.White
    // Unstyled text takes its ink from the survey's authored background (a gradient counts as busy), and follows the
    // phone only when none is authored — the shared surface-ink rule (`dto_parsing/screen_surface_ink`), as on iOS.
    val inkBackdrop = if ((theme?.gradient?.stops?.size ?: 0) >= 2) ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Busy
        else ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Plain(theme?.backgroundColor)
    val textColor = theme?.textColor?.let { parseColor(it) }
        ?: if (ai.appdna.sdk.onboarding.GoogleMapsAttribution.needsLightInk(inkBackdrop, isDark)) Color.White else Color(0xFF1A1A1A)
    val accentColor = theme?.accentColor?.let { parseColor(it) } ?: Color(0xFF6366F1)
    val buttonColor = theme?.buttonColor?.let { parseColor(it) } ?: Color(0xFF6366F1)
    // Resolved button_text_color, used as the contrasting label on the accent-filled
    // selected state of yes/no + NPS (avoids white-on-white when accent is white).
    val buttonTextColor = theme?.buttonTextColor?.let { parseColor(it) } ?: Color.White
    val fontFamily = theme?.fontFamily?.let { FontResolver.resolve(it) }
    // every chrome colour (option strokes, the selected state, captions, the progress
    // track, the CTA height) derived from the survey's own background / ink / accent unless authored.
    // A gradient passes its FIRST stop; an unauthored ink passes the surface-ink fallback it resolved to.
    val chrome = remember(theme, isDark, textColor) {
        val bgHex = theme?.gradient?.stops?.takeIf { it.size >= 2 }?.firstOrNull()?.color
            ?: theme?.backgroundColor
            ?: if (isDark) "#1A1A1A" else "#FFFFFF"
        val inkHex = theme?.textColor ?: if (textColor == Color.White) "#FFFFFF" else "#1A1A1A"
        val tokens = ai.appdna.sdk.core.SurfaceChrome.resolve(
            background = bgHex,
            text = inkHex,
            accent = theme?.accentColor,
            optionStrokeColor = theme?.optionStrokeColor,
            optionStrokeWidth = theme?.optionStrokeWidth,
            optionSelectedColor = theme?.optionSelectedColor,
            progressTrackColor = theme?.progressTrackColor,
            progressFillColor = theme?.progressFillColor,
            ctaHeight = theme?.ctaHeight,
            inputBackgroundColor = theme?.inputBackgroundColor,
            inputBorderColor = theme?.inputBorderColor,
            inputBorderWidth = theme?.inputBorderWidth,
            inputFocusColor = theme?.inputFocusColor,
            inputTextColor = theme?.inputTextColor,
            inputPlaceholderColor = theme?.inputPlaceholderColor,
            inputCornerRadius = theme?.inputCornerRadius,
        )
        ai.appdna.sdk.feedback.views.SurveyChrome(
            tokens = tokens,
            ink = textColor,
            accent = accentColor,
            requiredMarker = theme?.resolvedRequiredMarker ?: "none",
            subtitleFontSize = theme?.resolvedSubtitleFontSize ?: 15.0,
            subtitleColor = theme?.subtitleColor?.let { parseColor(it) },
            subtitleFontFamily = fontFamily,
            inputWidthAuthored = theme?.inputBorderWidth?.isFinite() == true,
        )
    }
    val containerRadius = (config.appearance.cornerRadius ?: 0).dp
    // Gradient + button_gradient. Mirrors
    // iOS SurveyRenderer.swift:84-100 StyleEngine.linearGradient. Two
    // brushes consumed by host background and Submit/Next button.
    val backgroundBrush: androidx.compose.ui.graphics.Brush? = remember(theme?.gradient) {
        ai.appdna.sdk.core.BackgroundGradient.brush(theme?.gradient)
    }
    // theme.button_gradient applied to the
    // Next + Submit primary CTAs matching iOS SurveyRenderer.swift:94-100,
    // 233, 243 `buttonBackground(enabled:)`. Was parsed (SurveyConfig.kt:
    // 663) but never read. Surveys silently dropped author button_gradient
    // while paywalls + onboarding honored it.
    val buttonBrush: androidx.compose.ui.graphics.Brush? = remember(theme?.buttonGradient) {
        ai.appdna.sdk.core.BackgroundGradient.brush(theme?.buttonGradient)
    }
    // `theme.text_align` for question text.
    val themeTextAlign: TextAlign = when (theme?.textAlign?.lowercase()) {
        "left", "leading", "start" -> TextAlign.Start
        "right", "trailing", "end" -> TextAlign.End
        "center" -> TextAlign.Center
        // the default question is start-aligned (was centred).
        else -> TextAlign.Start
    }
    // theme.questionFontSize. Default: 22sp semibold (was 18sp).
    val themeQuestionFontSize: androidx.compose.ui.unit.TextUnit =
        theme?.questionFontSize?.sp ?: ai.appdna.sdk.generated.RenderDefaults.surveyQuestionFontSize.sp
    // theme.fontWeight string → FontWeight.
    val themeFontWeight: FontWeight = when (theme?.fontWeight?.lowercase()) {
        "regular", "normal" -> FontWeight.Normal
        "medium" -> FontWeight.Medium
        "semibold" -> FontWeight.SemiBold
        "bold" -> FontWeight.Bold
        "black", "extrabold" -> FontWeight.ExtraBold
        else -> FontWeight.SemiBold
    }

    // Every required question on the screen is answered.
    val canAdvance = if (currentIndex < visibleQuestions.size) {
        // an info item is never required and never answered.
        pageRange.all { i -> val q = visibleQuestions[i]; q.isInfo || !q.required || answers.containsKey(q.id) }
    } else false

    val customColors = MaterialTheme.colorScheme.copy(
        onSurface = textColor,
        onBackground = textColor
    )

    val customTypography = fontFamily?.let { ff ->
        val base = MaterialTheme.typography
        base.copy(
            bodyLarge = base.bodyLarge.copy(fontFamily = ff),
            bodyMedium = base.bodyMedium.copy(fontFamily = ff),
            bodySmall = base.bodySmall.copy(fontFamily = ff),
            titleLarge = base.titleLarge.copy(fontFamily = ff),
            titleMedium = base.titleMedium.copy(fontFamily = ff),
            labelLarge = base.labelLarge.copy(fontFamily = ff),
        )
    } ?: MaterialTheme.typography

    MaterialTheme(colorScheme = customColors, typography = customTypography) {
    androidx.compose.runtime.CompositionLocalProvider(ai.appdna.sdk.feedback.views.LocalSurveyChrome provides chrome) {
    Column(
        modifier = Modifier
            .then(if (fitContent) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
            // IME insets so keyboard pushes content up; safe
            // drawing keeps content out of system bars while the survey
            // itself paints the background edge-to-edge.
            .imePadding()
            // A bottom sheet is not under the status bar: only its bottom and sides keep clear of the system bars. The
            // full safe-drawing padding put a status-bar-tall empty band between the grab handle and the progress bar.
            .then(
                if (fitContent) Modifier.windowInsetsPadding(
                    androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(
                        androidx.compose.foundation.layout.WindowInsetsSides.Bottom + androidx.compose.foundation.layout.WindowInsetsSides.Horizontal,
                    ),
                ) else Modifier.safeDrawingPadding(),
            )
            .clip(RoundedCornerShape(topStart = containerRadius, topEnd = containerRadius))
            // Prefer gradient brush when
            // theme.gradient is configured; falls back to bgColor.
            .let { mod ->
                val brush = backgroundBrush
                if (brush != null) mod.background(brush) else mod.background(bgColor)
            }
            .applyBlurBackdrop(theme?.blurBackdrop)
            // In a sheet the progress bar sits just under the grab handle, as on iOS.
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp, top = if (fitContent) 12.dp else 24.dp)
            // The survey stays ONE centred column, `min(width, 560)`, on a wide window
            // (a tablet, an unfolded foldable): one question at a time, whose answer controls (the
            // 0–10 row, stars, choices) read at phone proportions, and nothing to put beside it.
            // The background above still fills the window.
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = ai.appdna.sdk.core.SurfaceColumn.MAX_WIDTH.dp)
            .fillMaxWidth()
            .testTag("appdna_survey_column"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Intro Lottie shows
        // ALONE (replaces question UI) for 2s, mirrors iOS showIntro gate.
        // NOTE: R86 Lens C F2 intro-hide fade-out deferred — early-bail
        // via `return@Column` after rendering intro is incompatible with
        // AnimatedVisibility's exit-only-when-not-rendered pattern; safer
        // to leave the instant hide than to refactor the bail path.
        if (showIntro && config.appearance.introLottieUrl != null) {
            Spacer(Modifier.weight(1f))
            LottieBlockView(
                // Intro Lottie height 120dp
                // matches iOS SurveyRenderer.swift:154 `height: 120`. Was
                // 200 — Android rendered 67% taller than iOS for the same
                // intro_lottie_url. Visible regression side-by-side.
                block = LottieBlock(
                    lottie_url = config.appearance.introLottieUrl,
                    autoplay = true,
                    loop = false,
                    height = 120f,
                )
            )
            Spacer(Modifier.weight(1f))
            return@Column
        }

        // the optional header bar: Back, the title, ✕ (iOS `surveyHeader`).
        val headerTitle = config.appearance.headerTitle
        val headerDrawsBack = headerTitle != null && config.appearance.headerBack
        if (headerTitle != null && !showCompletion) {
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(bottom = 8.dp).testTag("appdna_survey_header")) {
                Text(
                    headerTitle, color = textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp).semantics { heading() },
                )
                if (headerDrawsBack && pageRange.first > 0) {
                    IconButton(
                        onClick = { currentIndex = SurveyPages.start(visibleQuestions, pageRange.first - 1) },
                        modifier = Modifier.align(Alignment.CenterStart).testTag("appdna_survey_header_back"),
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = textColor) }
                }
                if (config.appearance.dismissAllowed) {
                    IconButton(
                        onClick = { onDismiss(answers.size) },
                        modifier = Modifier.align(Alignment.CenterEnd).testTag("appdna_survey_header_close"),
                    ) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = textColor) }
                }
            }
        }

        // Progress
        // Hide the whole question UI (progress + question + nav + "Not now") once the
        // thank-you celebration starts, matching iOS SurveyRenderer's `if showThankYou {..} else {..}`.
        // Android left the final question + Submit + "Not now" visible+interactive during the 2.5s window.
        if (config.appearance.showProgress && visibleQuestions.isNotEmpty() && !showCompletion) {
            // Animate progress fill via
            // `animateFloatAsState` (300ms tween) matching iOS SwiftUI
            // ProgressView's implicit ~0.35s easeInOut animation on value
            // change at SurveyRenderer.swift:186. Was passing raw Float
            // each recomposition — bar snapped instantly between segments
            // while iOS smoothly fills. Onboarding ProgressBar already
            // uses the same pattern at OnboardingActivity.kt:~1167.
            val targetProgress = pageNumber.toFloat() / pageCount
            val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 300),
                label = "survey_progress",
            )
            // 4dp, track = mix(ink, bg, 0.88), fill = accent (or the authored
            // progress_track_color / progress_fill_color). Was Material's default near-white track.
            LinearProgressIndicator(
                progress = animatedProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
                    .height(ai.appdna.sdk.generated.RenderDefaults.surveyProgressHeight.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .testTag(SURVEY_PROGRESS_TAG),
                color = chrome.progressFill,
                trackColor = chrome.progressTrack,
            )
        }

        // The questions on screen, left forward (Next / Submit): each typed answer is tracked now, once.
        fun trackLeaving() {
            for (i in pageRange) {
                val leaving = visibleQuestions.getOrNull(i) ?: continue
                answerEvents.leaving(leaving.id)?.let { e -> onQuestionAnswered?.invoke(e.questionId, e.type, e.answer) }
            }
        }

        // The question SCROLLS, and the navigation below it stays pinned. The question used to sit between two
        // `weight(1f)` spacers in a plain Column, so a question taller than the room (a 6-option choice in the 60% bottom
        // sheet, or a question image) pushed Back / Next / "Not now" off the sheet with nothing to scroll: the survey
        // could not be finished. It takes the room the spacers took, is centred in it while it fits (as before), and
        // scrolls once it does not.
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier.weight(1f, fill = !fitContent).fillMaxWidth().testTag("appdna_survey_question_area"),
        ) {
        // A fitted sheet has no room to centre in: the question takes its own height.
        val questionAreaMinHeight = if (fitContent) 0.dp else maxHeight
        // Under a header / progress bar a question that fits starts at the top; otherwise it is centred.
        val questionAlignment = SurveyQuestionAlignment.resolve(config.appearance.headerTitle, config.appearance.showProgress)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = questionAreaMinHeight)
                .padding(top = if (questionAlignment == SurveyQuestionAlignment.TOP) 8.dp else 0.dp)
                .testTag("appdna_survey_question_column_${questionAlignment.wire}"),
            verticalArrangement = if (questionAlignment == SurveyQuestionAlignment.TOP) Arrangement.Top else Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        // Current question
        if (currentIndex < visibleQuestions.size && !showCompletion) {
        // Every question on the screen, in order, 28dp apart (one question: exactly the single-question layout).
        for ((k, qi) in pageRange.withIndex()) {
            val question = visibleQuestions[qi]
            if (k > 0) Spacer(Modifier.height(28.dp))
            androidx.compose.runtime.key(question.id) {
            val answer = answers[question.id]

            val onAnswer: (SurveyAnswer) -> Unit = { ans ->
                answers[question.id] = ans
                // Once per question answered: a typed answer is tracked when the user moves on (see SurveyAnswerEvents).
                answerEvents.changed(question.id, question.type, ans.answer)?.let { e ->
                    onQuestionAnswered?.invoke(e.questionId, e.type, e.answer)
                }
                // Haptic on option select
                HapticEngine.triggerIfEnabled(
                    currentView,
                    config.appearance.haptic?.triggers?.on_option_select,
                    config.appearance.haptic,
                )
            }

            // Gap #20 — resolve question text style from appearance token
            // Apply theme-level text
            // align + question font size + font weight on top of the
            // appearance-token-resolved style. Mirrors iOS SurveyRenderer.swift
            // theme.text_align / questionFontSize / fontWeight.
            val questionTextStyle = StyleEngine.applyTextStyle(
                MaterialTheme.typography.titleMedium,
                config.appearance.questionTextStyle
            ).copy(
                textAlign = themeTextAlign,
                fontSize = themeQuestionFontSize,
                fontWeight = themeFontWeight,
            ).merge(ai.appdna.sdk.core.TextWrap.style(theme?.textWrap)) // `theme.text_wrap: balance`

            // Render question.imageUrl
            // (iOS SurveyRenderer.swift:193-197 MediaImageView maxHeight 140).
            // Above the question unless it is drawn beside the title (SurveyQuestionTitle) or the item is an info item,
            // which draws its own image.
            if (!question.imageUrl.isNullOrBlank() && question.imagePosition == SurveyQuestionImagePosition.TOP && !question.isInfo &&
                question.imageStyle == SurveyQuestionImageStyle.AVATAR) {
                // `image_style: avatar`: a small circle at the leading edge, above the question.
                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    NetworkImage(
                        url = question.imageUrl,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(SurveyQuestionImageStyle.AVATAR_DP.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .testTag(SurveyQuestionImageStyle.AVATAR_TAG)
                            .authoredImageSemantics(null),
                    )
                }
            } else if (!question.imageUrl.isNullOrBlank() && question.imagePosition == SurveyQuestionImagePosition.TOP && !question.isInfo) {
                NetworkImage(
                    url = question.imageUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .heightIn(max = 140.dp)
                        .padding(bottom = 12.dp)
                        // No description can be authored for this image, so it is decorative: TalkBack skips it (AuthoredImageAccessibility).
                        .authoredImageSemantics(null),
                )
            }

            // Interpolate question text, option text, NPS labels
            val tCtx = ai.appdna.sdk.core.TemplateEngine.buildContext(ai.appdna.sdk.core.TemplateSurface.OTHER)
            val te = ai.appdna.sdk.core.TemplateEngine
            val q = question.copy(
                text = te.interpolate(question.text, tCtx),
                subtitle = question.subtitle?.let { te.interpolate(it, tCtx) },
                npsConfig = question.npsConfig?.copy(
                    lowLabel = question.npsConfig.lowLabel?.let { te.interpolate(it, tCtx) },
                    highLabel = question.npsConfig.highLabel?.let { te.interpolate(it, tCtx) }
                ),
                // Interpolate Likert anchor labels too so
                // template tokens like "{{user.name}}" work consistently
                // with the NPS path.
                likertConfig = question.likertConfig?.copy(
                    lowLabel = question.likertConfig.lowLabel?.let { te.interpolate(it, tCtx) },
                    highLabel = question.likertConfig.highLabel?.let { te.interpolate(it, tCtx) },
                ),
                // Re-wrap as ImmutableList after interpolation
                // map (SurveyQuestion.options is ImmutableList<QuestionOption>?).
                options = question.options?.map { opt ->
                    opt.copy(text = te.interpolate(opt.text, tCtx))
                }?.toImmutableList()
            )

            when (q.type) {
                // Thread the resolved theme colors so the selected score honors accent_color.
                "nps" -> NpsQuestionView(q, answer, onAnswer, questionTextStyle, accentColor, buttonTextColor, textColor)
                "csat" -> CsatQuestionView(q, answer, onAnswer, questionTextStyle)
                // Thread the resolved accent so filled rating icons honor accent_color.
                "rating" -> RatingQuestionView(q, answer, onAnswer, questionTextStyle, accentColor)
                // Gap #21 — pass optionStyle to choice views
                "single_choice" -> SingleChoiceView(q, answer, onAnswer, questionTextStyle, config.appearance.optionStyle)
                "multi_choice" -> MultiChoiceView(q, answer, onAnswer, questionTextStyle, config.appearance.optionStyle)
                "free_text" -> FreeTextView(q, answer, onAnswer, questionTextStyle)
                // Thread the resolved theme colors so the selected button honors accent_color.
                "yes_no" -> YesNoView(q, answer, onAnswer, questionTextStyle, accentColor, buttonTextColor, textColor)
                "emoji_scale" -> EmojiScaleView(q, answer, onAnswer, questionTextStyle)
                // Likert scale (numeric scale with optional
                // anchor labels). Accept both `likert` (canonical) and
                // `scale` (legacy alias) so older console payloads still
                // render on newer SDKs.
                "likert", "scale" -> LikertQuestionView(q, answer, onAnswer, questionTextStyle)
                // static content on the screen: no answer.
                "info" -> ai.appdna.sdk.feedback.views.SurveyInfoItemView(q)
            }
            } // end key
        } // end the screen's questions
        }
        }
        }

        // Navigation
        if (!showCompletion) {
        Row(
            // A fitted sheet has no centring room above the buttons, so the last option needs its own gap (16 dp, the
            // rhythm between options); it sat flush against Back / Next.
            modifier = Modifier.fillMaxWidth().padding(top = if (fitContent) 16.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // the selection counter beside the CTA ("Choose up to 3  2/3").
            pageRange.map { visibleQuestions[it] }.firstOrNull { it.type == "multi_choice" && it.maxSelections != null }?.let { limited ->
                val max = limited.maxSelections ?: 0
                @Suppress("UNCHECKED_CAST")
                val n = (answers[limited.id]?.answer as? List<*>)?.size ?: 0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp).testTag("appdna_survey_selection_counter"),
                ) {
                    limited.selectionCaption?.let { Text(it, color = chrome.ink2, fontSize = 13.sp, maxLines = 2, modifier = Modifier.padding(end = 6.dp)) }
                    Text("$n/$max", color = if (n >= max) accentColor else textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (pageRange.first > 0 && !headerDrawsBack) {
                val backCd = stringResource(R.string.appdna_a11y_survey_back)
                TextButton(
                    // To the first question of the previous screen.
                    onClick = { currentIndex = SurveyPages.start(visibleQuestions, pageRange.first - 1) },
                    // Explicit a11y label so TalkBack
                    // announces "Previous question" instead of just "Back".
                    modifier = Modifier.semantics { contentDescription = backCd },
                ) {
                    Text("Back", color = accentColor, fontSize = 17.sp)
                }
            }

            // ONE primary CTA filling the row — `ctaHeight` tall (52dp default,
            // `cta_height` 44…72), 14dp radius, 17sp semibold, and 40% opacity while disabled (the CTA
            // is disabled until a required question is answered, which is why no marker is needed).
            val isLast = pageRange.last + 1 >= visibleQuestions.size
                val submitOnClick: () -> Unit = submit@{
                        if (showCompletion) return@submit
                        trackLeaving()
                        // Haptic on submit
                        HapticEngine.triggerIfEnabled(
                            currentView,
                            config.appearance.haptic?.triggers?.on_form_submit,
                            config.appearance.haptic,
                        )
                        showCompletion = true
                        if (config.appearance.thankyouParticleEffect != null) {
                            HapticEngine.triggerIfEnabled(
                                currentView,
                                "success",
                                config.appearance.haptic,
                            )
                        }
                        val allAnswers = visibleQuestions.mapNotNull { answers[it.id] }
                        // EVERY submit shows a thank-you, and the survey closes when it has been read (the
                        // LaunchedEffect above). The answers are reported NOW: reported after the hold, they were lost
                        // when the user left during it.
                        completionText = SurveyThankYou.text(config, allAnswers, config.appearance.thankYouText)
                        onComplete(allAnswers)
                }
            val nextOnClick: () -> Unit = {
                HapticEngine.triggerIfEnabled(currentView, config.appearance.haptic?.triggers?.on_step_advance, config.appearance.haptic)
                trackLeaving()
                // To the first question after this screen.
                currentIndex = SurveyPages.end(visibleQuestions, pageRange.first)
            }
            val ctaCd = stringResource(if (isLast) R.string.appdna_a11y_survey_submit else R.string.appdna_a11y_survey_next)
            val ctaShape = RoundedCornerShape(ai.appdna.sdk.generated.RenderDefaults.surfaceCtaRadius.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (pageRange.first > 0) 8.dp else 0.dp)
                    .height(chrome.tokens.ctaHeight.dp)
                    .alpha(if (canAdvance) 1f else ai.appdna.sdk.generated.RenderDefaults.surfaceDisabledOpacityPct / 100f)
                    .clip(ctaShape)
                    .let { m -> val brush = buttonBrush; if (brush != null) m.background(brush) else m.background(buttonColor) }
                    .clickable(enabled = canAdvance, role = androidx.compose.ui.semantics.Role.Button) {
                        if (isLast) submitOnClick() else nextOnClick()
                    }
                    .semantics { contentDescription = ctaCd }
                    .testTag(SURVEY_CTA_TAG),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (isLast) "Submit" else "Next",
                    color = buttonTextColor,
                    fontSize = ai.appdna.sdk.generated.RenderDefaults.surfaceCtaFontSize.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        } // end if (!showCompletion) — hide the nav Row during the thank-you celebration

        // Dismiss
        if (config.appearance.dismissAllowed && !showCompletion && headerTitle == null) {
            val dismissCd = stringResource(R.string.appdna_a11y_survey_dismiss)
            TextButton(
                onClick = { onDismiss(answers.size) },
                modifier = Modifier
                    .padding(top = 8.dp)
                    // "Not now" is the visible label;
                    // the a11y label disambiguates as "Dismiss survey".
                    .semantics { contentDescription = dismissCd },
            ) {
                // a quiet INK-2 text link under the CTA (was Color.Gray).
                Text("Not now", color = chrome.ink2, fontSize = 15.sp, modifier = Modifier.testTag(SURVEY_NOT_NOW_TAG))
            }
        }

        // Thank-you Lottie on completion: Interpolated thank-you text
        // Fade-in matches iOS withAnimation at
        // SurveyRenderer.swift:373 (showThankYou). Was popping in instantly.
        // rememberReduceMotion gating happens via the AnimationModifiers
        // helpers; here we use a small tween directly since AnimatedVisibility
        // uses its own enter/exit specs and survey thank-you is a one-shot.
        AnimatedVisibility(
            visible = showCompletion,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(150)),
        ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (config.appearance.thankyouLottieUrl != null) {
                Spacer(Modifier.height(8.dp))
                LottieBlockView(
                    // Thank-you Lottie height
                    // 140dp matches iOS SurveyRenderer.swift:171 `height: 140`.
                    // Was 100 — Android rendered 30% shorter than iOS for
                    // the same thankyou_lottie_url.
                    block = LottieBlock(
                        lottie_url = config.appearance.thankyouLottieUrl,
                        autoplay = true,
                        loop = false,
                        height = 140f,
                    )
                )
            } else {
                // No authored animation: a check in the survey's accent, so the thank-you reads as done (iOS: the same).
                Spacer(Modifier.height(24.dp))
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(44.dp),
                )
            }
            val thankCtx = ai.appdna.sdk.core.TemplateEngine.buildContext(ai.appdna.sdk.core.TemplateSurface.OTHER)
            val thankText = ai.appdna.sdk.core.TemplateEngine.interpolate(
                completionText ?: config.appearance.thankYouText ?: SurveyThankYou.DEFAULT_TEXT, thankCtx
            )
            Text(
                text = thankText,
                // Mirror iOS SurveyRenderer.swift:180 `.font(.title2.bold())`
                // (~22pt). titleMedium is 16sp — visibly smaller on Android.
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
            )
        } // Column
        } // AnimatedVisibility

        // Confetti on completion
        if (showCompletion && config.appearance.thankyouParticleEffect != null) {
            ConfettiOverlay(
                effect = config.appearance.thankyouParticleEffect,
                trigger = showCompletion,
            )
        }
    }
    } // LocalSurveyChrome
    } // MaterialTheme
}

/**
 * The ONE colour parser. Delegates to [StyleEngine.parseColor] — see the note on
 * `PaywallActivity.parseHexColor`. This copy read 8-char hex as ARGB (iOS reads RGBA) and fell
 * back to `Color.White` on a string it could not read, which was a THIRD answer to the same
 * question: the paywall copy said black, the core engine says transparent, iOS says transparent.
 */
private fun parseColor(hex: String): Color = StyleEngine.parseColor(hex)

internal const val SURVEY_CTA_TAG = "appdna_survey_cta"
internal const val SURVEY_PROGRESS_TAG = "appdna_survey_progress"
internal const val SURVEY_NOT_NOW_TAG = "appdna_survey_not_now"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BottomSheetSurveyWrapper(
    config: SurveyConfig,
    onComplete: (List<SurveyAnswer>) -> Unit,
    onDismiss: (Int) -> Unit,
    onQuestionAnswered: ((String, String, Any) -> Unit)? = null,
    isDark: Boolean = isSystemInDarkTheme(),
    /** See [SurveyScreen]. */
    onThankYouDone: () -> Unit = {},
) {
    // Resolve dark-merged theme for the wrapper
    // chrome (sheet container background) so it matches the inner survey.
    val theme = config.appearance.resolveTheme(isDark)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                // Read live answered count from
                // SurveyScreen's provider (set in DisposableEffect) so the
                // backdrop-tap dismiss reports real progress, not 0. Mirrors
                // iOS SurveyRenderer.swift:253-255 reading `answers.count`.
                if (config.appearance.dismissAllowed) {
                    val answered = SurveyActivity.surveyAnsweredCountProvider?.invoke() ?: 0
                    onDismiss(answered)
                }
            }
            // The keyboard's height is taken off the bottom, so what this wrapper centres or pins sits above it.
            .imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        // While the keyboard is up the sheet sits ABOVE it (the wrapper is padded for the IME below) and takes the room
        // that is left, so the field and Submit / Back / Not now stay visible; a tap there no longer lands on a key.
        // The keyboard is up when it takes room at the bottom. `isImeVisible` reads true where no inset has ever been
        // dispatched (a host that is not edge to edge, a test window), which would pin the sheet at 95% for good.
        val imeUp = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        Column(
            modifier = Modifier
                // The sheet is centred and no wider than the survey column plus its padding.
                .widthIn(max = (ai.appdna.sdk.core.SurfaceColumn.MAX_WIDTH + 48f).dp)
                .fillMaxWidth()
                // The sheet takes the question's own height, up to 90% of the window. A fixed 60% sheet cut a
                // five-option question with no sign that it scrolled, and left an empty band under a short one. The
                // wrap comes BEFORE the clip and the fill, so the rounded top sits on the content.
                .then(
                    if (imeUp) Modifier.fillMaxHeight(0.95f)
                    else Modifier.fillMaxHeight(SURVEY_SHEET_MAX_FRACTION).wrapContentHeight(Alignment.Bottom),
                )
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(
                    theme?.backgroundColor?.let { parseColor(it) }
                        ?: if (isDark) Color(0xFF1A1A1A) else Color.White
                )
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            // Grabber handle
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.Gray.copy(alpha = 0.4f))
            )
            SurveyScreen(
                config = config,
                onComplete = onComplete,
                onDismiss = onDismiss,
                onQuestionAnswered = onQuestionAnswered,
                isDark = isDark,
                fitContent = !imeUp,
                onThankYouDone = onThankYouDone,
            )
        }
    }
}

/** The tallest a bottom-sheet survey grows before its question scrolls (iOS: the sheet's maximum detent). */
internal const val SURVEY_SHEET_MAX_FRACTION = 0.9f

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModalSurveyWrapper(
    config: SurveyConfig,
    onComplete: (List<SurveyAnswer>) -> Unit,
    onDismiss: (Int) -> Unit,
    onQuestionAnswered: ((String, String, Any) -> Unit)? = null,
    isDark: Boolean = isSystemInDarkTheme(),
    /** See [SurveyScreen]. */
    onThankYouDone: () -> Unit = {},
) {
    // Resolve dark-merged theme for the modal chrome.
    val theme = config.appearance.resolveTheme(isDark)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                // Read live answered count from
                // SurveyScreen's provider (set in DisposableEffect) so the
                // backdrop-tap dismiss reports real progress, not 0. Mirrors
                // iOS SurveyRenderer.swift:253-255 reading `answers.count`.
                if (config.appearance.dismissAllowed) {
                    val answered = SurveyActivity.surveyAnsweredCountProvider?.invoke() ?: 0
                    onDismiss(answered)
                }
            }
            // The keyboard's height is taken off the bottom, so what this wrapper centres or pins sits above it.
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        val imeUp = androidx.compose.foundation.layout.WindowInsets.isImeVisible
        Column(
            modifier = Modifier
                // At most the survey column (560dp) wide; 90% of the window below that.
                .widthIn(max = (ai.appdna.sdk.core.SurfaceColumn.MAX_WIDTH / 0.9f).dp)
                .fillMaxWidth(0.9f)
                .fillMaxHeight(if (imeUp) 0.95f else 0.7f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    theme?.backgroundColor?.let { parseColor(it) }
                        ?: if (isDark) Color(0xFF1A1A1A) else Color.White
                )
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            SurveyScreen(
                config = config,
                onComplete = onComplete,
                onDismiss = onDismiss,
                onQuestionAnswered = onQuestionAnswered,
                isDark = isDark,
                onThankYouDone = onThankYouDone,
            )
        }
    }
}

