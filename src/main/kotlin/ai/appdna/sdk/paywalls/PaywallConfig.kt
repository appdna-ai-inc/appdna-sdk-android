package ai.appdna.sdk.paywalls

import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import ai.appdna.sdk.core.TypedRead
import ai.appdna.sdk.core.bool
import ai.appdna.sdk.core.looseStr
import ai.appdna.sdk.core.num
import ai.appdna.sdk.core.numSharedWithList
import ai.appdna.sdk.core.str
import ai.appdna.sdk.core.list
import ai.appdna.sdk.core.listOfMaps
import ai.appdna.sdk.core.obj
import ai.appdna.sdk.core.objMap

/** What a mis-typed field in this document is reported against. */
private const val SURFACE = TypedRead.PAYWALL

/**
 * Codable structs matching Firestore PaywallConfig schema (Android).
 *
 * Compose-consumed paywall DTOs are annotated
 * `@Immutable` (or `@Stable` where iterables stay typed and a few raw JSON
 * passthrough fields remain). Hot-path iterables (`sections`, `features`,
 * `plans`) use `ImmutableList<T>` so a parent re-emit with structurally-equal
 * data short-circuits PaywallActivity recompositions.
 */
@Stable
data class PaywallConfig(
    val id: String,
    val name: String,
    val layout: PaywallLayout,
    // Sections is the hot iteration path in PaywallActivity.
    val sections: ImmutableList<PaywallSection>,
    val dismiss: PaywallDismiss? = null,
    val background: PaywallBackground? = null,
    // Design tokens
    val animation: ai.appdna.sdk.core.AnimationConfig? = null,
    // J.22 EXCLUDE: localizations is a passthrough JSON Map (per spec).
    val localizations: Map<String, Map<String, String>>? = null,
    val default_locale: String? = null,
    // Rich media
    val haptic: ai.appdna.sdk.core.HapticConfig? = null,
    val particle_effect: ai.appdna.sdk.core.ParticleEffect? = null,
    val video_background_url: String? = null,
    // Top-level placement / version / audience / post-purchase parity with iOS
    val placement: String? = null,
    val placement_label: String? = null,
    val version: Int? = null,
    val post_purchase: PostPurchaseConfig? = null,
    /** Raw audience targeting rules (list or object). Mirrors iOS `audience_rules: AnyCodable?`. */
    val audience_rules: Any? = null,
    // Top-level `plans` array. iOS resolves plans
    // via `config.sections.first(where: { $0.type == "plans" })?.data?.plans
    // ?? config.plans ?? []` (`PaywallRenderer.swift:325-329`). Without this
    // field the Android renderer can't find plans authored at the document
    // root (some console layouts emit plans alongside `sections` rather than
    // inside a `plans` section).
    val plans: ImmutableList<PaywallPlan>? = null,
    // Top-level `cta` object. iOS reads
    // `config.cta?.text` before falling back to section-data CTA
    // (`PaywallRenderer.swift:146`).
    val cta: PaywallCTA? = null,
    /** the item whose content this paywall is serving (Serve instead); null when not swapped. */
    val served_from: ai.appdna.sdk.core.ServedFrom? = null,
    /**
     * This paywall with its `dark` maps merged in, parsed beside it; null when it has none. Derived from
     * the document, never authored. Drawn through [resolved].
     */
    val darkVariant: PaywallConfig? = null,
) {
    /** `content_version` + `content_source_id` for every event this paywall emits. */
    internal val contentStamp: Map<String, Any>
        get() = ai.appdna.sdk.core.ContentStamp.of(version, served_from)
}

@Immutable
data class PaywallLayout(
    val type: String, // "stack", "grid", "carousel"
    val spacing: Float? = null,
    val padding: Float? = null,
    // footer/CTA zone padding + plan display style hint at layout root
    val footer_padding: Float? = null,
    /** `scroll_cue`: false draws no overflow scroll cue above the pinned group. Unset = the cue. */
    val scroll_cue: Boolean? = null,
    val plan_display_style: String? = null,
    // Firestore writes `sections` and
    // `background` INSIDE the `layout` object (per validator
    // `paywall.schema.ts:165-173` + entity `Paywall.ts:37-42` + sync service
    // `PaywallConfigSyncService.ts:180`). iOS resolves them via
    // `_sections ?? layout?.sections ?? []` (`PaywallConfig.swift:8-41`).
    // Android only read `map["sections"]` at the top-level, getting an empty
    // list for every real Firestore-authored paywall — which manifested as a
    // FULLY WHITE SCREEN at runtime (LazyColumn over empty list +
    // MaterialTheme.colorScheme.background = white).
    val sections: ImmutableList<PaywallSection>? = null,
    val background: PaywallBackground? = null,
    // Match iOS' `global_style` passthrough at
    // layout root (`PaywallConfig.swift:255`). Stored raw; consumers may
    // read individual keys for cross-section style tokens.
    val global_style: Map<String, Any>? = null,
    /** Full screen (default), a bottom sheet or a centred card over the app, with its backdrop. */
    val presentation: ai.appdna.sdk.core.SurfacePresentationConfig? = null,
)

/**
 * A copy of this paywall with the STORE's price on every plan, wherever that plan lives.
 *
 * 🔴 The root `plans` array and `sections[type=="plans"].data.plans` are two places a paywall's
 * plans can be written, and the renderer reads whichever is present
 * (`PaywallActivity.kt:3757`). Applying to one of them is the same as applying to none on a
 * document that used the other — which is what the first version of the substitution did on BOTH
 * platforms, and what iOS's `StorePriceRenderTests` caught by rendering the view and comparing
 * pixels. The fixture and the live-StoreKit test both passed throughout, because neither draws.
 *
 * An empty map returns the receiver untouched: a failed or timed-out lookup must change nothing.
 */
/**
 * A copy with the STORE's ISO billing period on every plan, wherever that plan lives.
 *
 * Deliberately the same shape as [applyingStorePrices], including the section walk: a real paywall
 * keeps its plans in `layout.sections[].config.plans`, and the first version of the price
 * substitution mapped ONLY the root array, so the whole feature reached nothing on every real
 * paywall. Repeating that here would repeat that bug.
 */
/**
 * A copy with the STORE's free-trial period on every ELIGIBLE plan.
 *
 * The same three places as `applyingStorePrices` and `applyingStorePeriods`, for the reason
 * recorded on those: the first price substitution walked only the root `plans` array and reached no
 * real paywall.
 */
internal fun PaywallConfig.applyingStoreTrials(trials: Map<String, String>): PaywallConfig {
    if (trials.isEmpty()) return this
    fun withTrial(list: List<PaywallPlan>?): ImmutableList<PaywallPlan>? =
        list?.map { it.copy(resolvedStoreTrial = trials[it.product_id]) }?.toImmutableList()
    return copy(
        plans = withTrial(plans),
        sections = sections.map { section ->
            val d = section.data
            val sectionPlans = d?.plans
            if (section.type != "plans" || d == null || sectionPlans == null) section
            else section.copy(data = d.copy(plans = withTrial(sectionPlans)))
        }.toImmutableList(),
    )
}

internal fun PaywallConfig.applyingStorePeriods(periods: Map<String, String>): PaywallConfig {
    if (periods.isEmpty()) return this
    fun withPeriod(list: List<PaywallPlan>?): ImmutableList<PaywallPlan>? =
        list?.map { it.copy(resolvedStorePeriod = periods[it.product_id]) }?.toImmutableList()
    return copy(
        plans = withPeriod(plans),
        sections = sections.map { section ->
            // `data` into a local so the non-null check is one the compiler can see, and the same
            // `type != "plans"` guard as `applyingStorePrices`: a non-plans section that happens to
            // carry a `plans` key is not a plan list.
            val d = section.data
            val sectionPlans = d?.plans
            if (section.type != "plans" || d == null || sectionPlans == null) section
            else section.copy(data = d.copy(plans = withPeriod(sectionPlans)))
        }.toImmutableList(),
    )
}

internal fun PaywallConfig.applyingStorePrices(prices: Map<String, String>): PaywallConfig {
    if (prices.isEmpty()) return this
    fun priced(list: List<PaywallPlan>?): ImmutableList<PaywallPlan>? =
        list?.map { it.copy(resolvedStorePrice = prices[it.product_id]) }?.toImmutableList()
    return copy(
        plans = priced(plans),
        sections = sections.map { section ->
            val sectionPlans = section.data?.plans
            if (section.type != "plans" || sectionPlans == null) section
            else section.copy(data = section.data.copy(plans = priced(sectionPlans)))
        }.toImmutableList(),
    )
}

@Immutable
data class PaywallSection(
    val type: String, // "header", "features", "plans", "cta", "social_proof", "guarantee", "image", "spacer", "testimonial", "lottie", "video", "rive", "countdown", "legal", "divider", "sticky_footer", "card", "carousel", "timeline", "icon_grid", "comparison_table", "promo_input", "toggle", "reviews_carousel"
    val data: PaywallSectionData? = null,
    // Per-section styling
    val style: ai.appdna.sdk.core.SectionStyleConfig? = null,
    // Per-section id + scroll-collapse parity with iOS
    val id: String? = null,
    val collapse_on_scroll: Boolean? = null,
    /**
     * Which zone this section lives in: "body" (scrolls) or "bottom" (pinned with the CTA).
     *
     * Until now only the `cta` section, and a `legal` placed after it, could be pinned — so a
     * paywall's plan tiles scrolled away while the button that buys them stayed. On a short screen
     * that leaves the user choosing between options they cannot see.
     *
     * Absent means "body", so every paywall written before this renders exactly as it did.
     */
    val zone: String? = null,
    /**
     * a `chart` section's config, kept raw (only for a chart section): its points and settings are read by [ai.appdna.sdk.core.ChartModel]
     * (the same keys as the chart content block's `field_config`), not by [PaywallSectionData].
     */
    val config: Map<String, Any?>? = null,
    /**
     * a `legal` section's `link_underline` (`false` or "false" draws its links with no underline; unset keeps
     * them underlined), read raw by [ai.appdna.sdk.onboarding.LinkUnderline]. It lives here and not on
     * [PaywallSectionData] because that class is already past the JVM's 255-slot limit on its defaults constructor.
     */
    val link_underline: Any? = null,
    /**
     * Section keys decoded OUTSIDE [PaywallSectionData], which is at the JVM's 255-parameter limit.
     * The JSON keys stay flat in the section's config; only the Kotlin home differs.
     */
    val looks: PaywallSectionLooks? = null,
)

/**
 * Paywall section keys added after [PaywallSectionData] reached the JVM's constructor-parameter limit, decoded
 * from the same flat section config. iOS keeps them on `PaywallSectionData`.
 */
data class PaywallSectionLooks(
    /** the consent box's shape (`square` / `circle`), size (16-40) and whether the gated CTA is faded. */
    val consent_checkbox_shape: String? = null,
    val consent_checkbox_size: Float? = null,
    val consent_dims_cta: Boolean? = null,
    /** the unticked ring's colour (blank = the text ink at 50%) and the ring's width on both states (1-4, default 1.5). */
    val consent_checkbox_border_color: String? = null,
    val consent_checkbox_border_width: Float? = null,
    /** The space between the consent row and the CTA under it (0-40); unset = 8. */
    val consent_gap: Float? = null,
    /** a fade into the pinned group: its colour and height (16-200, default 64). */
    val pinned_fade_color: String? = null,
    val pinned_fade_height: Float? = null,
    /** The scrolling body continues under the pinned group (`PaywallPurchaseElements.pinnedOverlaysBody`). */
    val pinned_overlays_body: Boolean? = null,
    /** the gated CTA's face and label colours while the unticked consent gates it (either alone). */
    val cta_disabled_bg_color: String? = null,
    val cta_disabled_text_color: String? = null,
    /** the space on each side of a plan name in a `hug` segmented capsule control (4-32); unset = 18. */
    val segmented_padding: Float? = null,
    /** one weight for every plan name on the capsule control (regular / medium / semibold / bold); null = today's. */
    val segmented_font_weight: String? = null,
    /** the icon-disc rail continues this far (0-120) below the last disc, fading out; unset = none. */
    val connector_tail: Float? = null,
    /** a soft shadow / glow under the CTA, the onboarding button's keys ([PaywallPurchaseElements.ctaShadow]). */
    val button_shadow_color: String? = null,
    val button_shadow_blur: Double? = null,
    val button_shadow_x: Double? = null,
    val button_shadow_y: Double? = null,
    /** a header's space above its title (0-120); unset = 40 ([PaywallHeaderInset.topInset]). */
    val top_inset: Double? = null,
    /** A guarantee section's layout: `stacked` (unset) or `inline` (`PaywallPurchaseElements.guaranteeLook`). */
    val guarantee_layout: String? = null,
    /** an icon-disc item's title and subtitle as one paragraph beside its disc; unset = the title on its own line. */
    val title_inline: Boolean? = null,
    /** `before_subtitle`: a stacked plan card's struck original price leads its subtitle line; unset = with the price. */
    val strikethrough_position: String? = null,
    /** a features row's weight: normal, medium, semibold, bold ([PaywallFeatureRow]). */
    val item_font_weight: String? = null,
    /** A features list's check stroke, `thin` / `regular` / `bold` ([PaywallCheckWeight]); unset = today's glyph. */
    val icon_weight: String? = null,
    /** An award's laurel height, clamped 24-96, default 44 ([ai.appdna.sdk.core.SocialProofVariants.laurelSize]). */
    val laurel_size: Double? = null,
    /** the circle behind a features icon ([PaywallFeatureRow]). */
    val icon_bg_color: String? = null,
    val icon_bg_opacity: Float? = null,
    val icon_bg_size: Float? = null,
    /** the plan name's colour and size (8-48) on the selected plan and on the others ([PaywallPurchaseElements.planNameState]). */
    val selected_name_color: String? = null,
    val unselected_name_color: String? = null,
    val selected_name_font_size: Float? = null,
    val unselected_name_font_size: Float? = null,
    /** the review stars' size (8-40) and style (`outline`) ([PaywallPurchaseElements.reviewStarLook]). */
    val star_size: Float? = null,
    val star_style: String? = null,
) {
    companion object {
        /** The looks of a section, or null. */
        fun of(section: PaywallSection?): PaywallSectionLooks? = section?.looks
    }
}

// @Stable rather than @Immutable: the legacy `style: Any?`
// on PaywallCTA, the `Map<String, String>?` on labels, and links/items raw JSON
// all live here. Hot iterables (features/plans/items) ARE migrated to
// ImmutableList for Compose stability.
@Stable
data class PaywallSectionData(
    // Header
    val title: String? = null,
    /** An image section's alt text (the console's "Alt Text"); read through [PaywallImageAccessibility]. */
    val alt: String? = null,
    val subtitle: String? = null,
    val image_url: String? = null,
    /** Header graphic alignment: "leading" | "center" (default) | "trailing". */
    val image_alignment: String? = null,
    /** Max height for the header graphic (default 200). */
    val image_max_height: Float? = null,
    // Data-level text style overrides for
    // header title + subtitle matching iOS PaywallSectionData.title_style /
    // subtitle_style at PaywallConfig.swift:88-89. Renderer prefers data-
    // level over section-level `style.elements["title"].text_style`.
    val title_style: ai.appdna.sdk.core.TextStyleConfig? = null,
    /** Header `text_wrap`: `balance` wraps the title and subtitle balanced; unset is greedy. */
    val text_wrap: String? = null,
    val subtitle_style: ai.appdna.sdk.core.TextStyleConfig? = null,

    // Features
    // Features list iterated by PaywallActivity FeaturesSection.
    val features: ImmutableList<String>? = null,
    /**
     * The feature subtitle's own type, and the shape an item image is clipped to.
     * Section-level for the same reason `item_text_color` is: one setting keeps every subtitle in
     * a paywall looking alike, which is the concern that got subtitles removed from these items in
     * April. iOS parity: `itemSubtitleColor` / `itemSubtitleFontSize` / `itemImageShape`.
     */
    val item_subtitle_color: String? = null,
    val item_subtitle_font_size: Float? = null,
    val item_image_shape: String? = null,
    /** The cross drawn on an EXCLUDED feature item. Authorable — a fixed red is unreadable on a red paywall. */
    val item_excluded_color: String? = null,

    // Plans
    // Plans list iterated by PaywallActivity / LazyColumn.
    val plans: ImmutableList<PaywallPlan>? = null,

    // CTA
    val cta: PaywallCTA? = null,

    // Social proof
    val rating: Double? = null,
    val review_count: Int? = null,
    val testimonial: String? = null,
    val sub_type: String? = null,       // "app_rating", "countdown", "trial_badge"
    val countdown_seconds: Int? = null,
    /** award / stats / logos items, raw; [ai.appdna.sdk.core.SocialProofVariants.resolve] keeps what it can draw. */
    val proof_items: List<Any?>? = null,
    val text: String? = null,

    // Guarantee
    val guarantee_text: String? = null,

    // Image section
    val height: Float? = null,
    val corner_radius: Float? = null,
    /** Bleed, fade and phone frame, grouped for [PaywallImageLook]. */
    val image_look: PaywallImageLook = PaywallImageLook(),

    // Discrete media heights mirroring iOS
    // PaywallConfig.swift:133,136. Console-authored `lottie_height: 250` /
    // `video_height: 240` previously fell back to the generic `height`
    // (default 200), making the same JSON render at different heights
    // across platforms. Now Android picks the type-specific field first.
    val lottie_height: Float? = null,
    val video_height: Float? = null,

    // Spacer section
    val spacer_height: Float? = null,

    // Testimonial section
    /** The console content tab's quote / author look: read when `style.elements.quote` / `author_name` has no text style ([PaywallTestimonialStyle]). */
    val quote_style: ai.appdna.sdk.core.TextStyleConfig? = null,
    val author_style: ai.appdna.sdk.core.TextStyleConfig? = null,
    val quote: String? = null,
    val author_name: String? = null,
    val author_role: String? = null,
    val avatar_url: String? = null,
    /** `minimal` testimonial: the author drawn as a pill of this colour (no dash). Unset = "— name". */
    val author_bg_color: String? = null,

    // Rich media section fields
    val lottie_url: String? = null,
    val lottie_loop: Boolean? = null,
    val lottie_speed: Float? = null,
    val rive_url: String? = null,
    val rive_state_machine: String? = null,
    val video_url: String? = null,
    val video_thumbnail_url: String? = null,
    val video_autoplay: Boolean? = null,
    val video_loop: Boolean? = null,

    // Countdown section
    val variant: String? = null,             // digital | circular | flip | bar
    val duration_seconds: Int? = null,
    val target_datetime: String? = null,
    val show_days: Boolean? = null,
    val show_hours: Boolean? = null,
    val show_minutes: Boolean? = null,
    val show_seconds: Boolean? = null,
    val labels: Map<String, String>? = null,
    val on_expire_action: String? = null,    // hide | show_expired_text | auto_advance
    val expired_text: String? = null,
    val accent_color: String? = null,
    /** social_proof `trial_badge`: the badge's colour (console "Badge Color"). Unset: the paywall's accent. */
    val badge_color: String? = null,
    val background_color: String? = null,
    val font_size: Float? = null,
    val alignment: String? = null,

    // Legal section
    val color: String? = null,
    val links: List<PaywallLink>? = null,

    // Divider section
    val thickness: Float? = null,
    val line_style: String? = null,          // solid | dashed | dotted
    val margin_top: Float? = null,
    val margin_bottom: Float? = null,
    val margin_horizontal: Float? = null,
    val label_text: String? = null,
    val label_color: String? = null,
    val label_bg_color: String? = null,
    val label_font_size: Float? = null,
    /*
     * The countdown's four remaining console controls. The editor has offered Label Font
     * Weight, Digit Size, Digit Font Weight and Text Color since the section existed; no renderer
     * on any platform read them, so eight of its ten controls wrote keys nothing looked at.
     *
     * `text_color` is the DIGITS' colour (the label has `label_color`), which is why the console
     * control is relabelled "Digit Color". Unset, all four keep the values `CountdownTimer` had
     * hard-coded: 22sp bold in the page-readable ink, and a SemiBold label.
     */
    val label_font_weight: String? = null,
    val digit_font_size: Float? = null,
    val digit_font_weight: String? = null,
    val text_color: String? = null,
    // Countdown section layout selector
    // ("boxed", "banner", or null/inline) matching iOS PaywallRenderer.swift
    // :875-901. Determines whether the countdown timer renders inside a
    // RoundedRectangle (boxed = 12dp corner) or a Rectangle (banner = 0dp)
    // with `background_color` fill, or naked inline.
    val layout: String? = null,

    // Sticky footer section
    val cta_text: String? = null,
    val cta_bg_color: String? = null,
    val cta_text_color: String? = null,
    val cta_corner_radius: Float? = null,
    val secondary_text: String? = null,
    val secondary_action: String? = null,    // restore | link
    val secondary_url: String? = null,
    val legal_text: String? = null,
    /**
     * The sticky footer's Subtitle was drawn at a HARDCODED 10sp here and 10pt on
     * iOS, honouring no authored size or colour, while the Legal SECTION honoured its own. That is
     * what made it read as a Legal bug: a 13pt legal paragraph really did render larger than this
     * line, which the author had sized to 16. Unset keeps 10sp / the secondary colour.
     */
    val legal_font_size: Float? = null,
    val legal_text_color: String? = null,
    val blur_background: Boolean? = null,
    val padding: Float? = null,

    // Carousel section
    val pages: List<PaywallCarouselPage>? = null,
    val auto_scroll: Boolean? = null,
    val auto_scroll_interval_ms: Int? = null,
    val show_indicators: Boolean? = null,
    val indicator_color: String? = null,
    val indicator_active_color: String? = null,

    // Timeline / Icon grid items
    val items: List<PaywallGenericItem>? = null,
    val line_color: String? = null,
    val completed_color: String? = null,
    val current_color: String? = null,
    val upcoming_color: String? = null,
    val show_line: Boolean? = null,
    val compact: Boolean? = null,

    // Icon grid / comparison table
    val columns: Int? = null,
    val icon_size: Float? = null,
    val icon_color: String? = null,
    val spacing: Float? = null,
    /** a features list's columns (1–3) and the gap between its rows, as iOS `FeatureList` reads them. */
    val feature_columns: Int? = null,
    val feature_gap: Float? = null,

    // Comparison table section
    val table_columns: List<PaywallTableColumn>? = null,
    val rows: List<PaywallTableRow>? = null,
    // FAQ / accordion section: question rows that expand to their answer.
    val faq_items: List<PaywallFaqItem>? = null,
    val expand_first: Boolean? = null,
    val question_color: String? = null,
    val answer_color: String? = null,
    // (the hairline colour is the section's existing `divider_color`, shared with the divider section)
    val check_color: String? = null,
    val cross_color: String? = null,
    val highlight_color: String? = null,
    val border_color: String? = null,
    // the table's own styling, which the console authored and no renderer read. Resolved by
    // [PaywallComparisonTableStyle], the only reader.
    val feature_header: String? = null,
    val header_bg_color: String? = null,
    val header_text_color: String? = null,
    val header_font_size: Float? = null,
    val header_font_weight: String? = null,
    val cell_text_color: String? = null,
    val cell_font_size: Float? = null,
    val cell_font_weight: String? = null,
    val row_alt_bg_color: String? = null,
    val partial_color: String? = null,
    /** The console's corner key for this section; `corner_radius` wins when both are present. */
    val border_radius: Float? = null,

    // Promo input section
    val placeholder: String? = null,
    val button_text: String? = null,
    val success_text: String? = null,
    val error_text: String? = null,

    // Toggle section
    val label: String? = null,
    val description: String? = null,
    val default_value: Boolean? = null,
    val on_color: String? = null,
    val off_color: String? = null,
    val label_color_val: String? = null,
    val description_color: String? = null,
    val icon: String? = null,
    /*
     * `affects_price` was REMOVED here and from iOS's model. It was declared on both, read
     * by NEITHER renderer, and written by no console control: a dead key in a PUBLIC model.
     *
     * The owner's call (2026-10-22) was to remove rather than build, and the reason is worth
     * keeping where someone would be tempted to re-add it: unlike the styling keys that were
     * built out, a toggle that recomposes a DISPLAYED PRICE is money. A wrong composition rule misquotes
     * what a user is charged, and the store-price ladder would have to compose too. It is only a
     * decode, so it comes back cheaply the day add-on pricing is actually designed.
     */

    // Reviews carousel section
    val reviews: List<PaywallReview>? = null,
    val show_rating_stars: Boolean? = null,
    val star_color: String? = null,

    // Gap 10-11: Plan display style + card/badge styling
    val plan_display_style: String? = null,  // vertical_stack, radio_list, accordion, horizontal_scroll, carousel_cards, pill_selector, segmented_toggle, feature_comparison, pricing_table, minimal_chips, tiered_slider, toggle_cards
    val card_corner_radius: Float? = null,
    val card_padding: Float? = null,
    val card_gap: Float? = null,
    val card_height: Float? = null,  // Minimum plan-card height in dp (console card_height); applied as heightIn(min:)
    // Console emits either Boolean ("show shadow yes/no") OR a String enum
    // ("sm"/"md"/"lg"/"none"). iOS PlanCard.swift:206-210 derives radius and
    // y-offset from the string; Android previously discarded String values.
    // Kept Any? so the renderer can switch on actual runtime type.
    val card_shadow: Any? = null,
    val badge_position: String? = null,       // top_right, top_left, top_center, inline
    val badge_shape: String? = null,          // pill, rounded, square
    val badge_bg_color: String? = null,
    /** A two-or-more-stop fill for every plan badge; wins over `badge_bg_color` ([PaywallBadgeFill]). */
    val badge_gradient: PaywallGradient? = null,
    val badge_text_color: String? = null,
    val badge_font_size: Float? = null,
    /** a header's tier badge, grouped for [PaywallHeaderBadgeLook]. */
    val header_badge: PaywallHeaderBadgeLook = PaywallHeaderBadgeLook(),

    // Plan-card show-flags + selection styling.
    // iOS reads these on the section.data to gate per-plan-card rendering of
    // the plan's optional fields (icon, image, subtitle, features, savings).
    // Without these, console-authored plan cards always render flat: name +
    // price + period + badge. iOS source: PaywallConfig.swift:254-258.
    val show_plan_icons: Boolean? = null,
    val show_plan_images: Boolean? = null,
    val show_plan_subtitles: Boolean? = null,
    val show_plan_features: Boolean? = null,
    val show_savings: Boolean? = null,
    /** Where to place plan.description ("above_price" / "below_price"). */
    val subtitle_position: String? = null,
    /** Color flip when card is selected (iOS `selected_text_color`). */
    val selected_text_color: String? = null,
    /** The trial line's and the savings line's colours on every plan style that draws them (`PlanOfferColours`). */
    val trial_text_color: String? = null,
    val savings_text_color: String? = null,
    /** Border color when card is NOT selected (iOS unselected_border_color). */
    val unselected_border_color: String? = null,
    /** Background tint when card is NOT selected (iOS unselected_bg_color). */
    val unselected_bg_color: String? = null,
    /** The plan selection indicator's `radio_*` keys, grouped for [PaywallPlanIndicatorLook]. */
    val plan_indicator: PaywallPlanIndicatorLook = PaywallPlanIndicatorLook(),
    /** `carousel_cards`: `name_row` leads each card with the plan's image (else icon) beside a large name. */
    val carousel_card_layout: String? = null,
    /** `carousel_cards`: page dots under the cards, only when authored true ([PaywallCarouselLook]). */
    val show_page_dots: Boolean? = null,
    /** Border color when card IS selected. */
    val selected_border_color: String? = null,
    /** Background color when card IS selected. */
    val selected_bg_color: String? = null,
    /** Optional divider between plan rows (e.g. radio_list). */
    val show_divider: Boolean? = null,
    val divider_color: String? = null,
    /** Color of the struck-through original price (plans[].original_price_display). */
    val strikethrough_color: String? = null,
    /** Size of the struck price + its gap to the current price. Both were
     *  hardcoded, so an author could set the colour and nothing else. */
    val strikethrough_font_size: Float? = null,
    val strikethrough_gap: Float? = null,
    /** "inline" (default, unchanged) or "headline_stacked": a large current
     *  price with the struck was-price and the real charged total beneath it. */
    val price_layout: String? = null,
    /** `grouped_list` rows: `price_first` and `selection_indicator: check` (`PaywallVariantLooks.planRow`). */
    val row_style: String? = null,
    val selection_indicator: String? = null,
    /** collapse the section to one plan under a link with this label (`PaywallMorePlans`). Blank = every plan. */
    val more_plans_label: String? = null,
    /** `app_rating`: the caption `below` the stars (`PaywallVariantLooks.rating`, with `star_color`). */
    val caption_position: String? = null,
    /** Badge border styling (iOS PaywallConfig.swift:266-268). */
    val badge_border_color: String? = null,
    val badge_border_width: Float? = null,
    val badge_icon: String? = null,

    // Restore button placement on CTA section.
    // iOS lets the console author place a "Restore Purchases" link above OR
    // below the main CTA, with custom text/color/font. Without this, Android
    // hardcoded the restore button inside the `plans` section
    // (PaywallActivity.kt:1296-1310) and the cta section had no restore at
    // all. iOS source: PaywallConfig.swift:107-108.
    val restore_text: String? = null,
    val show_restore: Boolean? = null,
    val restore_position: String? = null, // "above" | "below"
    val restore_text_color: String? = null,
    // Restore's own fill + radius, mirroring the pair the CTA already has.
    val restore_bg_color: String? = null,
    val restore_corner_radius: Float? = null,
    val restore_font_size: Float? = null,
    /**
     * The gap between the CTA button and the Restore link. Was a
     * hardcoded Spacer(8.dp) here, VStack(spacing: 8) on iOS and mt-2 in the preview, with no way
     * to author it. Unset keeps 8 on every surface.
     */
    val restore_gap: Float? = null,
    /**
     * What the CTA and the restore link DO. Unset keeps today's behaviour
     * exactly: the CTA purchases, the restore link restores.
     */
    val cta_action: String? = null,
    val restore_action: String? = null,
    /** The link the CTA / the restore link opens when its action is `link`. */
    val cta_url: String? = null,
    val restore_url: String? = null,
    /** Additional buttons, rendered under the CTA in authored order. */
    val extra_buttons: List<PaywallExtraButton>? = null,

    /** The CTA button's look (gradient, size, weight, subtitle, chunky edge, shape), grouped for [PaywallCtaLook]. */
    val cta_look: PaywallCtaLook = PaywallCtaLook(),
    /** Consent checkbox, footer note row and pinned panel around the CTA, grouped for [PaywallPurchaseChrome]. */
    val purchase_chrome: PaywallPurchaseChrome = PaywallPurchaseChrome(),
    /** A features section bound to the SELECTED plan's `features`: `included` / `excluded`. Absent = as authored. */
    val plan_filter: String? = null,
    /** A features section's rows as pills (`chips`) instead of the check list; with their text colour and size. */
    val layout_type: String? = null,
    /** `segmented_toggle`'s own keys, grouped for [PaywallSegmentedToggleLook]. */
    val segmented: PaywallSegmentedToggleLook = PaywallSegmentedToggleLook(),
    /** The `card` section's console keys: fill, text colour, radius and body (`text` stays the older spelling). */
    val card_bg_color: String? = null,
    val card_text_color: String? = null,
    val card_border_radius: Float? = null,
    val body: String? = null,
    val item_text_color: String? = null,
    val item_font_size: Float? = null,
    /** Timeline `icon_disc` look (marker, connector, title keys), grouped for [PaywallTimelineLook]. */
    val timeline_look: PaywallTimelineLook = PaywallTimelineLook(),
    /** The promo-code section's field and Apply button look, grouped for [PaywallPromoLook]. */
    val promo_look: PaywallPromoLook = PaywallPromoLook(),
)

/**
 * the promo-code section's own look (`promo_input`): the keys the console's Input / Button Styling writes (plus the
 * design system's input border and placeholder); dark through the section's `config.dark` like every other section
 * colour. [PaywallSectionData.border_radius] is the field's and the button's. Resolved by [PromoFieldStyle].
 */
@Stable
data class PaywallPromoLook(
    val input_bg_color: String? = null,
    val input_border_color: String? = null,
    val input_text_color: String? = null,
    val input_placeholder_color: String? = null,
    val input_border_width: Float? = null,
    val input_font_size: Float? = null,
    val button_bg: String? = null,
    val button_text_color: String? = null,
    val button_font_size: Float? = null,
    val button_font_weight: String? = null,
)

/*
 * the groups below exist because [PaywallSectionData] outgrew the JVM's 255-slot method signature limit
 * (its synthetic default constructor carries one parameter per field plus a mask int per 32 fields, and threw
 * ClassFormatError at class load). Each group is decoded from the SAME FLAT keys under `layout.sections[].config`
 * that it always was: the JSON shape, the console, iOS and the fixtures are unchanged; only the Kotlin model nests.
 * `PaywallSectionDataSignatureTest` fails when the constructor creeps back toward the limit: add a group, not a field.
 */

/** The CTA button's look (`cta` and `sticky_footer` sections). */
@Stable
data class PaywallCtaLook(
    /** CTA gradient (iOS `ctaGradient`); console-authored CTA gradients rendered solid before it was read. */
    val cta_gradient: PaywallGradient? = null,
    val cta_height: Float? = null,
    val cta_font_size: Float? = null,
    /** Console "Font Weight": normal | medium | semibold | bold (iOS `resolveCTAFontWeight`). */
    val cta_font_weight: String? = null,
    /** A second, smaller line inside the CTA button under its label (`cta` and `sticky_footer` sections). */
    val cta_subtitle: String? = null,
    val cta_subtitle_color: String? = null,
    val cta_subtitle_font_size: Float? = null,
    /** `inside` (unset) or `below` the button (`PaywallPurchaseElements.ctaSubtitlePosition`). */
    val cta_subtitle_position: String? = null,
    /** the CTA's chunky bottom edge, the onboarding button's keys (`PaywallPurchaseElements.ctaChunkyEdge`). */
    val border_bottom_width: Double? = null,
    val border_bottom_color: String? = null,
    /** `rounded` (unset) or `pointed` (`PaywallPurchaseElements.ctaShape`). */
    val cta_shape: String? = null,
    /** rounds a pointed button's corners, in dp ([PaywallPurchaseElements.ctaPointCornerRadius]); unset = sharp. */
    val cta_point_corner_radius: Float? = null,
)

/** What sits around the CTA in a `cta` section: consent checkbox, footer note row, pinned panel. */
@Immutable
data class PaywallPurchaseChrome(
    /**
     * A consent checkbox above the CTA: a non-blank `consent_text` draws the box unticked and the CTA stays disabled
     * until it is ticked ([PaywallPurchaseElements]). The text may carry an inline markdown link.
     */
    val consent_text: String? = null,
    val consent_checkbox_color: String? = null,
    val consent_text_color: String? = null,
    val consent_link_color: String? = null,
    val consent_font_size: Float? = null,
    /** The row under the CTA: a note chip on the left; Restore on the right with `restore_position: footer_row`. */
    val footer_note_text: String? = null,
    val footer_note_icon: String? = null,
    /** `outline` draws the chip icon as its `Icons.Outlined` twin; unset = filled. */
    val footer_note_icon_style: String? = null,
    /** A help glyph after the chip: its icon name, colour (unset = the chip's text) and the link a tap opens. */
    val footer_note_help_icon: String? = null,
    val footer_note_help_color: String? = null,
    val footer_note_help_url: String? = null,
    val footer_note_bg_color: String? = null,
    val footer_note_text_color: String? = null,
    /** An opaque panel behind the whole pinned group, with rounded top corners. */
    val pinned_panel_color: String? = null,
    val pinned_panel_radius: Float? = null,
    /** the space between the panel's top edge and the first pinned row (0-40, unset 20). */
    val pinned_panel_top_inset: Float? = null,
)

/** The plan selection indicator (radio circle) on `vertical_stack` / `grouped_list` and friends. */
@Immutable
data class PaywallPlanIndicatorLook(
    /** `leading` draws the selection circle before the plan's text, `none` not at all; else after. */
    val radio_position: String? = null,
    /** The selected circle's fill (`radio_color`) and the unselected ring (`radio_unselected_color`). Unset = today's colours. */
    val radio_color: String? = null,
    val radio_unselected_color: String? = null,
    /** `radio_style` check | dot, `radio_unselected_style` ring | filled, `radio_size` 12-48. Unset = today's circle. */
    val radio_style: String? = null,
    val radio_unselected_style: String? = null,
    val radio_size: Float? = null,
    /** the plan cards' border widths ([PlanBorderWidth]); unset = each plan style's own (2 selected, 1 not). */
    val selected_border_width: Float? = null,
    val unselected_border_width: Float? = null,
)

/** `segmented_toggle` plan style. */
@Immutable
data class PaywallSegmentedToggleLook(
    /** false hides the selected plan's price line under the toggle. */
    val show_selected_price: Boolean? = null,
    /** `hug` sizes the control to its plan names and centres it; `fill` (the default) spans the row. */
    val segmented_width: String? = null,
    /** `full` draws a card per segment (name, struck original price, price, trial, savings, subtitle); else names only. */
    val segment_contents: String? = null,
    /** the capsule control's height (24-64) and plan-name size (10-24); unset = today's size. */
    val segmented_height: Float? = null,
    val segmented_font_size: Float? = null,
)

/** a header's tier badge words ([PaywallHeaderBadge]), italic, and its gap to the title. */
@Immutable
data class PaywallHeaderBadgeLook(
    val badge_text: String? = null,
    val badge_italic: Boolean? = null,
    val badge_gap: Double? = null,
)

/** An `image` section's bleed, fade and device frame. */
@Immutable
data class PaywallImageLook(
    /** the image runs edge to edge (no side inset, no corner radius): [PaywallImageBleed]. */
    val bleed: Boolean? = null,
    /** with [bleed], the photo fades into the page at its foot so a following header can overlap it. */
    val fade_bottom: Boolean? = null,
    /** as the first body section, the image runs up under the status bar ([PaywallImageTopBleed]). */
    val bleed_top: Boolean? = null,
    /** `image_frame: "phone"`: the image as a phone's screen in a device frame ([PaywallPhoneFrame]). */
    val image_frame: String? = null,
    /** the framed device's width, % of the column (40–100, default 80). */
    val image_frame_width: Double? = null,
    /** the bezel's colour (default #111111). */
    val image_frame_color: String? = null,
    /** how the picture fills the section's box: `cover` (default, cropped), `contain` (whole, letterboxed), `fill`
     *  (stretched), `none` (its own size, centred), as the console's Image fit draws it ([PaywallImageFit]). */
    val image_fit: String? = null,
    /** `16:9`, `4:3` or `1:1`: the box takes that ratio and the height is a maximum ([PaywallImageRatioBox]). */
    val aspect_ratio: String? = null,
)

/** Timeline `icon_disc`: icons in filled discs joined by a solid or gradient connector. Unset `marker_style` = dots. */
@Stable
data class PaywallTimelineLook(
    val marker_style: String? = null,
    val disc_size: Float? = null,
    /** The console's connector colour key; `line_color` wins when both are set. */
    val connector_color: String? = null,
    val connector_gradient: PaywallGradient? = null,
    val connector_width: Float? = null,
    /** The console's timeline title keys, honoured by the `icon_disc` look. */
    val title_text_color: String? = null,
    val title_font_size: Float? = null,
    val title_font_weight: String? = null,
    val subtitle_text_color: String? = null,
    /** `outline` draws each disc glyph as its outline icon (`Icons.Outlined`); unset = today's filled. */
    val icon_style: String? = null,
    /** The space under each `icon_disc` step (0-48); unset = 18, or 10 with `compact`. */
    val step_gap: Float? = null,
    /** The width of an item's disc ring (`icon_border_color`), 0.5-4; unset = 1. */
    val disc_border_width: Float? = null,
)

// Sub-types for new paywall sections

data class PaywallLink(
    val label: String,
    val url: String,
    // Action ("restore", "url", etc.) parity with iOS
    val action: String? = null,
)

data class PaywallCarouselPage(
    val id: String,
    val children: List<PaywallSection>? = null,
)

data class PaywallGenericItem(
    val id: String? = null,
    val title: String? = null,
    val subtitle: String? = null,
    val icon: String? = null,
    val status: String? = null,       // completed | current | upcoming
    val label: String? = null,
    val description: String? = null,
    // Features-list extras (text/image/included/emoji/color) parity with iOS
    val text: String? = null,
    val image_url: String? = null,
    val included: Boolean? = null,
    val emoji: String? = null,
    val color: String? = null,
    /** Timeline `icon_disc`: the glyph's colour (default white) and the disc's fill (default `color`, then the status). */
    val icon_color: String? = null,
    val icon_bg_color: String? = null,
    /** Timeline `icon_disc`: a ring inside the disc's edge, this colour (`disc_border_width` wide); unset = none. */
    val icon_border_color: String? = null,
)

data class PaywallTableColumn(
    val label: String,
    val highlighted: Boolean? = null,
    /** this column's header text and check marks (a "Premium" column in the brand colour). */
    val color: String? = null,
)

/** one FAQ row: a question that expands to its answer. */
data class PaywallFaqItem(val question: String, val answer: String)

data class PaywallTableRow(
    val feature: String,
    val values: List<String>,
)

data class PaywallReview(
    val text: String,
    val author: String,
    val rating: Double? = null,
    val avatar_url: String? = null,
    val date: String? = null,
    // Emoji avatar fallback (iOS parity)
    val avatar_emoji: String? = null,
)

/**
 * Structured trial config: `{ duration_days, label }`. Mirrors iOS
 * `PaywallPlanTrial`.
 */
@Immutable
data class PaywallPlanTrial(
    val duration_days: Int? = null,
    val label: String? = null,
)

/**
 * The plan subtitle rendered as a coloured pill rather than plain text.
 * Authored on the product (Monetization -> Products) and copied onto the plan when the
 * product is selected, so one promotion is set once and every paywall inherits it.
 * Mirrors iOS `PaywallDescriptionBadge`.
 */
@Immutable
data class PaywallDescriptionBadge(
    val enabled: Boolean? = null,
    val bg_color: String? = null,
    val text_color: String? = null,
    val corner_radius: Float? = null,
)

@Immutable
data class PaywallPlan(
    val id: String,
    val product_id: String,
    val name: String,
    val price: String,
    val period: String? = null,
    val badge: String? = null,
    val trial_duration: String? = null,
    val is_default: Boolean? = null,
    val label: String = "",
    val price_display: String = "",
    /**
     * Whether this plan's price comes from the STORE or from [price_display].
     *
     * 🔴 The DEFAULT IS THE STORE, so this is an opt-OUT and `null` means "ask". It exists for a
     * plan that deliberately shows a marketing price — a struck-through "was $19.99", a price the
     * app subsidises, a plan with no store product behind it — and `false` wins even over a store
     * that answered.
     */
    val use_store_price: Boolean? = null,
    /**
     * Play's localized price for this plan's product, filled in by the PRESENTER just
     before the screen is composed, or null when the lookup failed, timed out, or did not know the
     * product. Never parsed from a document.
     */
    val resolvedStorePrice: String? = null,
    /**
     * The STORE's ISO billing period for this plan's product (`P1M`, `P1Y`), filled in by
     * the presenter beside [resolvedStorePrice]. Never authored and never published: it is what
     * Play told this device, so it is accurate for the product the user will actually be charged
     * for.
     */
    val resolvedStorePeriod: String? = null,

    /**
     * The store's own free-trial period, as an ISO duration, filled by the presenter
     * ONLY when the store says THIS user is eligible for it.
     *
     * 🔴 PROMISE ONLY ON A POSITIVE SIGNAL. A trial sentence is a promise, and showing "7 days
     * free" to a user who already used the trial on that account is worse than showing nothing.
     * Google answers eligibility STRUCTURALLY: `getSubscriptionOfferDetails` returns only the
     * offers a user may buy, so a zero-price pricing phase among them IS Play saying this user can
     * have that trial. (iOS answers it explicitly with `isEligibleForIntroOffer`.) Both can be
     * stale in the same direction, so a positive is acted on and a negative never suppresses an
     * authored label.
     */
    val resolvedStoreTrial: String? = null,
    /**
     * The store's NUMERIC price for this plan's product, beside the localized [resolvedStorePrice].
     * A savings figure is arithmetic, and a localized string ("79,99 €") is not a number to do it on.
     */
    val resolvedStoreAmount: Double? = null,
    /** The saving [PlanSavings] computed for this plan from the prices drawn, or null when unknown. */
    val resolvedSavingsPercent: Int? = null,
    /**
     * NULLABLE, like iOS's `Int?`. This was `Int = 0`, which cannot tell "no rank" from
     * "rank 0" — and [PaywallPlanOrder]'s whole rule is `sort_order ?: index`, so collapsing the
     * two would have given every unranked plan rank 0 and made an explicit 0 indistinguishable from
     * silence. The parser below stopped coercing a missing value to 0 for the same reason.
     */
    val sort_order: Int? = null,
    // Rich plan metadata (iOS parity)
    val trial: PaywallPlanTrial? = null,
    val description: String? = null,
    // Features per plan iterated by Compose plan card.
    val features: ImmutableList<String>? = null,
    val savings_text: String? = null,
    val cta_text: String? = null,
    val icon: String? = null,
    val image_url: String? = null,
    /** Struck-through "old" price shown beside displayPrice (iOS original_price_display). */
    val original_price_display: String? = null,
    /** The real charged total, shown under a per-period headline price. */
    val price_total_display: String? = null,
    /** Render `description` as a coloured pill instead of plain text. */
    val description_badge: PaywallDescriptionBadge? = null,
    /**
     * This plan's price colour. Beats the section's `elements.price` style and the
     * selected/unselected text colour, because the whole point is to make ONE tier's price stand
     * out from the others; anything that could override it would defeat it. iOS parity.
     */
    val price_color: String? = null,
    /** this plan's NAME type on its card ([PaywallPurchaseElements.planLabelLook]): colour, size 8-48, weight. */
    val label_color: String? = null,
    val label_font_size: Float? = null,
    val label_font_weight: String? = null,
    /** this plan's PRICE weight on its card ([PaywallPurchaseElements.planPriceWeight]). */
    val price_font_weight: String? = null,
    /**
     * This plan's subtitle type. Section-level `elements.description` styles every plan
     * identically, which is the opposite of what an author wants when one tier should read
     * differently.
     */
    val subtitle_color: String? = null,
    val subtitle_font_size: Float? = null,
    val subtitle_align: String? = null,
    /**
     * `card` (default) or `text_only`: name and price on one centred line, with no border,
     * background, badge, subtitle or selection control. Still selectable — it is a plan.
     */
    val display_mode: String? = null,
    val text_only_font_size: Float? = null,
    val text_only_color: String? = null,
    /** a PACK (consumable / add-on): the count, drawn large, with [unit_label] under it ([PlanPack]). */
    val quantity: Double? = null,
    val unit_label: String? = null,
    /** The authored per-unit figure, used only when the drawn price is authored too ([PlanPack.perUnitPrice]). */
    val per_unit_price_display: String? = null,
    /** Where the per-unit price goes: `{price}`, default "{price} each". */
    val per_unit_format: String? = null,
) {
    /** The pack's count when this plan is a pack (a whole number >= 1), else null: the card draws as before. */
    val packQuantity: Int? get() = PlanPack.quantity(quantity)
    /** The per-unit price, in the DRAWN price's own currency, or null to draw nothing. */
    val perUnitPrice: String?
        get() = PlanPack.perUnitPrice(displayPrice, priceSource, resolvedStoreAmount, packQuantity, per_unit_price_display)

    // Computed accessors mirroring iOS:
    // `displayName: label ?? name`, `displayPrice: price_display ?? price`,
    // `trialLabel: trial?.label ?? trial_duration`. Used by PlanCard so the
    // console's structured `label` / `price_display` / `trial.label` win
    // over the raw fields when set. iOS source: PaywallConfig.swift via
    // computed Codable accessors.
    val displayName: String get() = label.ifBlank { name }
    /**
     * The period drawn beside the price, phrased in the device's language.
     *
     * 🔴 AN AUTHORED `period` WINS. This is additive on purpose: an author who typed "mo" keeps
     * "mo", so no published paywall changes appearance, while a plan that authored nothing — which
     * was 0 of 81 in production — gains a correct period instead of none. The store's value is
     * structural (`P1M`), so it is phrased through [BillingPeriodPhrase] rather than printed.
     */
    val displayPeriod: String?
        get() = period?.takeIf { it.isNotBlank() }
            ?: ai.appdna.sdk.billing.BillingPeriodPhrase.suffix(
                resolvedStorePeriod,
                java.util.Locale.getDefault().language,
            )

    /**
     * Display price — the STORE's, falling back to what the author typed.
     *
     * Every layout reads this one property, which is why the substitution lives here rather than
     * at each render site that would have had to remember it.
     */
    val displayPrice: String get() = ai.appdna.sdk.billing.StorePriceSubstitution.resolve(
        authoredPrice = price_display.ifBlank { price },
        productId = product_id,
        useStorePrice = use_store_price,
        storePrice = resolvedStorePrice,
    ).priceDisplay

    /**
     * Where [displayPrice] came from — `store`, or one of the three authored reasons.
     * Reported with `paywall_view` so a customer asking why their paywall shows the old price has
     * an answer in the data rather than a guess.
     */
    val priceSource: String get() = ai.appdna.sdk.billing.StorePriceSubstitution.resolve(
        authoredPrice = price_display.ifBlank { price },
        productId = product_id,
        useStorePrice = use_store_price,
        storePrice = resolvedStorePrice,
    ).source
    // An authored trial.label wins verbatim; a bare trial_duration
    // ("7-day") is enriched to "7-day free trial" to match iOS PaywallConfig.swift
    // (the suffix used to be appended only at the iOS grid render site, so Android
    // showed "7-day" where iOS grid cards showed "7-day free trial").
    /**
     * An ISO duration in `trial_duration` is PHRASED rather than printed raw.
     *
     * `trial_duration` is author-supplied text, and the two stores express a trial period as an ISO
     * duration (`P7D`, `P1W`). A config carrying the store's own spelling — an import, a hand-edited
     * document or a generator, the same route a numeric price once arrived by — rendered literally
     * as **"P7D free trial"**. [BillingPeriodPhrase] turns that into "7 days free trial"; anything
     * it cannot parse is printed exactly as authored, so "7-day" is untouched.
     */
    val trialLabel: String? get() = trial?.label
        ?: trial_duration?.let { d ->
            val phrased = ai.appdna.sdk.billing.BillingPeriodPhrase.duration(
                d,
                java.util.Locale.getDefault().language,
            ) ?: d
            "$phrased free trial"
        }
        /*
         * `trial.duration_days`, which was DECODED AND READ BY NOTHING on either platform.
         *
         * The schema requires `{ duration_days, label }` together, so most plans carry both and the
         * label wins — but 2 of 19 plans on dev have the object with no label, and those drew no
         * trial text at all while carrying an authored trial length. Phrased through the same
         * [BillingPeriodPhrase] as every other rung, so "7 days free trial" reads identically
         * whichever field it came from.
         *
         * Below `trial_duration` and above the store: an author's own words still win, and a plan
         * that already said something keeps saying it.
         */
        ?: trial?.duration_days?.takeIf { it > 0 }?.let { days ->
            ai.appdna.sdk.billing.BillingPeriodPhrase.duration(
                "P${days}D",
                java.util.Locale.getDefault().language,
            )?.let { "$it free trial" }
        }
        /*
         * Nothing authored, so the STORE's trial, phrased.
         *
         * Last rung on purpose: an authored label and an authored duration both win, so no
         * published paywall changes wording. Only a plan that said nothing gains a sentence, and
         * only when `resolvedStoreTrial` is set — which the presenter does solely for a user Play
         * says is eligible. A duration the phrase table cannot parse yields null rather than
         * "P1W free trial".
         */
        ?: resolvedStoreTrial?.let { iso ->
            ai.appdna.sdk.billing.BillingPeriodPhrase.duration(
                iso,
                java.util.Locale.getDefault().language,
            )?.let { "$it free trial" }
        }
}

data class PaywallCTA(
    val text: String = "",
    val style: Any? = null,  // String or Map
    val bg_color: String? = null,
    val text_color: String? = null,
    val corner_radius: Double? = null,
    // Full PaywallCTAStyle parity with iOS (height/font_size/padding_vertical)
    val height: Double? = null,
    val font_size: Double? = null,
    val padding_vertical: Double? = null,
    /** `false` stops a multi-plan CTA naming the selected plan (default: it does). */
    val name_plan: Boolean? = null,
    /** Where the CTA text and the plan's name go: `{cta}` / `{plan}`, default `{cta} — {plan}`. */
    val plan_format: String? = null,
)

/**
 * An extra button in the CTA section, beyond the CTA and the restore link.
 * `action` is purchase | restore | dismiss | link | share; `dismiss` LEAVES the paywall, which returns the
 * user to the previous screen, so there is deliberately no separate `back`.
 */
data class PaywallExtraButton(
    val text: String? = null,
    val action: String? = null,
    /** `link`: the page to open. `share`: the optional link the share sheet carries. */
    val url: String? = null,
    /** `share` only: the text the share sheet carries. */
    val share_text: String? = null,
    val bg_color: String? = null,
    val text_color: String? = null,
    val font_size: Float? = null,
    /** `filled` (default) draws a button; `text` draws a tappable label like the restore link. */
    val style: String? = null,
    /** Its own radius; unset inherits the CTA's so existing paywalls are untouched. */
    val corner_radius: Float? = null,
    /** its label weight; unset = medium (`text`) / semibold (`filled`), as before. */
    val font_weight: String? = null,
)

data class PaywallDismiss(
    val type: String = "x_button", // "x_button", "swipe", "text_link"
    val style: String? = null,
    val allowed: Boolean = true,
    val delay_seconds: Int? = null,
    val text: String? = null,
    /** a `text_link`'s weight; unset = normal, as before. */
    val font_weight: String? = null,
    /**
     * Placement, colour and size for the X / back chevron. Unset keeps the
     * previous hardcoded top-right, white and 16sp.
     */
    val position: String? = null,
    val color: String? = null,
    val size: Float? = null,
    /** The Back button is its OWN control, configured independently of Close. */
    val back: PaywallBackButton? = null,
    /**
     * the shape behind the X / chevron (`disc` unset, `ring`, `none`) and the close glyph (`x` unset,
     * `ellipsis`); resolved by [PaywallPurchaseElements.dismissGlyphBackground] / [PaywallPurchaseElements.dismissGlyph].
     */
    val glyph_background: String? = null,
    val glyph: String? = null,
    /**
     * a `rounded_square` backing's corner radius (0-24, unset 10) and the disc / square fill (unset = black at
     * 0.3, as before); [PaywallPurchaseElements.dismissCornerRadius] / [PaywallPurchaseElements.dismissFill].
     */
    val glyph_corner_radius: Float? = null,
    val glyph_bg_color: String? = null,
    /** A `swipe_down` paywall's grab handle at the top centre: drawn unless authored `false` ([PaywallPurchaseElements.showsGrabHandle]). */
    val show_grab_handle: Boolean? = null,
    /** where the control sits and how big its box is ([PaywallCloseGeometry]); unset = 16 / 16 / twice the glyph. */
    val inset_top: Float? = null,
    val inset_side: Float? = null,
    val tile_size: Float? = null,
    /** A title centred in the row of the back / close controls, raw (`PaywallVariantLooks.navTitle` reads it). */
    val nav_title: Map<String, Any?>? = null,
)

/** The second dismissal affordance. iOS parity: `PaywallBackButton`. */
data class PaywallBackButton(
    val enabled: Boolean? = null,
    /** `chevron` (default) | `arrow` | `text_link`. */
    val style: String? = null,
    /** Back defaults to the LEFT, the side Close is not, so both can show without overlapping. */
    val position: String? = null,
    val color: String? = null,
    val size: Float? = null,
    val delay_seconds: Int? = null,
    val text: String? = null,
    /** as [PaywallDismiss]'s own ([PaywallCloseGeometry]). */
    val inset_top: Float? = null,
    val inset_side: Float? = null,
    val tile_size: Float? = null,
)

data class PaywallBackground(
    val type: String, // "color", "gradient", "image", "video"
    val value: String? = null, // hex color, gradient def, image URL, or video URL (legacy)
    val colors: List<String>? = null,
    // Full background parity with iOS PaywallBackground
    val color: String? = null,           // hex color (Firestore canonical)
    val gradient: PaywallGradient? = null,
    val image_url: String? = null,
    val image_fit: String? = null,        // "cover" | "contain" | "fill"
    val overlay: String? = null,           // hex color overlay
    // Video background
    val video_url: String? = null,
    val video_poster_url: String? = null,
    val video_muted: Boolean? = null,
    val video_loop: Boolean? = null,
)

/**
 * Linear/radial gradient with stops. Mirrors iOS `PaywallGradient`.
 */
data class PaywallGradient(
    val type: String? = null,    // "linear" | "radial"
    val angle: Double? = null,
    val stops: List<PaywallGradientStop>? = null,
)

data class PaywallGradientStop(
    val color: String? = null,
    val position: Double? = null,
)

// MARK: - Post-purchase config

/**
 * Post-purchase action config (mirrors iOS `PostPurchaseConfig`).
 *
 * Reads `paywall.post_purchase.{on_success,on_failure}` from Firestore.
 * The renderer/host app applies these after a successful or failed purchase
 * (e.g., dismiss, show message, deep link, advance to next onboarding step).
 */
data class PostPurchaseConfig(
    val on_success: PostPurchaseSuccessConfig? = null,
    val on_failure: PostPurchaseFailureConfig? = null,
)

/**
 * what a successful purchase does to the paywall when NO `on_success` is authored (since
 * Android 1.0.65). After [DEFAULT_CLOSE_DELAY_MS] the SDK finishes the paywall — only while
 * it is still showing. An app that already closed it itself gets nothing extra; otherwise `onPaywallDismissed` fires,
 * which also moves an onboarding flow on to its `on_success_target`. An authored action keeps its own branch.
 * iOS `PostPurchaseSuccessPlan`; shared fixture `billing/paywall_success_absent_closes_if_presented`.
 */
data class PostPurchaseSuccessPlan(val closes: Boolean, val delayMs: Int, val reportsDismissed: Boolean) {
    companion object {
        const val DEFAULT_CLOSE_DELAY_MS = 2000

        fun absentOnSuccess(paywallStillPresented: Boolean): PostPurchaseSuccessPlan =
            if (paywallStillPresented) PostPurchaseSuccessPlan(true, DEFAULT_CLOSE_DELAY_MS, true)
            else PostPurchaseSuccessPlan(false, DEFAULT_CLOSE_DELAY_MS, false)
    }
}

data class PostPurchaseSuccessConfig(
    val action: String,            // "dismiss" | "show_message" | "deep_link" | "next_step"
    val message: String? = null,
    val delay_ms: Int? = null,
    val deep_link_url: String? = null,
    val confetti: Boolean? = null,
    val lottie_url: String? = null,
)

/**
 * The colour of the paywall elements that have no colour field of their own (a plan's trial line and feature
 * checks), and of the trial badge: the paywall's own accent, which is its CTA's authored colour. Null means
 * nothing is authored, and the brand accent applies. ONE rule; iOS `PaywallAccent` is the same, and
 * `packages/sdk-shared-fixtures/dto_parsing/paywall_trial_badge_color.fixture.json` pins both.
 */
internal object PaywallAccent {
    /**
     * The CTA's authored colour, as its button resolves it: `cta.style.bg_color`, then `cta.bg_color`. The parser
     * folds them the other way round into `cta.bg_color`, so the raw style is read first here.
     */
    fun ctaHex(config: PaywallConfig): String? =
        ((config.cta?.style as? Map<*, *>)?.get("bg_color") as? String)?.takeIf { it.isNotEmpty() }
            ?: config.cta?.bg_color?.takeIf { it.isNotEmpty() }

    /** The social-proof trial badge: its own `badge_color` (console "Badge Color"), else the paywall's accent. */
    fun trialBadgeHex(data: PaywallSectionData?, config: PaywallConfig): String? =
        data?.badge_color?.takeIf { it.isNotEmpty() } ?: ctaHex(config)
}

data class PostPurchaseFailureConfig(
    val action: String,            // "show_error" | "retry" | "dismiss"
    val message: String? = null,
    val retry_text: String? = null,
    val allow_dismiss: Boolean? = null,
) {
    companion object {
        /**
         * What a failed purchase does: the authored action, else the error banner, so a failure is never silent.
         * A pending purchase (Play PENDING, a slow payment) has not failed and completes later through
         * `onPurchaseCompleted`, so it NEVER runs `on_failure`, authored or not: the paywall stays open with its CTA
         * back. A cancel is not a failure either, and stays as authored. Nor is a provider hand-off
         * (`providerNotAvailable`: the host's provider owns purchases and buys from `onPaywallPurchaseFailed`), so it
         * shows nothing unless `on_failure` is authored. iOS `PostPurchaseFailureConfig.effective`; shared fixtures
         * `billing/paywall_failure_default_by_error_type`, `billing/paywall_failure_pending_is_silent`.
         */
        fun effective(authored: PostPurchaseFailureConfig?, errorType: String): PostPurchaseFailureConfig? {
            if (errorType == "pending") return null
            val base = authored ?: run {
                if (errorType == "userCancelled" || errorType == "pending" || errorType == "providerNotAvailable") return null
                PostPurchaseFailureConfig(action = "show_error")
            }
            // the store has no such product: nothing was charged and a retry can never work, so the paywall says
            // the plan is unavailable, with no retry button, whatever the authored message says. A "dismiss" stays.
            if (errorType == "productNotFound" && (base.action == "show_error" || base.action == "retry")) {
                return PostPurchaseFailureConfig(action = "show_error", message = UNAVAILABLE_MESSAGE, allow_dismiss = base.allow_dismiss)
            }
            return base
        }

        /** what a paywall says when the plan's product is not in the store. Mirrors iOS. */
        const val UNAVAILABLE_MESSAGE = "This plan isn't available right now."
    }
}

// MARK: - Public types

/**
 * Context passed when presenting a paywall.
 */
data class PaywallContext(
    val placement: String,
    val experiment: String? = null,
    val variant: String? = null,
    /**
     * Arbitrary per-presentation attributes. Merged into the
     * `paywall_view` event's properties, so they are queryable in the warehouse alongside
     * `paywall_id` and `placement`. Keys colliding with a reserved property are dropped and warned
     * about, never silently overwritten.
     *
     * This does NOT feed the `{{custom.*}}` template namespace — that path is deferred.
     */
    val customData: Map<String, Any>? = null
) {
    companion object {
        /** Reserved `paywall_view` property names. [customData] may not shadow them. */
        internal val RESERVED_EVENT_KEYS = setOf("paywall_id", "placement") + ai.appdna.sdk.core.ContentStamp.KEYS
    }
}

/**
 * Reason a paywall was dismissed.
 */
enum class DismissReason(val value: String) {
    PURCHASED("purchased"),
    DISMISSED("dismissed"),
    TAPPED_OUTSIDE("tappedOutside"),
    PROGRAMMATIC("programmatic"),
    // Distinguish auto-dismiss after a successful restore
    // from a real first-time purchase. iOS PaywallManager.swift:411 emits
    // `paywall_close { dismiss_reason: "restore_success" }`; Android was
    // collapsing into PURCHASED → "purchased", which contaminated dashboards
    // filtering MTPU vs restore segmentation.
    RESTORE_SUCCESS("restore_success"),
    // The paywall's separate Back button (`dismiss.back`), which is not its close. It emits
    // `paywall_back` instead of `paywall_close` and calls `onPaywallBack` before `onPaywallDismissed`.
    // Inside an onboarding flow it returns the user to the step that opened the paywall.
    BACK("back"),
}

/**
 * Action taken by the user on a paywall.
 */
enum class PaywallAction(val value: String) {
    CTA_TAPPED("cta_tapped"),
    FEATURE_SELECTED("feature_selected"),
    PLAN_CHANGED("plan_changed"),
    LINK_TAPPED("link_tapped"),
    CUSTOM("custom")
}

/**
 * Delegate for paywall lifecycle events.
 *
 * 12-method parity with iOS
 * `AppDNAPaywallDelegate` (AppDNA+Delegates.swift): adds
 * `onPaywallRestoreStarted` / `onPaywallRestoreCompleted` /
 * `onPaywallRestoreFailed` (restore lifecycle) plus
 * `onPostPurchaseDeepLink` / `onPostPurchaseNextStep` (post-purchase
 * dispatch hooks consumed by [PaywallManager.handlePostPurchaseSuccess]).
 */
interface AppDNAPaywallDelegate {
    fun onPaywallPresented(paywallId: String) {}
    fun onPaywallAction(paywallId: String, action: PaywallAction) {}
    fun onPaywallPurchaseStarted(paywallId: String, productId: String) {}
    fun onPaywallPurchaseCompleted(paywallId: String, productId: String, transaction: ai.appdna.sdk.TransactionInfo) {}
    // Widen `error` to `Throwable` (mirrors
    // onPaywallRestoreFailed widening + iOS `error: Error` parity).
    fun onPaywallPurchaseFailed(paywallId: String, error: Throwable) {}

    /**
     * Same failure, plus a stable machine-readable discriminator
     * (`userCancelled` / `productNotFound` / `verificationFailed` / `networkError` /
     * `serverError` / `pending` / `providerNotAvailable` / `unknown`).
     *
     * WHY: a `Throwable` does not survive a Flutter/RN bridge, so wrappers (and hosts that
     * don't want to `when` over a sealed class) had no way to distinguish a user cancel from a
     * declined card. Defaulted to the 2-arg overload so every existing conformer keeps working
     * unchanged — the SDK calls THIS one; hosts that only override the 2-arg still receive it.
     */
    fun onPaywallPurchaseFailed(paywallId: String, error: Throwable, errorType: String) {
        onPaywallPurchaseFailed(paywallId, error)
    }

    /**
     * Same failure, plus the product the user was actually trying to buy.
     *
     * WHY: `onPaywallPurchaseCompleted` / `onPaywallPurchaseStarted` both carry `productId`, but the
     * FAILURE callback did not — so a paywall selling two plans (monthly + annual) told the host
     * only "a purchase failed on paywall X". The host could not retry the right product, could not
     * attribute the failure, and could not tell which plan the card was declined on. The
     * `purchase_failed` ANALYTIC always carried `product_id`; the delegate silently dropped it.
     *
     * `productId` is nullable: some failures happen before a product is in play (e.g. the paywall
     * config itself is missing — [PaywallManager.present]). Null means "no product was selected",
     * never "unknown product".
     *
     * Defaulted through the 3-arg overload so every existing conformer (which may override the
     * 2-arg or the 3-arg form) keeps compiling and keeps receiving the callback unchanged. The SDK
     * always calls THIS one.
     */
    fun onPaywallPurchaseFailed(
        paywallId: String,
        error: Throwable,
        errorType: String,
        productId: String?,
    ) {
        onPaywallPurchaseFailed(paywallId, error, errorType)
    }
    fun onPaywallDismissed(paywallId: String) {}
    /**
     * The user tapped the paywall's Back button (`dismiss.back`), not its close. Fires BEFORE
     * [onPaywallDismissed], which still follows because the paywall still leaves the screen. Inside an
     * onboarding flow the user returns to the step that opened the paywall (the flow's
     * `on_dismiss_target` is not taken); shown on its own, the paywall closes.
     */
    fun onPaywallBack(paywallId: String) {}
    // Validate a promo code entered by the user. Call the completion handler with `true` if valid, `false` otherwise.
    fun onPromoCodeSubmit(paywallId: String, code: String, completion: (Boolean) -> Unit) { completion(false) }

    // Restore lifecycle (mirrors iOS
    // AppDNAPaywallDelegate.onPaywallRestore{Started,Completed,Failed}).
    fun onPaywallRestoreStarted(paywallId: String) {}
    fun onPaywallRestoreCompleted(paywallId: String, productIds: List<String>) {}
    fun onPaywallRestoreFailed(paywallId: String, error: Throwable) {}

    // Post-purchase dispatch hooks (mirrors iOS
    // AppDNAPaywallDelegate.onPostPurchase{DeepLink,NextStep}).
    /** Fired after a successful purchase when post_purchase.on_success.action == "deep_link". */
    fun onPostPurchaseDeepLink(paywallId: String, url: String) {}
    /** Fired after a successful purchase when post_purchase.on_success.action == "next_step". */
    fun onPostPurchaseNextStep(paywallId: String) {}
}

// MARK: - Parsing helpers

internal object PaywallConfigParser {

    @Suppress("UNCHECKED_CAST")
    fun parsePaywalls(data: Map<String, Any>): Map<String, PaywallConfig> {
        // Firestore doc structure: { "paywalls": { "uuid1": {...}, "uuid2": {...} } }
        // Unwrap the "paywalls" wrapper if present, otherwise treat data as flat map
        val paywallMap = data.objMap(SURFACE, "root", "paywalls") ?: data
        val parsed = mutableMapOf<String, PaywallConfig>()
        for ((key, value) in paywallMap) {
            if (value is Map<*, *>) {
                try {
                    val map = value as Map<String, Any>
                    parsed[key] = parseWithDarkVariant(key, map)
                } catch (_: Exception) {}
            }
        }
        return parsed
    }

    /** Parse a single paywall from a per-item Firestore document. */
    @Suppress("UNCHECKED_CAST")
    fun parseSinglePaywall(id: String, data: Map<String, Any>): PaywallConfig? {
        return try {
            parseWithDarkVariant(id, data)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * The paywall and its dark variant beside it ([PaywallDarkVariant]). A variant that fails to parse
     * is dropped rather than the paywall: it then draws its light colours in dark appearance, as before.
     */
    internal fun parseWithDarkVariant(id: String, map: Map<String, Any>): PaywallConfig {
        // Both are parsed with the rules of the document's `render_revision` applied ([PaywallRenderRevision]).
        val light = parsePaywallConfig(id, PaywallRenderRevision.applied(map))
        val darkDoc = PaywallDarkVariant.overlaid(map) ?: return light
        val dark = try { parsePaywallConfig(id, PaywallRenderRevision.applied(darkDoc)) } catch (e: Exception) {
            ai.appdna.sdk.Log.error { "Paywall dark variant parse failed, drawing the light colours in dark appearance: ${e.message}" }
            null
        }
        return light.copy(darkVariant = dark)
    }

    @Suppress("UNCHECKED_CAST")
    private fun parsePaywallConfig(id: String, map: Map<String, Any>): PaywallConfig {
        // What a mis-typed field on the DOCUMENT itself is reported against. Each nested
        // object below names its own sub-path instead ("dismiss.back", "haptic.triggers"), because
        // "a boolean where a string belongs" is unactionable without knowing which object.
        val docPath = "paywalls[$id]"
        val layoutMap = map.objMap(SURFACE, docPath, "layout") ?: emptyMap()

        // Sections live at `layout.sections`
        // (Firestore canonical) per the server validator + sync service. Top-
        // level `sections` is iOS' legacy fallback. Resolve in iOS' priority:
        // top-level wins, layout.sections fills in.
        val sectionsRaw = (map.listOfMaps(SURFACE, docPath, "sections"))
            ?: (layoutMap.listOfMaps(SURFACE, docPath, "sections"))
            ?: emptyList()
        // Wrap as ImmutableList for Compose stability.
        val sections = sectionsRaw.map { parseSectionFromMap(it) }.toImmutableList()

        // Same fallback chain for `background`.
        // The PaywallBackground branch below now resolves either map.
        val bgMap = (map.objMap(SURFACE, docPath, "background"))
            ?: (layoutMap.objMap(SURFACE, docPath, "background"))

        // Parse layout-level sections + background +
        // global_style passthrough. Section parsing already happened above so
        // the layout's `sections` field carries the SAME ImmutableList for any
        // consumer that walks `config.layout.sections` directly.
        val layout = PaywallLayout(
            type = layoutMap.str(SURFACE, "layout", "type") ?: "stack",
            spacing = (layoutMap.num(SURFACE, "layout", "spacing"))?.toFloat(),
            padding = (layoutMap.num(SURFACE, "layout", "padding"))?.toFloat(),
            //
            footer_padding = (layoutMap.num(SURFACE, "layout", "footer_padding"))?.toFloat(),
            scroll_cue = layoutMap.bool(SURFACE, "layout", "scroll_cue"),
            plan_display_style = layoutMap.str(SURFACE, "layout", "plan_display_style"),
            sections = sections,
            // background built below — re-assigned via copy() after we have it
            background = null,
            global_style = layoutMap.objMap(SURFACE, docPath, "global_style"),
            presentation = ai.appdna.sdk.core.SurfacePresentationConfig.fromMap(layoutMap?.get("presentation")),
        )

        val dismissMap = map.objMap(SURFACE, docPath, "dismiss")
        val dismiss = dismissMap?.let {
            // iOS Codable keys read `style` first
            // and fall back to `type` (`PaywallConfig.swift:567-573`). Server
            // writes `style` per validator (`paywall.schema.ts:206`). Android
            // previously read only `type` so EVERY paywall rendered `x_button`
            // regardless of the console choice (text_link / swipe_down).
            val rawStyle = it.str(SURFACE, "dismiss", "style")
            val rawType = it.str(SURFACE, "dismiss", "type")
            val resolved = rawStyle ?: rawType ?: "x_button"
            PaywallDismiss(
                type = resolved,
                style = rawStyle,
                allowed = it.bool(SURFACE, "dismiss", "allowed") ?: true,
                delay_seconds = (it.num(SURFACE, "dismiss", "delay_seconds"))?.toInt(),
                text = it.str(SURFACE, "dismiss", "text"),
                font_weight = it.str(SURFACE, "dismiss", "font_weight"),
                // Placement, colour and size for the X / back chevron.
                position = it.str(SURFACE, "dismiss", "position"),
                color = it.str(SURFACE, "dismiss", "color"),
                size = (it.num(SURFACE, "dismiss", "size"))?.toFloat(),
                glyph_background = it.str(SURFACE, "dismiss", "glyph_background"),
                glyph = it.str(SURFACE, "dismiss", "glyph"),
                glyph_corner_radius = (it.num(SURFACE, "dismiss", "glyph_corner_radius"))?.toFloat(),
                glyph_bg_color = it.str(SURFACE, "dismiss", "glyph_bg_color"),
                show_grab_handle = it.bool(SURFACE, "dismiss", "show_grab_handle"),
                inset_top = it.num(SURFACE, "dismiss", "inset_top")?.toFloat(),
                inset_side = it.num(SURFACE, "dismiss", "inset_side")?.toFloat(),
                tile_size = it.num(SURFACE, "dismiss", "tile_size")?.toFloat(),
                // The Back button's own config.
                back = (it.objMap(SURFACE, docPath, "back"))?.let { b ->
                    PaywallBackButton(
                        enabled = b.bool(SURFACE, "dismiss.back", "enabled"),
                        style = b.str(SURFACE, "dismiss.back", "style"),
                        position = b.str(SURFACE, "dismiss.back", "position"),
                        color = b.str(SURFACE, "dismiss.back", "color"),
                        size = (b.num(SURFACE, "dismiss.back", "size"))?.toFloat(),
                        delay_seconds = (b.num(SURFACE, "dismiss.back", "delay_seconds"))?.toInt(),
                        text = b.str(SURFACE, "dismiss.back", "text"),
                        inset_top = b.num(SURFACE, "dismiss.back", "inset_top")?.toFloat(),
                        inset_side = b.num(SURFACE, "dismiss.back", "inset_side")?.toFloat(),
                        tile_size = b.num(SURFACE, "dismiss.back", "tile_size")?.toFloat(),
                    )
                },
                nav_title = it.objMap(SURFACE, docPath, "nav_title"),
            )
        }

        val background = bgMap?.let {
            // Full PaywallBackground parity (color/gradient/image/overlay/video)
            @Suppress("UNCHECKED_CAST")
            val gradMap = it.objMap(SURFACE, docPath, "gradient")
            val gradient = gradMap?.let { g ->
                val stops = (g.list(SURFACE, docPath, "stops"))?.mapNotNull { s ->
                    @Suppress("UNCHECKED_CAST")
                    val sm = s as? Map<String, Any> ?: return@mapNotNull null
                    PaywallGradientStop(
                        color = sm.str(SURFACE, "background.gradient.stops", "color"),
                        position = (sm.num(SURFACE, "background.gradient.stops", "position"))?.toDouble(),
                    )
                }
                PaywallGradient(
                    type = g.str(SURFACE, "background.gradient", "type"),
                    angle = (g.num(SURFACE, "background.gradient", "angle"))?.toDouble(),
                    stops = stops,
                )
            }
            PaywallBackground(
                type = it.str(SURFACE, "background", "type") ?: "color",
                // iOS reads `bg.color` first,
                // falls back to `bg.value` (`PaywallRenderer.swift` color
                // resolution). Android previously read only `value` so
                // type=color backgrounds with a `color` field rendered as
                // theme-default (often white).
                value = (it.str(SURFACE, "background", "color")) ?: (it.str(SURFACE, "background", "value")),
                colors = (it.list(SURFACE, docPath, "colors"))?.filterIsInstance<String>(),
                color = it.str(SURFACE, "background", "color"),
                gradient = gradient,
                image_url = it.str(SURFACE, "background", "image_url"),
                image_fit = it.str(SURFACE, "background", "image_fit"),
                overlay = it.str(SURFACE, "background", "overlay"),
                video_url = it.str(SURFACE, "background", "video_url"),
                video_poster_url = it.str(SURFACE, "background", "video_poster_url"),
                video_muted = it.bool(SURFACE, "background", "video_muted"),
                video_loop = it.bool(SURFACE, "background", "video_loop"),
            )
        }

        // iOS Codable key is `animation_config`
        // (`PaywallConfig.swift:31` `case animation = "animation_config"`).
        // Android previously read `map["animation"]` only, so EVERY paywall's
        // entry/dismiss/section_stagger/CTA/plan_selection animation was
        // silently no-op. Accept both keys: prefer canonical, fall back to
        // legacy short key for back-compat with any older client payloads.
        val animMap = (map.objMap(SURFACE, docPath, "animation_config"))
            ?: (map.objMap(SURFACE, docPath, "animation"))
        val animation = animMap?.let {
            ai.appdna.sdk.core.AnimationConfig(
                entry_animation = it.str(SURFACE, "animation_config", "entry_animation"),
                entry_duration_ms = (it.num(SURFACE, "animation_config", "entry_duration_ms"))?.toInt(),
                section_stagger = it.str(SURFACE, "animation_config", "section_stagger"),
                section_stagger_delay_ms = (it.num(SURFACE, "animation_config", "section_stagger_delay_ms"))?.toInt(),
                cta_animation = it.str(SURFACE, "animation_config", "cta_animation"),
                plan_selection_animation = it.str(SURFACE, "animation_config", "plan_selection_animation"),
                dismiss_animation = it.str(SURFACE, "animation_config", "dismiss_animation"),
            )
        }

        // Parse localizations
        val locMap = map.objMap(SURFACE, docPath, "localizations")
        val localizations = locMap?.mapValues { (_, v) ->
            (v as? Map<*, *>)?.entries?.associate { (k, val2) ->
                (k as? String ?: "") to (val2 as? String ?: "")
            } ?: emptyMap()
        }

        // Parse haptic config
        val hapticMap = map.objMap(SURFACE, docPath, "haptic")
        val haptic = hapticMap?.let { h ->
            val triggersMap = h.objMap(SURFACE, docPath, "triggers")
            ai.appdna.sdk.core.HapticConfig(
                enabled = h.bool(SURFACE, "haptic", "enabled") ?: false,
                triggers = triggersMap?.let { t ->
                    // Read all 8 fields, not just 3.
                    // Without the missing 5, console-saved haptic configs
                    // for step_advance/option_select/toggle/form_submit/
                    // error events silently no-op on Android paywalls.
                    ai.appdna.sdk.core.HapticTriggers(
                        on_step_advance = t.str(SURFACE, "haptic.triggers", "on_step_advance"),
                        on_button_tap = t.str(SURFACE, "haptic.triggers", "on_button_tap"),
                        on_plan_select = t.str(SURFACE, "haptic.triggers", "on_plan_select"),
                        on_option_select = t.str(SURFACE, "haptic.triggers", "on_option_select"),
                        on_toggle = t.str(SURFACE, "haptic.triggers", "on_toggle"),
                        on_form_submit = t.str(SURFACE, "haptic.triggers", "on_form_submit"),
                        on_error = t.str(SURFACE, "haptic.triggers", "on_error"),
                        on_success = t.str(SURFACE, "haptic.triggers", "on_success"),
                    )
                } ?: ai.appdna.sdk.core.HapticTriggers(),
            )
        }

        // Parse particle effect
        val particleMap = map.objMap(SURFACE, docPath, "particle_effect")
        val particleEffect = particleMap?.let { p ->
            ai.appdna.sdk.core.ParticleEffect(
                type = p.str(SURFACE, "particle_effect", "type") ?: "confetti",
                trigger = p.str(SURFACE, "particle_effect", "trigger") ?: "on_purchase",
                duration_ms = (p.num(SURFACE, "particle_effect", "duration_ms"))?.toInt() ?: 2500,
                intensity = p.str(SURFACE, "particle_effect", "intensity") ?: "medium",
                colors = (p.list(SURFACE, docPath, "colors"))?.filterIsInstance<String>(),
            )
        }

        // Parse post-purchase config
        @Suppress("UNCHECKED_CAST")
        val postPurchaseMap = map.objMap(SURFACE, docPath, "post_purchase")
        val postPurchase = postPurchaseMap?.let { pp ->
            @Suppress("UNCHECKED_CAST")
            val onSuccess = (pp.objMap(SURFACE, docPath, "on_success"))?.let { s ->
                PostPurchaseSuccessConfig(
                    action = s.str(SURFACE, "post_purchase.on_success", "action") ?: "dismiss",
                    message = s.str(SURFACE, "post_purchase.on_success", "message"),
                    delay_ms = (s.num(SURFACE, "post_purchase.on_success", "delay_ms"))?.toInt(),
                    deep_link_url = s.str(SURFACE, "post_purchase.on_success", "deep_link_url"),
                    confetti = s.bool(SURFACE, "post_purchase.on_success", "confetti"),
                    lottie_url = s.str(SURFACE, "post_purchase.on_success", "lottie_url"),
                )
            }
            @Suppress("UNCHECKED_CAST")
            val onFailure = (pp.objMap(SURFACE, docPath, "on_failure"))?.let { f ->
                PostPurchaseFailureConfig(
                    action = f.str(SURFACE, "post_purchase.on_failure", "action") ?: "show_error",
                    message = f.str(SURFACE, "post_purchase.on_failure", "message"),
                    retry_text = f.str(SURFACE, "post_purchase.on_failure", "retry_text"),
                    allow_dismiss = f.bool(SURFACE, "post_purchase.on_failure", "allow_dismiss"),
                )
            }
            PostPurchaseConfig(on_success = onSuccess, on_failure = onFailure)
        }

        // Parse top-level `plans` (iOS fallback
        // path when no `plans`-type section exists). Reuse `parsePlanFromMap`.
        val topLevelPlans = (map.list(SURFACE, docPath, "plans"))
            ?.mapIndexedNotNull { idx, p ->
                @Suppress("UNCHECKED_CAST")
                (p as? Map<String, Any>)?.let { parsePlanFromMap(it).withFallbackId(idx) }
            }
            ?.toImmutableList()

        // Parse top-level `cta`. Reuses the
        // same shape iOS reads via `config.cta?.text`.
        val topLevelCtaMap = map.objMap(SURFACE, docPath, "cta")
        val topLevelCta = topLevelCtaMap?.let { ctaMap ->
            val rawStyle = ctaMap["style"]
            val styleMap = rawStyle as? Map<*, *>
            PaywallCTA(
                text = ctaMap.str(SURFACE, "cta", "text") ?: "",
                style = rawStyle,
                bg_color = ctaMap.str(SURFACE, "cta", "bg_color")
                    ?: (styleMap?.get("bg_color") as? String),
                text_color = ctaMap.str(SURFACE, "cta", "text_color")
                    ?: (styleMap?.get("text_color") as? String),
                corner_radius = (ctaMap.num(SURFACE, "cta", "corner_radius"))?.toDouble()
                    ?: (styleMap?.get("corner_radius") as? Number)?.toDouble(),
                height = (ctaMap.num(SURFACE, "cta", "height"))?.toDouble()
                    ?: (styleMap?.get("height") as? Number)?.toDouble(),
                font_size = (ctaMap.num(SURFACE, "cta", "font_size"))?.toDouble()
                    ?: (styleMap?.get("font_size") as? Number)?.toDouble(),
                padding_vertical = (ctaMap.num(SURFACE, "cta", "padding_vertical"))?.toDouble()
                    ?: (styleMap?.get("padding_vertical") as? Number)?.toDouble(),
                name_plan = ctaMap.bool(SURFACE, "cta", "name_plan"),
                plan_format = ctaMap.str(SURFACE, "cta", "plan_format"),
            )
        }

        // Fold the resolved background into the
        // PaywallLayout so any consumer reading `config.layout.background`
        // sees the same value as `config.background` (both are populated).
        val layoutWithBackground = layout.copy(background = background)

        return PaywallConfig(
            id = map.str(SURFACE, docPath, "id") ?: id,
            name = map.str(SURFACE, docPath, "name") ?: "",
            layout = layoutWithBackground,
            sections = sections,
            dismiss = dismiss,
            background = background,
            animation = animation,
            localizations = localizations,
            default_locale = map.str(SURFACE, docPath, "default_locale"),
            haptic = haptic,
            particle_effect = particleEffect,
            video_background_url = map.str(SURFACE, docPath, "video_background_url"),
            // Top-level placement / version / audience / post-purchase
            placement = map.str(SURFACE, docPath, "placement"),
            placement_label = map.str(SURFACE, docPath, "placement_label"),
            version = (map.num(SURFACE, docPath, "version"))?.toInt(),
            post_purchase = postPurchase,
            audience_rules = map["audience_rules"],
            // Top-level plans + cta.
            plans = topLevelPlans,
            cta = topLevelCta,
            served_from = ai.appdna.sdk.core.ServedFrom.parse(map["served_from"]),
        )
    }

    @Suppress("UNCHECKED_CAST")
    /** a `comparison_table` content block's `field_config`, read as the paywall section's data (same keys). */
    internal fun comparisonTableFromBlock(fieldConfig: Map<String, Any>?): PaywallSection =
        parseSectionFromMap(mapOf("id" to "block", "type" to "comparison_table", "config" to (fieldConfig ?: emptyMap<String, Any>())))

    private fun parseSectionFromMap(map: Map<String, Any>): PaywallSection {
        val type = map["type"] as? String ?: ""
        // These two are read BEFORE `path` exists, because `path` is built from the section id
        // below — so they name the section by the only handle available here.
        val sectionHandle = "sections[${map["id"] as? String ?: type}]"
        val dataMap = (map.objMap(SURFACE, sectionHandle, "data"))
            ?: (map.objMap(SURFACE, sectionHandle, "config"))

        /*
         * The reads below NOTICE a present-but-wrong-typed field instead of absorbing it.
         *
         * `as?` yields null for "absent", "null" and "wrong type" alike, so a `corner_radius` the
         * console sent as `"12"` was indistinguishable from one nobody set — the author's value was
         * dropped and nothing anywhere knew. iOS has always known, because `Codable` throws; this
         * is the Android half of that, reported through the same configuration-issue path.
         *
         * `path` names the field for the report. The section's own id is the most specific handle
         * the parser has here, and it is what an author sees in the console.
         */
        val sectionPath = sectionHandle
        val path = "$sectionPath.config"

        val data = dataMap?.let { d ->
            PaywallSectionData(
                title = d.str(SURFACE, path, "title"),
                alt = d.str(SURFACE, path, "alt"),
                subtitle = d.str(SURFACE, path, "subtitle"),
                image_url = d.str(SURFACE, path, "image_url"),
                image_alignment = d.str(SURFACE, path, "image_alignment"),
                image_max_height = d.num(SURFACE, path, "image_max_height")?.toFloat(),
                // Data-level title_style /
                // subtitle_style decoded from text-style maps.
                title_style = parseDataTextStyle(d["title_style"], "$path.title_style"),
                text_wrap = d.str(SURFACE, path, "text_wrap"),
                subtitle_style = parseDataTextStyle(d["subtitle_style"], "$path.subtitle_style"),
                quote_style = parseDataTextStyle(d["quote_style"], "$path.quote_style"),
                author_style = parseDataTextStyle(d["author_style"], "$path.author_style"),
                // Wrap features/plans as ImmutableList.
                features = (d.list(SURFACE, path, "features"))?.filterIsInstance<String>()?.toImmutableList(),
                item_subtitle_color = d.str(SURFACE, path, "item_subtitle_color"),
                item_subtitle_font_size = d.num(SURFACE, path, "item_subtitle_font_size")?.toFloat(),
                item_image_shape = d.str(SURFACE, path, "item_image_shape"),
                item_excluded_color = d.str(SURFACE, path, "item_excluded_color"),
                plans = (d.list(SURFACE, path, "plans"))?.mapIndexedNotNull { idx, planData ->
                    if (planData is Map<*, *>) {
                        @Suppress("UNCHECKED_CAST")
                        parsePlanFromMap(planData as Map<String, Any>).withFallbackId(idx)
                    } else null
                }?.toImmutableList(),
                cta = (d.objMap(SURFACE, path, "cta"))?.let { ctaMap ->
                    val rawStyle = ctaMap["style"]
                    val styleMap = rawStyle as? Map<*, *>
                    PaywallCTA(
                        text = ctaMap.str(SURFACE, "$path.cta", "text") ?: "",
                        style = rawStyle,
                        bg_color = ctaMap.str(SURFACE, "$path.cta", "bg_color")
                            ?: (styleMap?.get("bg_color") as? String),
                        text_color = ctaMap.str(SURFACE, "$path.cta", "text_color")
                            ?: (styleMap?.get("text_color") as? String),
                        corner_radius = (ctaMap.num(SURFACE, "$path.cta", "corner_radius"))?.toDouble()
                            ?: (styleMap?.get("corner_radius") as? Number)?.toDouble(),
                        // PaywallCTAStyle extras (height/font_size/padding_vertical)
                        height = (ctaMap.num(SURFACE, "$path.cta", "height"))?.toDouble()
                            ?: (styleMap?.get("height") as? Number)?.toDouble(),
                        font_size = (ctaMap.num(SURFACE, "$path.cta", "font_size"))?.toDouble()
                            ?: (styleMap?.get("font_size") as? Number)?.toDouble(),
                        padding_vertical = (ctaMap.num(SURFACE, "$path.cta", "padding_vertical"))?.toDouble()
                            ?: (styleMap?.get("padding_vertical") as? Number)?.toDouble(),
                    )
                },
                rating = d.num(SURFACE, path, "rating")?.toDouble(),
                review_count = d.num(SURFACE, path, "review_count")?.toInt(),
                testimonial = d.str(SURFACE, path, "testimonial"),
                sub_type = d.str(SURFACE, path, "sub_type"),
                proof_items = d.list(SURFACE, path, "proof_items")?.toList(),
                countdown_seconds = d.num(SURFACE, path, "countdown_seconds")?.toInt(),
                text = d.str(SURFACE, path, "text"),
                guarantee_text = d.str(SURFACE, path, "guarantee_text"),
                height = d.num(SURFACE, path, "height")?.toFloat(),
                corner_radius = d.num(SURFACE, path, "corner_radius")?.toFloat(),
                lottie_height = d.num(SURFACE, path, "lottie_height")?.toFloat(),
                video_height = d.num(SURFACE, path, "video_height")?.toFloat(),
                spacer_height = d.num(SURFACE, path, "spacer_height")?.toFloat(),
                quote = d.str(SURFACE, path, "quote"),
                author_name = d.str(SURFACE, path, "author_name"),
                author_role = d.str(SURFACE, path, "author_role"),
                avatar_url = d.str(SURFACE, path, "avatar_url"),
                author_bg_color = d.str(SURFACE, path, "author_bg_color"),
                // Rich media fields
                lottie_url = d.str(SURFACE, path, "lottie_url"),
                lottie_loop = d.bool(SURFACE, path, "lottie_loop"),
                lottie_speed = d.num(SURFACE, path, "lottie_speed")?.toFloat(),
                rive_url = d.str(SURFACE, path, "rive_url"),
                rive_state_machine = d.str(SURFACE, path, "rive_state_machine"),
                video_url = d.str(SURFACE, path, "video_url"),
                video_thumbnail_url = d.str(SURFACE, path, "video_thumbnail_url"),
                video_autoplay = d.bool(SURFACE, path, "video_autoplay"),
                video_loop = d.bool(SURFACE, path, "video_loop"),
                // Countdown section
                variant = d.str(SURFACE, path, "variant"),
                duration_seconds = d.num(SURFACE, path, "duration_seconds")?.toInt(),
                target_datetime = d.str(SURFACE, path, "target_datetime"),
                show_days = d.bool(SURFACE, path, "show_days"),
                show_hours = d.bool(SURFACE, path, "show_hours"),
                show_minutes = d.bool(SURFACE, path, "show_minutes"),
                show_seconds = d.bool(SURFACE, path, "show_seconds"),
                labels = (d.obj(SURFACE, path, "labels"))?.entries?.associate { (k, v) -> (k as? String ?: "") to (v as? String ?: "") },
                on_expire_action = d.str(SURFACE, path, "on_expire_action"),
                expired_text = d.str(SURFACE, path, "expired_text"),
                accent_color = d.str(SURFACE, path, "accent_color"),
                badge_color = d.str(SURFACE, path, "badge_color"),
                background_color = d.str(SURFACE, path, "background_color"),
                font_size = d.num(SURFACE, path, "font_size")?.toFloat(),
                alignment = d.str(SURFACE, path, "alignment"),
                // Legal section
                color = d.str(SURFACE, path, "color"),
                links = (d.list(SURFACE, path, "links"))?.mapNotNull { linkData ->
                    (linkData as? Map<String, Any>)?.let { lm ->
                        PaywallLink(
                            label = lm.str(SURFACE, "$path.links", "label") ?: "",
                            url = lm.str(SURFACE, "$path.links", "url") ?: "",
                            // Link action ("restore", "url", etc.) parity
                            action = lm.str(SURFACE, "$path.links", "action"),
                        )
                    }
                },
                // Divider section
                thickness = d.num(SURFACE, path, "thickness")?.toFloat(),
                /*
                 * 🔴 ONLY FOR A DIVIDER, because `style` means two different things.
                 *
                 * This reader runs for EVERY section type, and on a divider `config.style` is a
                 * string ("solid"/"dashed") while on every other section it is the console's
                 * `SectionStyleSchema` OBJECT — `{container, elements: {title: {text_style: …}}}`.
                 * So a type-blind `str()` reported a mismatch for each one, and a real paywall
                 * emitted FOUR `sdk_decode_dropped` events per config fetch:
                 *
                 *     Config dropped [paywall]: sections[header].config.style:
                 *       expected a string, found LinkedHashMap ({elements={subtitle=…, title=…}})
                 *
                 * Nothing was actually dropped — the divider's `line_style` is correctly nil on a
                 * header — but the SDK was reporting published config as unusable on every
                 * fetch, for every paywall, which poisons the one signal built to find real drops.
                 * Measured on a device only once the reporter started logging what it reports.
                 */
                line_style = if (type == "divider") d.str(SURFACE, path, "style") else null,
                margin_top = d.num(SURFACE, path, "margin_top")?.toFloat(),
                margin_bottom = d.num(SURFACE, path, "margin_bottom")?.toFloat(),
                margin_horizontal = d.num(SURFACE, path, "margin_horizontal")?.toFloat(),
                label_text = d.str(SURFACE, path, "label_text"),
                label_color = d.str(SURFACE, path, "label_color"),
                label_font_weight = d.str(SURFACE, path, "label_font_weight"),
                digit_font_size = d.num(SURFACE, path, "digit_font_size")?.toFloat(),
                digit_font_weight = d.str(SURFACE, path, "digit_font_weight"),
                text_color = d.str(SURFACE, path, "text_color"),
                label_bg_color = d.str(SURFACE, path, "label_bg_color"),
                label_font_size = d.num(SURFACE, path, "label_font_size")?.toFloat(),
                // Countdown layout selector.
                layout = d.str(SURFACE, path, "layout"),
                // Sticky footer section
                cta_text = d.str(SURFACE, path, "cta_text"),
                cta_bg_color = d.str(SURFACE, path, "cta_bg_color"),
                cta_text_color = d.str(SURFACE, path, "cta_text_color"),
                cta_corner_radius = d.num(SURFACE, path, "cta_corner_radius")?.toFloat(),
                secondary_text = d.str(SURFACE, path, "secondary_text"),
                secondary_action = d.str(SURFACE, path, "secondary_action"),
                secondary_url = d.str(SURFACE, path, "secondary_url"),
                legal_text = d.str(SURFACE, path, "legal_text"),
                legal_font_size = d.num(SURFACE, path, "legal_font_size")?.toFloat(),
                legal_text_color = d.str(SURFACE, path, "legal_text_color"),
                blur_background = d.bool(SURFACE, path, "blur_background"),
                padding = d.num(SURFACE, path, "padding")?.toFloat(),
                // Carousel section
                pages = (d.list(SURFACE, path, "pages"))?.mapNotNull { pageData ->
                    (pageData as? Map<String, Any>)?.let { pm ->
                        @Suppress("UNCHECKED_CAST")
                        val childSections = (pm.listOfMaps(SURFACE, path, "children"))?.map { parseSectionFromMap(it) }
                        PaywallCarouselPage(
                            id = pm.str(SURFACE, "$path.pages", "id") ?: "",
                            children = childSections,
                        )
                    }
                },
                auto_scroll = d.bool(SURFACE, path, "auto_scroll"),
                auto_scroll_interval_ms = d.num(SURFACE, path, "auto_scroll_interval_ms")?.toInt(),
                show_indicators = d.bool(SURFACE, path, "show_indicators"),
                indicator_color = d.str(SURFACE, path, "indicator_color"),
                indicator_active_color = d.str(SURFACE, path, "indicator_active_color"),
                // Timeline / Icon grid items
                items = (d.list(SURFACE, path, "items"))?.mapNotNull { itemData ->
                    (itemData as? Map<String, Any>)?.let { im ->
                        PaywallGenericItem(
                            id = im.str(SURFACE, "$path.items", "id"),
                            title = im.str(SURFACE, "$path.items", "title"),
                            subtitle = im.str(SURFACE, "$path.items", "subtitle"),
                            icon = im.str(SURFACE, "$path.items", "icon"),
                            status = im.str(SURFACE, "$path.items", "status"),
                            label = im.str(SURFACE, "$path.items", "label"),
                            description = im.str(SURFACE, "$path.items", "description"),
                            // Features-list extras parity
                            text = im.str(SURFACE, "$path.items", "text"),
                            image_url = im.str(SURFACE, "$path.items", "image_url"),
                            included = im.bool(SURFACE, "$path.items", "included"),
                            emoji = im.str(SURFACE, "$path.items", "emoji"),
                            color = im.str(SURFACE, "$path.items", "color"),
                            icon_color = im.str(SURFACE, "$path.items", "icon_color"),
                            icon_bg_color = im.str(SURFACE, "$path.items", "icon_bg_color"),
                            icon_border_color = im.str(SURFACE, "$path.items", "icon_border_color"),
                        )
                    }
                },
                line_color = d.str(SURFACE, path, "line_color"),
                completed_color = d.str(SURFACE, path, "completed_color"),
                current_color = d.str(SURFACE, path, "current_color"),
                upcoming_color = d.str(SURFACE, path, "upcoming_color"),
                show_line = d.bool(SURFACE, path, "show_line"),
                compact = d.bool(SURFACE, path, "compact"),
                // Icon grid / comparison table
                // A comparison table's `columns` is a list of header labels, read by `table_columns` below.
                columns = d.numSharedWithList(SURFACE, path, "columns")?.toInt(),
                icon_size = d.num(SURFACE, path, "icon_size")?.toFloat(),
                icon_color = d.str(SURFACE, path, "icon_color"),
                spacing = d.num(SURFACE, path, "spacing")?.toFloat(),
                feature_columns = d.num(SURFACE, path, "feature_columns")?.toInt(),
                feature_gap = d.num(SURFACE, path, "feature_gap")?.toFloat(),
                // Comparison table section
                /*
                 * 🔴 BOTH SHAPES, and only the object one was accepted.
                 *
                 * `columns` is the fallback key, and an author (or a template) writes it as a plain
                 * list of LABELS — `["Free", "Premium"]`. `mapNotNull` kept only `Map` elements, so
                 * every string was dropped and the table rendered its rows with NO COLUMN HEADERS,
                 * while iOS drew them: `PaywallRenderer.swift` falls back to `columns as? [String]`.
                 *
                 * Measured on dev: 2 of 2 comparison tables carry `columns` as a string array, one
                 * of them on an ACTIVE paywall. So this was not a latent asymmetry — it was a live
                 * table that said what it compared on one platform and not the other. A string
                 * carries no highlight, which is the one thing the object form adds.
                 */
                table_columns = ((d["table_columns"] ?: d["columns"]) as? List<*>)?.mapNotNull { colData ->
                    when (colData) {
                        is Map<*, *> -> {
                            @Suppress("UNCHECKED_CAST") val cm = colData as Map<String, Any>
                            PaywallTableColumn(
                                label = cm.str(SURFACE, "$path.table_columns", "label") ?: "",
                                highlighted = cm.bool(SURFACE, "$path.table_columns", "highlighted"),
                                color = cm.str(SURFACE, "$path.table_columns", "color"),
                            )
                        }
                        is String -> PaywallTableColumn(label = colData, highlighted = null)
                        else -> null
                    }
                },
                rows = (d.list(SURFACE, path, "rows"))?.mapNotNull { rowData ->
                    (rowData as? Map<String, Any>)?.let { rm ->
                        PaywallTableRow(
                            feature = rm.str(SURFACE, "$path.rows", "feature") ?: "",
                            values = (rm.list(SURFACE, path, "values"))?.filterIsInstance<String>() ?: emptyList(),
                        )
                    }
                },
                // a malformed item costs that item; an item with no question is dropped.
                faq_items = (d.list(SURFACE, path, "faq_items"))?.mapNotNull { item ->
                    (item as? Map<String, Any>)?.let { im ->
                        val q = im.str(SURFACE, path, "question")?.trim().orEmpty()
                        if (q.isEmpty()) null else PaywallFaqItem(question = q, answer = im.str(SURFACE, path, "answer").orEmpty())
                    }
                },
                expand_first = d.bool(SURFACE, path, "expand_first"),
                question_color = d.str(SURFACE, path, "question_color"),
                answer_color = d.str(SURFACE, path, "answer_color"),
                check_color = d.str(SURFACE, path, "check_color"),
                cross_color = d.str(SURFACE, path, "cross_color"),
                highlight_color = d.str(SURFACE, path, "highlight_color"),
                border_color = d.str(SURFACE, path, "border_color"),
                feature_header = d.str(SURFACE, path, "feature_header"),
                header_bg_color = d.str(SURFACE, path, "header_bg_color"),
                header_text_color = d.str(SURFACE, path, "header_text_color"),
                header_font_size = d.num(SURFACE, path, "header_font_size")?.toFloat(),
                header_font_weight = d.str(SURFACE, path, "header_font_weight"),
                cell_text_color = d.str(SURFACE, path, "cell_text_color"),
                cell_font_size = d.num(SURFACE, path, "cell_font_size")?.toFloat(),
                cell_font_weight = d.str(SURFACE, path, "cell_font_weight"),
                row_alt_bg_color = d.str(SURFACE, path, "row_alt_bg_color"),
                partial_color = d.str(SURFACE, path, "partial_color"),
                border_radius = d.num(SURFACE, path, "border_radius")?.toFloat(),
                // Promo input section
                placeholder = d.str(SURFACE, path, "placeholder"),
                button_text = d.str(SURFACE, path, "button_text"),
                success_text = d.str(SURFACE, path, "success_text"),
                error_text = d.str(SURFACE, path, "error_text"),
                // Toggle section
                label = d.str(SURFACE, path, "label"),
                description = d.str(SURFACE, path, "description"),
                default_value = d.bool(SURFACE, path, "default_value"),
                on_color = d.str(SURFACE, path, "on_color"),
                off_color = d.str(SURFACE, path, "off_color"),
                label_color_val = d.str(SURFACE, path, "label_color"),
                description_color = d.str(SURFACE, path, "description_color"),
                icon = d.str(SURFACE, path, "icon"),
                // Reviews carousel section
                reviews = (d.list(SURFACE, path, "reviews"))?.mapNotNull { reviewData ->
                    (reviewData as? Map<String, Any>)?.let { rm ->
                        PaywallReview(
                            text = rm.str(SURFACE, "$path.reviews", "text") ?: "",
                            author = rm.str(SURFACE, "$path.reviews", "author") ?: "",
                            rating = (rm.num(SURFACE, "$path.reviews", "rating"))?.toDouble(),
                            avatar_url = rm.str(SURFACE, "$path.reviews", "avatar_url"),
                            date = rm.str(SURFACE, "$path.reviews", "date"),
                            // Emoji avatar fallback (iOS parity)
                            avatar_emoji = rm.str(SURFACE, "$path.reviews", "avatar_emoji"),
                        )
                    }
                },
                show_rating_stars = d.bool(SURFACE, path, "show_rating_stars"),
                star_color = d.str(SURFACE, path, "star_color"),
                // Gap 10-11: Plan display style + card/badge styling
                plan_display_style = d.str(SURFACE, path, "plan_display_style"),
                card_corner_radius = d.num(SURFACE, path, "card_corner_radius")?.toFloat(),
                card_padding = d.num(SURFACE, path, "card_padding")?.toFloat(),
                card_gap = d.num(SURFACE, path, "card_gap")?.toFloat(),
                card_height = d.num(SURFACE, path, "card_height")?.toFloat(),
                // Pass raw — renderer decodes Bool|String|null into elevation.
                card_shadow = d["card_shadow"],
                badge_position = d.str(SURFACE, path, "badge_position"),
                // The console writes the badge shape under `badge_style` (matching iOS
                // `badgeStyle="badge_style"`); Android read only `badge_shape`, which the console NEVER
                // writes, so the shape was always null → always a pill. Read `badge_style` first,
                // `badge_shape` as a back-compat fallback.
                badge_shape = (d["badge_style"] ?: d["badge_shape"]) as? String,
                badge_bg_color = d.str(SURFACE, path, "badge_bg_color"),
                badge_gradient = (d.objMap(SURFACE, path, "badge_gradient"))?.let { g ->
                    @Suppress("UNCHECKED_CAST")
                    val stopsList = (g.list(SURFACE, path, "stops"))?.mapNotNull { s ->
                        val sm = (s as? Map<String, Any>) ?: return@mapNotNull null
                        PaywallGradientStop(
                            color = sm.str(SURFACE, "$path.badge_gradient.stops", "color"),
                            position = (sm.num(SURFACE, "$path.badge_gradient.stops", "position"))?.toDouble(),
                        )
                    }
                    PaywallGradient(
                        type = g.str(SURFACE, "$path.badge_gradient", "type"),
                        angle = (g.num(SURFACE, "$path.badge_gradient", "angle"))?.toDouble(),
                        stops = stopsList,
                    )
                },
                badge_text_color = d.str(SURFACE, path, "badge_text_color"),
                badge_font_size = d.num(SURFACE, path, "badge_font_size")?.toFloat(),
                // Plan-card show-flags +
                // selection styling. Without these, console-authored
                // plan cards always render flat (name + price + period
                // + badge), and selection state can't tint colors.
                show_plan_icons = d.bool(SURFACE, path, "show_plan_icons"),
                show_plan_images = d.bool(SURFACE, path, "show_plan_images"),
                show_plan_subtitles = d.bool(SURFACE, path, "show_plan_subtitles"),
                show_plan_features = d.bool(SURFACE, path, "show_plan_features"),
                show_savings = d.bool(SURFACE, path, "show_savings"),
                subtitle_position = d.str(SURFACE, path, "subtitle_position"),
                selected_text_color = d.str(SURFACE, path, "selected_text_color"),
                trial_text_color = d.str(SURFACE, path, "trial_text_color"),
                savings_text_color = d.str(SURFACE, path, "savings_text_color"),
                unselected_border_color = d.str(SURFACE, path, "unselected_border_color"),
                unselected_bg_color = d.str(SURFACE, path, "unselected_bg_color"),
                carousel_card_layout = d.str(SURFACE, path, "carousel_card_layout"),
                show_page_dots = d.bool(SURFACE, path, "show_page_dots"),
                selected_border_color = d.str(SURFACE, path, "selected_border_color"),
                selected_bg_color = d.str(SURFACE, path, "selected_bg_color"),
                show_divider = d.bool(SURFACE, path, "show_divider"),
                divider_color = d.str(SURFACE, path, "divider_color"),
                strikethrough_color = d.str(SURFACE, path, "strikethrough_color"),
                // Same manual-mapping trap as field_style: unmapped here
                // these stay null and the renderer branch can never fire.
                strikethrough_font_size = d.num(SURFACE, path, "strikethrough_font_size")?.toFloat(),
                strikethrough_gap = d.num(SURFACE, path, "strikethrough_gap")?.toFloat(),
                price_layout = d.str(SURFACE, path, "price_layout"),
                row_style = d.str(SURFACE, path, "row_style"),
                selection_indicator = d.str(SURFACE, path, "selection_indicator"),
                more_plans_label = d.str(SURFACE, path, "more_plans_label"),
                caption_position = d.str(SURFACE, path, "caption_position"),
                badge_border_color = d.str(SURFACE, path, "badge_border_color"),
                badge_border_width = d.num(SURFACE, path, "badge_border_width")?.toFloat(),
                badge_icon = d.str(SURFACE, path, "badge_icon"),
                // PW-10 — restore button placement on CTA section.
                restore_text = d.str(SURFACE, path, "restore_text"),
                show_restore = d.bool(SURFACE, path, "show_restore"),
                restore_position = d.str(SURFACE, path, "restore_position"),
                restore_text_color = d.str(SURFACE, path, "restore_text_color"),
                restore_bg_color = d.str(SURFACE, path, "restore_bg_color"),
                restore_corner_radius = d.num(SURFACE, path, "restore_corner_radius")?.toFloat(),
                restore_font_size = d.num(SURFACE, path, "restore_font_size")?.toFloat(),
                restore_gap = d.num(SURFACE, path, "restore_gap")?.toFloat(),
                // Authored button actions and extra buttons.
                cta_action = d.str(SURFACE, path, "cta_action"),
                restore_action = d.str(SURFACE, path, "restore_action"),
                cta_url = d.str(SURFACE, path, "cta_url"),
                restore_url = d.str(SURFACE, path, "restore_url"),
                extra_buttons = (d.list(SURFACE, path, "extra_buttons"))?.mapNotNull { raw ->
                    @Suppress("UNCHECKED_CAST")
                    val m = raw as? Map<String, Any?> ?: return@mapNotNull null
                    PaywallExtraButton(
                        text = m.str(SURFACE, "$path.extra_buttons", "text"),
                        action = m.str(SURFACE, "$path.extra_buttons", "action"),
                        url = m.str(SURFACE, "$path.extra_buttons", "url"),
                        share_text = m.str(SURFACE, "$path.extra_buttons", "share_text"),
                        bg_color = m.str(SURFACE, "$path.extra_buttons", "bg_color"),
                        text_color = m.str(SURFACE, "$path.extra_buttons", "text_color"),
                        font_size = (m.num(SURFACE, "$path.extra_buttons", "font_size"))?.toFloat(),
                        style = m.str(SURFACE, "$path.extra_buttons", "style"),
                        corner_radius = (m.num(SURFACE, "$path.extra_buttons", "corner_radius"))?.toFloat(),
                        font_weight = m.str(SURFACE, "$path.extra_buttons", "font_weight"),
                    )
                },
                // CTA gradient + height/font_size (iOS PaywallConfig.swift extras).
                plan_filter = d.str(SURFACE, path, "plan_filter"),
                layout_type = d.str(SURFACE, path, "layout_type"),
                card_bg_color = d.str(SURFACE, path, "card_bg_color"),
                card_text_color = d.str(SURFACE, path, "card_text_color"),
                card_border_radius = d.num(SURFACE, path, "card_border_radius")?.toFloat(),
                body = d.str(SURFACE, path, "body"),
                item_text_color = d.str(SURFACE, path, "item_text_color"),
                item_font_size = d.num(SURFACE, path, "item_font_size")?.toFloat(),
                // the same flat config keys, filled into the groups.
                cta_look = PaywallCtaLook(
                    cta_gradient = (d.objMap(SURFACE, path, "cta_gradient"))?.let { g ->
                        @Suppress("UNCHECKED_CAST")
                        val stopsList = (g.list(SURFACE, path, "stops"))?.mapNotNull { s ->
                            val sm = (s as? Map<String, Any>) ?: return@mapNotNull null
                            PaywallGradientStop(
                                color = sm.str(SURFACE, "$path.cta_gradient.stops", "color"),
                                position = (sm.num(SURFACE, "$path.cta_gradient.stops", "position"))?.toDouble(),
                            )
                        }
                        PaywallGradient(
                            type = g.str(SURFACE, "$path.cta_gradient", "type"),
                            angle = (g.num(SURFACE, "$path.cta_gradient", "angle"))?.toDouble(),
                            stops = stopsList,
                        )
                    },
                    cta_height = d.num(SURFACE, path, "cta_height")?.toFloat(),
                    cta_font_size = d.num(SURFACE, path, "cta_font_size")?.toFloat(),
                    cta_font_weight = d.str(SURFACE, path, "cta_font_weight"),
                    cta_subtitle = d.str(SURFACE, path, "cta_subtitle"),
                    cta_subtitle_color = d.str(SURFACE, path, "cta_subtitle_color"),
                    cta_subtitle_font_size = d.num(SURFACE, path, "cta_subtitle_font_size")?.toFloat(),
                    cta_subtitle_position = d.str(SURFACE, path, "cta_subtitle_position"),
                    border_bottom_width = d.num(SURFACE, path, "border_bottom_width")?.toDouble(),
                    border_bottom_color = d.str(SURFACE, path, "border_bottom_color"),
                    cta_shape = d.str(SURFACE, path, "cta_shape"),
                    cta_point_corner_radius = d.num(SURFACE, path, "cta_point_corner_radius")?.toFloat(),
                ),
                purchase_chrome = PaywallPurchaseChrome(
                    consent_text = d.str(SURFACE, path, "consent_text"),
                    consent_checkbox_color = d.str(SURFACE, path, "consent_checkbox_color"),
                    consent_text_color = d.str(SURFACE, path, "consent_text_color"),
                    consent_link_color = d.str(SURFACE, path, "consent_link_color"),
                    consent_font_size = d.num(SURFACE, path, "consent_font_size")?.toFloat(),
                    footer_note_text = d.str(SURFACE, path, "footer_note_text"),
                    footer_note_icon = d.str(SURFACE, path, "footer_note_icon"),
                    footer_note_icon_style = d.str(SURFACE, path, "footer_note_icon_style"),
                    footer_note_help_icon = d.str(SURFACE, path, "footer_note_help_icon"),
                    footer_note_help_color = d.str(SURFACE, path, "footer_note_help_color"),
                    footer_note_help_url = d.str(SURFACE, path, "footer_note_help_url"),
                    footer_note_bg_color = d.str(SURFACE, path, "footer_note_bg_color"),
                    footer_note_text_color = d.str(SURFACE, path, "footer_note_text_color"),
                    pinned_panel_color = d.str(SURFACE, path, "pinned_panel_color"),
                    pinned_panel_radius = d.num(SURFACE, path, "pinned_panel_radius")?.toFloat(),
                    pinned_panel_top_inset = d.num(SURFACE, path, "pinned_panel_top_inset")?.toFloat(),
                ),
                plan_indicator = PaywallPlanIndicatorLook(
                    radio_position = d.str(SURFACE, path, "radio_position"),
                    radio_color = d.str(SURFACE, path, "radio_color"),
                    radio_unselected_color = d.str(SURFACE, path, "radio_unselected_color"),
                    radio_style = d.str(SURFACE, path, "radio_style"),
                    radio_unselected_style = d.str(SURFACE, path, "radio_unselected_style"),
                    radio_size = d.num(SURFACE, path, "radio_size")?.toFloat(),
                    selected_border_width = d.num(SURFACE, path, "selected_border_width")?.toFloat(),
                    unselected_border_width = d.num(SURFACE, path, "unselected_border_width")?.toFloat(),
                ),
                segmented = PaywallSegmentedToggleLook(
                    show_selected_price = d.bool(SURFACE, path, "show_selected_price"),
                    segmented_width = d.str(SURFACE, path, "segmented_width"),
                    segment_contents = d.str(SURFACE, path, "segment_contents"),
                    segmented_height = d.num(SURFACE, path, "segmented_height")?.toFloat(),
                    segmented_font_size = d.num(SURFACE, path, "segmented_font_size")?.toFloat(),
                ),
                header_badge = PaywallHeaderBadgeLook(
                    badge_text = d.str(SURFACE, path, "badge_text"),
                    badge_italic = d.bool(SURFACE, path, "badge_italic"),
                    badge_gap = d.num(SURFACE, path, "badge_gap")?.toDouble(),
                ),
                image_look = PaywallImageLook(
                    bleed = d.bool(SURFACE, path, "bleed"),
                    fade_bottom = d.bool(SURFACE, path, "fade_bottom"),
                    bleed_top = d.bool(SURFACE, path, "bleed_top"),
                    image_frame = d.str(SURFACE, path, "image_frame"),
                    image_frame_width = d.num(SURFACE, path, "image_frame_width")?.toDouble(),
                    image_frame_color = d.str(SURFACE, path, "image_frame_color"),
                    image_fit = d.str(SURFACE, path, "image_fit"),
                    aspect_ratio = d.str(SURFACE, path, "aspect_ratio"),
                ),
                timeline_look = PaywallTimelineLook(
                    marker_style = d.str(SURFACE, path, "marker_style"),
                    disc_size = d.num(SURFACE, path, "disc_size")?.toFloat(),
                    connector_color = d.str(SURFACE, path, "connector_color"),
                    connector_gradient = (d.objMap(SURFACE, path, "connector_gradient"))?.let { g ->
                        @Suppress("UNCHECKED_CAST")
                        val stopsList = (g.list(SURFACE, path, "stops"))?.mapNotNull { st ->
                            val sm = (st as? Map<String, Any>) ?: return@mapNotNull null
                            PaywallGradientStop(
                                color = sm.str(SURFACE, "$path.connector_gradient.stops", "color"),
                                position = (sm.num(SURFACE, "$path.connector_gradient.stops", "position"))?.toDouble(),
                            )
                        }
                        PaywallGradient(
                            type = g.str(SURFACE, "$path.connector_gradient", "type"),
                            angle = (g.num(SURFACE, "$path.connector_gradient", "angle"))?.toDouble(),
                            stops = stopsList,
                        )
                    },
                    connector_width = d.num(SURFACE, path, "connector_width")?.toFloat(),
                    title_text_color = d.str(SURFACE, path, "title_text_color"),
                    title_font_size = d.num(SURFACE, path, "title_font_size")?.toFloat(),
                    title_font_weight = d.str(SURFACE, path, "title_font_weight"),
                    subtitle_text_color = d.str(SURFACE, path, "subtitle_text_color"),
                    icon_style = d.str(SURFACE, path, "icon_style"),
                    step_gap = d.num(SURFACE, path, "step_gap")?.toFloat(),
                    disc_border_width = d.num(SURFACE, path, "disc_border_width")?.toFloat(),
                ),
                promo_look = PaywallPromoLook(
                    input_bg_color = d.str(SURFACE, path, "input_bg_color"),
                    input_border_color = d.str(SURFACE, path, "input_border_color"),
                    input_text_color = d.str(SURFACE, path, "input_text_color"),
                    input_placeholder_color = d.str(SURFACE, path, "input_placeholder_color"),
                    input_border_width = d.num(SURFACE, path, "input_border_width")?.toFloat(),
                    input_font_size = d.num(SURFACE, path, "input_font_size")?.toFloat(),
                    button_bg = d.str(SURFACE, path, "button_bg"),
                    button_text_color = d.str(SURFACE, path, "button_text_color"),
                    button_font_size = d.num(SURFACE, path, "button_font_size")?.toFloat(),
                    button_font_weight = d.str(SURFACE, path, "button_font_weight"),
                ),
            )
        }

        // Parse per-section style
        val styleMap = map.objMap(SURFACE, path, "style")
        val style = styleMap?.let { parseStyle(it) }

        return PaywallSection(
            type = type,
            data = data,
            style = style,
            // Section id + scroll-collapse parity
            id = map.str(SURFACE, sectionPath, "id"),
            collapse_on_scroll = map.bool(SURFACE, sectionPath, "collapse_on_scroll"),
            zone = map.str(SURFACE, sectionPath, "zone"),
            config = if (type == "chart") dataMap else null,
            link_underline = if (type == "legal") dataMap?.get("link_underline") else null,
            looks = dataMap?.let { m ->
                PaywallSectionLooks(
                    consent_checkbox_shape = m.str(SURFACE, path, "consent_checkbox_shape"),
                    consent_checkbox_size = m.num(SURFACE, path, "consent_checkbox_size")?.toFloat(),
                    consent_dims_cta = m.bool(SURFACE, path, "consent_dims_cta"),
                    consent_checkbox_border_color = m.str(SURFACE, path, "consent_checkbox_border_color"),
                    consent_checkbox_border_width = m.num(SURFACE, path, "consent_checkbox_border_width")?.toFloat(),
                    consent_gap = m.num(SURFACE, path, "consent_gap")?.toFloat(),
                    pinned_fade_color = m.str(SURFACE, path, "pinned_fade_color"),
                    pinned_fade_height = m.num(SURFACE, path, "pinned_fade_height")?.toFloat(),
                    pinned_overlays_body = m.bool(SURFACE, path, "pinned_overlays_body"),
                    cta_disabled_bg_color = m.str(SURFACE, path, "cta_disabled_bg_color"),
                    cta_disabled_text_color = m.str(SURFACE, path, "cta_disabled_text_color"),
                    segmented_padding = m.num(SURFACE, path, "segmented_padding")?.toFloat(),
                    segmented_font_weight = m.str(SURFACE, path, "segmented_font_weight"),
                    connector_tail = m.num(SURFACE, path, "connector_tail")?.toFloat(),
                    button_shadow_color = m.str(SURFACE, path, "button_shadow_color"),
                    button_shadow_blur = m.num(SURFACE, path, "button_shadow_blur")?.toDouble(),
                    button_shadow_x = m.num(SURFACE, path, "button_shadow_x")?.toDouble(),
                    button_shadow_y = m.num(SURFACE, path, "button_shadow_y")?.toDouble(),
                    top_inset = m.num(SURFACE, path, "top_inset")?.toDouble(),
                    guarantee_layout = m.str(SURFACE, path, "guarantee_layout"),
                    title_inline = m.bool(SURFACE, path, "title_inline"),
                    strikethrough_position = m.str(SURFACE, path, "strikethrough_position"),
                    item_font_weight = m.str(SURFACE, path, "item_font_weight"),
                    icon_weight = m.str(SURFACE, path, "icon_weight"),
                    laurel_size = m.num(SURFACE, path, "laurel_size")?.toDouble(),
                    icon_bg_color = m.str(SURFACE, path, "icon_bg_color"),
                    icon_bg_opacity = m.num(SURFACE, path, "icon_bg_opacity")?.toFloat(),
                    icon_bg_size = m.num(SURFACE, path, "icon_bg_size")?.toFloat(),
                    selected_name_color = m.str(SURFACE, path, "selected_name_color"),
                    unselected_name_color = m.str(SURFACE, path, "unselected_name_color"),
                    selected_name_font_size = m.num(SURFACE, path, "selected_name_font_size")?.toFloat(),
                    unselected_name_font_size = m.num(SURFACE, path, "unselected_name_font_size")?.toFloat(),
                    star_size = m.num(SURFACE, path, "star_size")?.toFloat(),
                    star_style = m.str(SURFACE, path, "star_style"),
                ).takeIf { it != PaywallSectionLooks() }
            },
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseStyle(map: Map<String, Any>): ai.appdna.sdk.core.SectionStyleConfig {
        val containerMap = map.objMap(SURFACE, "style", "container")
        val container = containerMap?.let { parseElementStyle(it) }
        val elementsMap = map.objMap(SURFACE, "style", "elements")
        val elements = elementsMap?.mapValues { (_, v) ->
            parseElementStyle(v as? Map<String, Any> ?: emptyMap())
        }
        val margin = map.objMap(SURFACE, "style", "margin")?.let {
            fun side(vararg k: String): Double? = k.firstNotNullOfOrNull { key -> it.num(SURFACE, "style.margin", key)?.toDouble() }
            ai.appdna.sdk.core.SpacingConfig(top = side("top"), right = side("right", "trailing"), bottom = side("bottom"), left = side("left", "leading"))
        }
        return ai.appdna.sdk.core.SectionStyleConfig(container = container, elements = elements, margin = margin)
    }

    @Suppress("UNCHECKED_CAST")
    /**
     * The same parser the renderer uses, reachable from the shared fixture.
     *
     * A fixture that re-implemented this would assert its own arithmetic; the point of the seam is
     * that the value the test compares is the value the screen gets.
     */
    internal fun parseElementStyleForTest(map: Map<String, Any>): ai.appdna.sdk.core.ElementStyleConfig =
        parseElementStyle(map)

    private fun parseElementStyle(map: Map<String, Any>): ai.appdna.sdk.core.ElementStyleConfig {
        // A mis-typed style value is reported rather than absorbed. Element styles are
        // where several rendering defects have lived, and a colour sent as a number or a radius
        // sent as a string is the shape an author or a generator actually produces.
        val path = "style.elements"
        val bgMap = map.objMap(SURFACE, path, "background")
        val bg = bgMap?.let {
            val gradMap = it.objMap(SURFACE, path, "gradient")
            val grad = gradMap?.let { g ->
                val stops = (g.listOfMaps(SURFACE, path, "stops"))?.map { s ->
                    ai.appdna.sdk.core.GradientStopConfig(
                        color = s.str(SURFACE, path, "color") ?: "#000000",
                        position = (s.num(SURFACE, path, "position"))?.toDouble() ?: ai.appdna.sdk.core.BackgroundGradient.UNSET,
                    )
                }
                ai.appdna.sdk.core.GradientConfig(type = g.str(SURFACE, path, "type"), angle = (g.num(SURFACE, path, "angle"))?.toDouble(), stops = stops)
            }
            ai.appdna.sdk.core.BackgroundStyleConfig(
                type = it.str(SURFACE, path, "type"), color = it.str(SURFACE, path, "color"),
                gradient = grad, image_url = it.str(SURFACE, path, "image_url"),
                image_fit = it.str(SURFACE, path, "image_fit"), overlay = it.str(SURFACE, path, "overlay"),
            )
        }
        val borderMap = map.objMap(SURFACE, path, "border")
        val border = borderMap?.let {
            ai.appdna.sdk.core.BorderStyleConfig(
                width = (it.num(SURFACE, path, "width"))?.toDouble(), color = it.str(SURFACE, path, "color"),
                style = it.str(SURFACE, path, "style"), radius = (it.num(SURFACE, path, "radius"))?.toDouble(),
                radius_top_left = (it.num(SURFACE, path, "radius_top_left"))?.toDouble(),
                radius_top_right = (it.num(SURFACE, path, "radius_top_right"))?.toDouble(),
                radius_bottom_left = (it.num(SURFACE, path, "radius_bottom_left"))?.toDouble(),
                radius_bottom_right = (it.num(SURFACE, path, "radius_bottom_right"))?.toDouble(),
            )
        }
        val shadowMap = map.objMap(SURFACE, path, "shadow")
        val shadow = shadowMap?.let {
            ai.appdna.sdk.core.ShadowStyleConfig(
                x = (it.num(SURFACE, path, "x"))?.toDouble(), y = (it.num(SURFACE, path, "y"))?.toDouble(),
                blur = (it.num(SURFACE, path, "blur"))?.toDouble(), spread = (it.num(SURFACE, path, "spread"))?.toDouble(),
                color = it.str(SURFACE, path, "color"),
            )
        }
        val paddingMap = map.objMap(SURFACE, path, "padding")
        val padding = paddingMap?.let {
            ai.appdna.sdk.core.SpacingConfig(
                top = (it.num(SURFACE, path, "top"))?.toDouble(), right = (it.num(SURFACE, path, "right"))?.toDouble(),
                bottom = (it.num(SURFACE, path, "bottom"))?.toDouble(), left = (it.num(SURFACE, path, "left"))?.toDouble(),
            )
        }
        val tsMap = map.objMap(SURFACE, path, "text_style")
        val textStyle = parseDataTextStyle(tsMap, "$path.text_style")
        @Suppress("UNCHECKED_CAST")
        val nested = map.objMap(SURFACE, path, "element_style")?.let { parseElementStyle(it) }
        return ai.appdna.sdk.core.ElementStyleConfig(
            background = bg, border = border, shadow = shadow, padding = padding,
            corner_radius = (map.num(SURFACE, path, "corner_radius"))?.toDouble(),
            opacity = (map.num(SURFACE, path, "opacity"))?.toDouble(),
            text_style = textStyle,
            // The console's own spelling for a per-element container style.
            element_style = nested,
        )
    }

    // Shared text-style decoder used by both
    // ElementStyleConfig.text_style and PaywallSectionData.title_style /
    // subtitle_style. Mirrors iOS TextStyleConfig.init(from:) at
    // PaywallConfig.swift:170-179.
    @Suppress("UNCHECKED_CAST")
    private fun parseDataTextStyle(raw: Any?, path: String): ai.appdna.sdk.core.TextStyleConfig? {
        val it = raw as? Map<String, Any> ?: return null
        return ai.appdna.sdk.core.TextStyleConfig(
            font_family = it.str(SURFACE, path, "font_family"),
            font_size = (it.num(SURFACE, path, "font_size"))?.toDouble(),
            font_weight = (it.num(SURFACE, path, "font_weight"))?.toInt(),
            color = it.str(SURFACE, path, "color"),
            alignment = it.str(SURFACE, path, "alignment"),
            line_height = (it.num(SURFACE, path, "line_height"))?.toDouble(),
            letter_spacing = (it.num(SURFACE, path, "letter_spacing"))?.toDouble(),
            opacity = (it.num(SURFACE, path, "opacity"))?.toDouble(),
            text_decoration = it.str(SURFACE, path, "text_decoration"),
        )
    }

    /**
     * Plans authored WITHOUT an `id` get `id = ""` (parsePlanFromMap fallback),
     * which COLLIDES across plans: `selectedPlanId == ""` then matches EVERY plan, so every
     * card renders as selected (filled check + selected bg) and the CTA can't tell them apart.
     * Assign a unique synthetic id by index when none is authored. The real purchase target is
     * carried by `product_id`, so a synthetic selection id is safe.
     */
    private fun PaywallPlan.withFallbackId(index: Int): PaywallPlan =
        if (id.isBlank()) copy(id = "plan_$index") else this

    @Suppress("UNCHECKED_CAST")
    /**
     * The same plan parser the renderer uses, reachable from the shared fixture.
     *
     * Same reasoning as `parseElementStyleForTest`: a fixture that re-implemented the decode would
     * assert its own arithmetic, and the point of the seam is that the value the test compares is
     * the value the screen gets.
     */
    internal fun parsePlanForTest(map: Map<String, Any>): PaywallPlan = parsePlanFromMap(map)

    private fun parsePlanFromMap(map: Map<String, Any>): PaywallPlan {
        // A mis-typed plan field is reported rather than absorbed. The product id is the
        // handle an author recognises; `id` is the fallback when a plan carries no product.
        val path = "plans[${map["product_id"] as? String ?: map["id"] as? String ?: "?"}]"
        // Parse structured trial object (legacy `trial_duration` string still supported)
        val trialMap = map.objMap(SURFACE, path, "trial")
        val trial = trialMap?.let {
            PaywallPlanTrial(
                duration_days = (it.num(SURFACE, path, "duration_days"))?.toInt(),
                label = it.str(SURFACE, path, "label"),
            )
        }
        return PaywallPlan(
            id = map.str(SURFACE, path, "id") ?: "",
            product_id = map.str(SURFACE, path, "product_id") ?: "",
            name = map.str(SURFACE, path, "name") ?: "",
            // The five fields iOS coerces (`PaywallPlan.looseString`). A paywall carrying
            // `"price": 9.99` drew `9.99` on iOS and NOTHING here, because `as? String` dropped it.
            price = map.looseStr(SURFACE, path, "price") ?: "",
            period = map.str(SURFACE, path, "period"),
            badge = map.str(SURFACE, path, "badge"),
            trial_duration = map.looseStr(SURFACE, path, "trial_duration"),
            is_default = map.bool(SURFACE, path, "is_default"),
            label = map.str(SURFACE, path, "label") ?: "",
            price_display = map.looseStr(SURFACE, path, "price_display") ?: "",
            // Absent means "ask the store", so only an explicit `false` opts out.
            use_store_price = map.bool(SURFACE, path, "use_store_price"),
            sort_order = (map.num(SURFACE, path, "sort_order"))?.toInt(),
            //
            trial = trial,
            description = map.str(SURFACE, path, "description"),
            // Plan features list immutable for Compose stability.
            features = (map.list(SURFACE, path, "features"))?.filterIsInstance<String>()?.toImmutableList(),
            savings_text = map.str(SURFACE, path, "savings_text"),
            cta_text = map.str(SURFACE, path, "cta_text"),
            icon = map.str(SURFACE, path, "icon"),
            image_url = map.str(SURFACE, path, "image_url"),
            // Already coerced before `looseStr` existed, but with a plain `toString()` — which gave
            // `"9.0"` where iOS gives `"9"`. Same reader now, so the two agree to the digit.
            original_price_display = map.looseStr(SURFACE, path, "original_price_display"),
            price_total_display = map.looseStr(SURFACE, path, "price_total_display"),
            description_badge = (map.objMap(SURFACE, path, "description_badge"))?.let { b ->
                PaywallDescriptionBadge(
                    enabled = b.bool(SURFACE, "$path.description_badge", "enabled"),
                    bg_color = b.str(SURFACE, "$path.description_badge", "bg_color"),
                    text_color = b.str(SURFACE, "$path.description_badge", "text_color"),
                    corner_radius = (b.num(SURFACE, "$path.description_badge", "corner_radius"))?.toFloat(),
                )
            },
            // Per-plan presentation. Sizes read loosely (`Number`, or a
            // numeric string) for the same reason the prices above do: the console writes them
            // through a slider, but an imported or AI-generated paywall can carry "13".
            price_color = map.str(SURFACE, path, "price_color"),
            label_color = map.str(SURFACE, path, "label_color"),
            label_font_size = looseFloat(map["label_font_size"]),
            label_font_weight = map.str(SURFACE, path, "label_font_weight"),
            price_font_weight = map.str(SURFACE, path, "price_font_weight"),
            subtitle_color = map.str(SURFACE, path, "subtitle_color"),
            subtitle_font_size = looseFloat(map["subtitle_font_size"]),
            subtitle_align = map.str(SURFACE, path, "subtitle_align"),
            display_mode = map.str(SURFACE, path, "display_mode"),
            text_only_font_size = looseFloat(map["text_only_font_size"]),
            text_only_color = map.str(SURFACE, path, "text_only_color"),
            // loose, as every scalar here: a malformed pack field costs the pack look, never the paywall.
            quantity = looseFloat(map["quantity"])?.toDouble(),
            unit_label = map.str(SURFACE, path, "unit_label"),
            per_unit_price_display = map.looseStr(SURFACE, path, "per_unit_price_display"),
            per_unit_format = map.str(SURFACE, path, "per_unit_format"),
        )
    }

    /**
     * A JSON number, or a numeric string rendered as one.
     *
     * Mirrors iOS `PaywallPlan.looseDouble`. A paywall document is not always written by the
     * console — experiment variant payloads, older documents and AI-generated ones can carry
     * `"13"` where a slider wrote `13`. Returning null on anything unparseable costs the author
     * that one override, never the plan.
     */
    private fun looseFloat(raw: Any?): Float? = when (raw) {
        is Number -> raw.toFloat()
        is String -> raw.toFloatOrNull()
        else -> null
    }
}

/**
 * What a screen reader says for a paywall image section: the authored alt text, trimmed, or null when it is
 * blank — the image is then decorative and skipped ([ai.appdna.sdk.core.AuthoredImageAccessibility]). ONE rule;
 * iOS `PaywallImageAccessibility` is the same, and
 * `packages/sdk-shared-fixtures/dto_parsing/paywall_image_alt.fixture.json` pins both.
 */
object PaywallImageAccessibility {
    fun label(data: PaywallSectionData?): String? = ai.appdna.sdk.core.AuthoredImageAccessibility.label(data?.alt)
}

/**
 * What a paywall's animation (`lottie`) and video (`video`, `video_background`) sections play, from the
 * section's data. One reading for the renderer and the shared fixture `paywall_media_section_playback` (iOS
 * `PaywallMediaSection`). A blank URL is no section: it draws nothing (the publisher also leaves such a section out).
 */
object PaywallMediaSection {
    fun lottieBlock(data: PaywallSectionData?): ai.appdna.sdk.core.LottieBlock? {
        val url = data?.lottie_url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return ai.appdna.sdk.core.LottieBlock(
            lottie_url = url,
            loop = data.lottie_loop ?: true,
            speed = data.lottie_speed ?: 1.0f,
            // The type-specific lottie_height over the generic height, then 180 as on iOS and in the docs (it was 200
            // here, so the same paywall drew a taller animation on Android).
            height = data.lottie_height ?: data.height ?: 180f,
        )
    }

    fun videoBlock(data: PaywallSectionData?): ai.appdna.sdk.core.VideoBlock? {
        val url = data?.video_url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val autoplay = data.video_autoplay ?: false
        return ai.appdna.sdk.core.VideoBlock(
            video_url = url,
            video_thumbnail_url = data.video_thumbnail_url ?: data.image_url,
            video_height = data.video_height ?: data.height ?: 200f,
            video_corner_radius = data.corner_radius,
            autoplay = autoplay,
            loop = data.video_loop ?: false,
            muted = true,
            // An autoplaying section is a moving picture, not a player: no controls, as on iOS.
            controls = !autoplay,
        )
    }
}


/**
 * an image section that BLEEDS: edge to edge, with no side inset and no corner radius, and optionally fading
 * into the page at its foot (`fade_bottom`) so the header after it can overlap the photo. Without `bleed` it is the
 * inset, rounded image it always was (`corner_radius`, default 12). iOS `PaywallImageBleed`; pinned by
 * `dto_parsing/paywall_rebuild_looks`.
 */
object PaywallImageBleed {
    data class Resolved(val outdent: Double, val cornerRadius: Double, val fade: Boolean)

    fun resolve(bleed: Boolean?, fadeBottom: Boolean?, cornerRadius: Double?, layoutPadding: Double): Resolved =
        if (bleed != true) Resolved(0.0, cornerRadius ?: 12.0, false)
        else Resolved(maxOf(0.0, layoutPadding), 0.0, fadeBottom == true)

    const val FADE_TAG = "paywall.image.fade"
}


/**
 * how far an image section reaches up past its slot: the page's top padding plus the status bar's height
 * (`layoutPadding + statusInset`) when `bleed_top` is true and the image is the first body section, so a hero runs to
 * the top edge with no band above it; else 0 (the image as it shipped). Negative insets count as 0. iOS
 * `PaywallImageTopBleed`, console `imageTopBleed`; fixture `dto_parsing/paywall_image_top_bleed`.
 */
object PaywallImageTopBleed {
    /** The image section's own box (both with and without `bleed_top`), for tests. */
    const val HERO_TAG = "paywall.image.box"

    fun resolve(bleedTop: Boolean?, isFirstBodySection: Boolean, layoutPadding: Double, statusInset: Double): Double =
        if (bleedTop != true || !isFirstBodySection) 0.0 else maxOf(0.0, layoutPadding) + maxOf(0.0, statusInset)

    /** Whether [first] (the first body section) is a hero that bleeds up under the status bar. */
    fun applies(first: PaywallSection?): Boolean = first?.type == "image" && first.data?.image_look?.bleed_top == true
}

/**
 * the device an `image_frame: "phone"` image section is drawn in, for a column [columnWidth] wide: null for no
 * frame (absent, or any other value: the image as it shipped). `image_frame_width` is the device's width as % of the
 * column (40–100, default 80); the bezel, corner radii and top pill are whole dp from that width; `image_frame_color` is
 * the bezel (default #111111). iOS `PaywallPhoneFrame`, console `resolvePhoneFrame`; fixture
 * `dto_parsing/paywall_image_phone_frame`.
 */
object PaywallPhoneFrame {
    data class Resolved(
        val width: Double, val bezel: Double, val outerRadius: Double, val screenRadius: Double,
        val pillWidth: Double, val pillHeight: Double, val color: String,
    )

    const val DEFAULT_WIDTH = 80.0
    const val DEFAULT_COLOR = "#111111"
    const val DEVICE_TAG = "paywall.image.phone_device"
    const val PILL_TAG = "paywall.image.phone_pill"

    fun isPhone(frame: String?): Boolean = frame?.trim()?.lowercase() == "phone"

    fun resolve(frame: String?, widthPercent: Double?, color: String?, columnWidth: Double): Resolved? {
        if (!isPhone(frame)) return null
        val pct = (widthPercent ?: DEFAULT_WIDTH).coerceIn(40.0, 100.0)
        val width = Math.round(maxOf(0.0, columnWidth) * pct / 100).toDouble()
        val bezel = maxOf(4.0, Math.round(width * 0.035).toDouble())
        val outer = Math.round(width * 0.15).toDouble()
        return Resolved(
            width = width, bezel = bezel, outerRadius = outer, screenRadius = maxOf(0.0, outer - bezel),
            pillWidth = Math.round(width * 0.3).toDouble(), pillHeight = maxOf(8.0, Math.round(width * 0.03).toDouble()),
            color = color?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_COLOR,
        )
    }
}

/**
 * a header's tier badge: null without `badge_text` (blank or absent: the header as it shipped). Drawn heavy in
 * `badge_text_color` (default white) at `badge_font_size` (8–32, default 14), italic with `badge_italic`, on a pill
 * filled like a plan badge ([PaywallBadgeFill]: `badge_gradient`, else `badge_bg_color`, else #6366F1). `badge_position`
 * (trimmed, any case, `-` = `_`) is `top_left` / `top_center` (default) / `top_right` above the title or `inline` after
 * it; `badge_gap` (0–120, default 8) between it and the title. iOS `PaywallHeaderBadge`, console `resolveHeaderBadge`;
 * fixture `dto_parsing/paywall_header_badge`.
 */
internal object PaywallHeaderBadge {
    data class Resolved(
        val text: String, val position: String, val fontSize: Double, val italic: Boolean, val textColor: String,
        val fill: PaywallBadgeFill.Resolved, val gap: Double, val padV: Double, val padH: Double,
    )

    const val TAG = "paywall.header.badge"
    private val POSITIONS = setOf("top_left", "top_center", "top_right", "inline")

    fun resolve(d: PaywallSectionData?): Resolved? {
        val text = d?.header_badge?.badge_text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val p = (d.badge_position ?: "").trim().lowercase().replace('-', '_')
        val size = (d.badge_font_size?.toDouble() ?: 14.0).coerceIn(8.0, 32.0)
        return Resolved(
            text = text,
            position = if (p in POSITIONS) p else "top_center",
            fontSize = size,
            italic = d.header_badge.badge_italic == true,
            textColor = d.badge_text_color?.trim()?.takeIf { it.isNotEmpty() } ?: "#FFFFFF",
            fill = PaywallBadgeFill.resolve(d.badge_bg_color, d.badge_gradient, null),
            gap = (d.header_badge.badge_gap ?: 8.0).coerceIn(0.0, 120.0),
            padV = Math.round(size * 0.35).toDouble(),
            padH = Math.round(size * 0.75).toDouble(),
        )
    }
}

/** A paywall spacer's height: `spacer_height`, else `height` (what the console editor writes), else 24 dp. Mirrors iOS
 *  `PaywallSpacerHeight`; shared fixture `paywall_section_key_fallbacks`. */
object PaywallSpacerHeight {
    fun resolve(data: PaywallSectionData?): Float = data?.spacer_height ?: data?.height ?: 24f
}

/** A testimonial's quote / author text style: `style.elements.<key>` (the Style tab) first, else the content tab's
 *  `config.quote_style` / `author_style`. Mirrors iOS `PaywallTestimonialStyle`. */
object PaywallTestimonialStyle {
    fun quote(elementStyle: ai.appdna.sdk.core.TextStyleConfig?, data: PaywallSectionData?) = elementStyle ?: data?.quote_style
    fun author(elementStyle: ai.appdna.sdk.core.TextStyleConfig?, data: PaywallSectionData?) = elementStyle ?: data?.author_style
}

/**
 * A paywall image section's `image_fit`, as the console previews it (`objectFit`): `contain` draws the whole picture
 * inside the box, `fill` stretches it to the box, `none` draws it at its own size, centred, and `cover` (and anything
 * else, or unset) fills the box and crops, as the section always drew. A short strip authored `contain` (a row of rating
 * stars 28 high) was cropped to the full width, so each star was drawn ~3x too large.
 */
/**
 * An `image` section with an aspect ratio (`16:9`, `4:3`, `1:1`; `auto` or unset is not one): the ratio wins and the
 * section's height (240 when unset) is a MAXIMUM. The box is `min(column, height x ratio)` wide and `width / ratio` high,
 * centred. A `bleed` image, a `bleed_top` hero and a phone frame keep their own band or frame. It was ignored: phones drew
 * the full-width band at the height whatever ratio was authored. Shared contract
 * `render-contract/paywall_image_box.contract.json`.
 */
object PaywallImageRatioBox {
    fun ratio(raw: String?): Float? = when (raw?.trim()) {
        "16:9" -> 16f / 9f
        "4:3" -> 4f / 3f
        "1:1" -> 1f
        else -> null
    }

    /** Whether the section draws the ratio box: a known ratio, not bled, not a top hero (the phone frame is its own branch). */
    fun applies(look: PaywallImageLook?, heroTop: Boolean): Boolean = ratio(look?.aspect_ratio) != null && look?.bleed != true && !heroTop

    /** (width, height, x) in a column [columnWidth] wide, or null when there is no known ratio. */
    fun resolve(columnWidth: Float, height: Float?, raw: String?): Triple<Float, Float, Float>? {
        val r = ratio(raw) ?: return null
        val w = minOf(columnWidth, (height ?: 240f) * r)
        return Triple(w, w / r, (columnWidth - w) / 2f)
    }

    /** Sizes the rest of the chain to the box and centres it in the column, which the section keeps. */
    fun modifier(height: Float?, raw: String?): androidx.compose.ui.Modifier = androidx.compose.ui.Modifier.layout { measurable, constraints ->
        val box = if (constraints.hasBoundedWidth) resolve(constraints.maxWidth.toDp().value, height, raw) else null
        if (box == null) {
            val p = measurable.measure(constraints)
            layout(p.width, p.height) { p.place(0, 0) }
        } else {
            val w = box.first.dp.roundToPx().coerceAtMost(constraints.maxWidth)
            val h = box.second.dp.roundToPx().coerceAtMost(constraints.maxHeight)
            val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
            layout(constraints.maxWidth, h.coerceAtLeast(constraints.minHeight)) { p.place((constraints.maxWidth - w) / 2, 0) }
        }
    }
}

object PaywallImageFit {
    /** The token a section draws with: `cover`, `contain`, `fill` or `none`; unset, unknown or not a string is `cover`. */
    fun resolve(raw: Any?): String = when (val t = (raw as? String)?.trim()?.lowercase()) {
        "contain", "fill", "none" -> t
        else -> "cover"
    }

    /** Whether the section's box hugs the picture's own height (up to the authored height): `contain` and `none`. */
    fun hugsPicture(fit: Any?): Boolean = resolve(fit) == "contain" || resolve(fit) == "none"

    fun scale(fit: Any?): androidx.compose.ui.layout.ContentScale = when (resolve(fit)) {
        "contain" -> androidx.compose.ui.layout.ContentScale.Fit
        "fill" -> androidx.compose.ui.layout.ContentScale.FillBounds
        "none" -> androidx.compose.ui.layout.ContentScale.None
        else -> androidx.compose.ui.layout.ContentScale.Crop
    }
}

/**
 * A `carousel_cards` plan carousel, as the console previews it: each card is 80% of the column wide (at least 200, never
 * wider than the column), so the next card peeks at the edge; a `name_row` card snaps to the leading edge, a stacked card
 * to the middle. Android drew one full-width card per page, which showed nothing of the next plan.
 *
 * EVERY page rests at its snap position, the last one too, as iOS draws it: the pager's [contentPadding] leaves room
 * after the last card (the column less one card), so a `name_row` row's last card rests at the leading edge with the
 * trailing part of the row empty. With no room there, the pager could not bring the last page to its snap position and a
 * drag on a phone stopped with that card hanging off the trailing edge, its price cut mid-word.
 */
object PaywallCarouselLook {
    const val TAG = "appdna_paywall_carousel_pager"
    const val DOTS_TAG = "appdna_paywall_carousel_dots"
    data class Resolved(val pageWidth: Float, val snap: String, val dots: Boolean = false)
    /** Page dots draw under the cards only when the author turns `show_page_dots` on (owner decision), as the console. */
    fun resolve(columnWidth: Float, layout: String?, showPageDots: Boolean? = null): Resolved {
        val w = maxOf(200f, columnWidth * 0.8f).coerceAtMost(columnWidth)
        return Resolved(w, if (layout?.trim()?.lowercase()?.replace("-", "_") == "name_row") "start" else "center", showPageDots == true)
    }

    /**
     * The pager's (leading, trailing) content padding: a stacked row centres every card (half the spare width on each
     * side); a `name_row` row starts at the leading edge and keeps the column less one card after the last card, so the
     * last page can reach the leading edge like every other page.
     */
    fun contentPadding(columnWidth: Float, look: Resolved): Pair<Float, Float> {
        val spare = (columnWidth - look.pageWidth).coerceAtLeast(0f)
        return if (look.snap == "center") (spare / 2f) to (spare / 2f) else 0f to spare
    }

    /**
     * Where page [page]'s card rests, from the column's leading edge, once a row of [count] cards [gap] apart is paged to
     * it: the pager scrolls to put the page at its snap position, never past the end of its content (the leading padding,
     * the cards and gaps, the trailing padding). The same [contentPadding] the pager draws with, so this is where the
     * real pager settles.
     */
    fun restLeading(columnWidth: Float, look: Resolved, gap: Float, count: Int, page: Int): Float {
        val (lead, trail) = contentPadding(columnWidth, look)
        val pitch = look.pageWidth + gap
        val content = lead + count * look.pageWidth + (count - 1).coerceAtLeast(0) * gap + trail
        val maxScroll = (content - columnWidth).coerceAtLeast(0f)
        val scroll = (page * pitch).coerceIn(0f, maxScroll)
        return lead + page * pitch - scroll
    }
}
