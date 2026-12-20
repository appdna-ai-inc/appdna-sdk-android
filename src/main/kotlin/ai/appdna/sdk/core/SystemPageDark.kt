package ai.appdna.sdk.core

import ai.appdna.sdk.messages.MessageDarkBlocks
import ai.appdna.sdk.messages.MessageDarkDefault

/**
 * A paywall or onboarding page drawn on the SYSTEM page (no page background authored) on a dark device.
 *
 * The device draws the system's dark page, but every colour the author painted for a light page is kept: a navy title on
 * near-black, a black button whose label floats. This adds a `dark` entry beside an authored colour ONLY where that colour
 * fails against the system page it is drawn on (the in-app message rule):
 *
 *     text    below 4.5:1   → lifted, its hue kept ([MessageDarkBlocks.darkText])
 *     button  within 1.5:1  → the dark ink, and its label re-derived (3:1 on the new fill); an UNSET label is
 *                             written too (`text_color` = the readable ink), as every renderer's default label is
 *                             white. An `outline` / `text` button's label sits on the page and is judged as text.
 *     stroke  within 1.5:1  → the dark stroke
 *
 * A colour drawn on its OWN fill (a card, a tile, a field, a painted section, a badge) is kept. An existing `dark` value
 * always wins (only absent keys are added). The light document is never changed, so the light appearance is unchanged;
 * the result feeds the dark-variant merge (`PaywallDarkVariant`, `OnboardingDarkVariant`).
 *
 * The same walk is `system-page-dark.ts` in the console and `SystemPageDark.swift` on iOS; shared fixture
 * `dto_parsing/design_system_dark_painted_pages`.
 */
internal object SystemPageDark {
    /** The text rule's reference: the lighter of the platforms' system dark pages, so what reads on it reads on both. */
    const val REF = "#1C1C1E"
    /** The button rule's page: the darker one. */
    const val PAGE = "#000000"

    private val FILL_KEYS = listOf("bg_color", "background_color", "card_bg_color", "unselected_bg_color", "input_bg_color", "pinned_panel_color")
    private val HEX = Regex("^#?([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

    fun hexOf(v: Any?): String? {
        if (v !is String || !HEX.matches(v.trim())) return null
        val c = SurfaceChrome.parseHex(v) ?: return null
        return String.format(java.util.Locale.ROOT, "#%02X%02X%02X", c[0], c[1], c[2])
    }

    private fun m(k: String, p: String) = Regex(p).containsMatchIn(k)

    /** What an authored colour key paints: text / button / stroke / fill (defines its own surface) / skip (decorative). */
    fun kind(key: String, inButton: Boolean): String {
        val k = key.lowercase()
        if (m(k, "shadow|glow|fade|scrim|overlay|gradient|tint")) return "skip"
        if (m(k, "^(cta|button)(_bg)?_colou?r$|^cta_bg_colou?r$|^button_bg_colou?r$")) return "button"
        if (inButton && m(k, "^(bg|background)_colou?r$")) return "button"
        if (m(k, "border|stroke|outline|divider|track|ring|(^|_)line(_|$)")) return "stroke"
        if (m(k, "(^|_)(bg|background|fill|surface|panel)(_|$)")) return "fill"
        return "text"
    }

    private fun ownFill(o: Map<*, *>, inButton: Boolean): Boolean {
        if (inButton) return false
        if (FILL_KEYS.any { hexOf(o[it]) != null }) return true
        if (hexOf((o["block_style"] as? Map<*, *>)?.get("background_color")) != null) return true // an onboarding block's own fill
        val bg = o["background"] as? Map<*, *>
        if (bg != null) {
            val t = bg["type"] as? String
            if (t == "image" || t == "gradient" || hexOf(bg["color"]) != null || hexOf(bg["value"]) != null) return true
        }
        val container = (o["style"] as? Map<*, *>)?.get("container") as? Map<*, *>
        return container?.get("background") != null
    }

    private fun pairedFill(o: Map<*, *>, key: String): String? {
        val k = key.lowercase()
        val r = Regex("_?(text|label|placeholder|title)_colou?r$").find(k) ?: return null
        val prefix = k.substring(0, r.range.first)
        if (prefix.isEmpty()) return null
        return listOf("${prefix}_bg_color", "${prefix}_background_color", "${prefix}_color").firstOrNull { it != key && hexOf(o[it]) != null }
    }

    /** The prefix a button fill key shares with its label (`cta_bg_color` → `cta`; `bg_color` → none). */
    private fun buttonPrefix(fill: String): String =
        fill.lowercase().replace(Regex("(_bg|_background)?_colou?r$"), "").replace(Regex("^(bg|background)$"), "")

    /** The label key the renderers read beside a button fill: `text_color` beside `bg_color`, `cta_text_color` beside `cta_bg_color`. */
    fun buttonLabelKey(fill: String): String = buttonPrefix(fill).let { if (it.isEmpty()) "text_color" else "${it}_text_color" }

    /** Any authored label key for that fill (`text_color` / `label_color`, with the fill's prefix). */
    private fun labelPattern(fill: String): Regex =
        buttonPrefix(fill).let { Regex(if (it.isEmpty()) "^(text|label)_colou?r$" else "^${it}_(text|label)_colou?r$") }

    fun walk(v: Any?, inButton0: Boolean): Any? {
        if (v is List<*>) return v.map { walk(it, inButton0) }
        val o = v as? Map<*, *> ?: return v
        val inButton = inButton0 || o["type"] == "button"
        if (ownFill(o, inButton)) return o
        val own = (o["dark"] as? Map<*, *>) ?: emptyMap<Any?, Any?>()
        val add = linkedMapOf<String, String>()
        val sortedKeys = o.keys.mapNotNull { it as? String }.sorted()
        val keys = sortedKeys.filter { it != "dark" && hexOf(o[it]) != null && own[it] == null }
        for (k in keys) if (kind(k, inButton) == "button" && MessageDarkDefault.contrast(hexOf(o[k])!!, PAGE) < 1.5) add[k] = MessageDarkDefault.DARK_INK
        fun current(k: String): String? = hexOf(own[k]) ?: add[k]?.let { hexOf(it) } ?: hexOf(o[k])
        val buttonFillKey = sortedKeys.firstOrNull { kind(it, inButton) == "button" && current(it) != null }
        val buttonFill = buttonFillKey?.let { current(it) }
        // An `outline` or `text` button draws no fill: its "fill" colour is its outline and default label, both on the
        // page, so its label is judged on the page like any text, never on the fill.
        val labelsOnPage = inButton && (o["variant"] == "outline" || o["variant"] == "text")
        for (k in keys) {
            val hex = hexOf(o[k])!!
            when (kind(k, inButton)) {
                "text" -> {
                    val pair = if (labelsOnPage) null else pairedFill(o, k)
                    if (pair != null) {
                        // Re-derived only when THIS walk moved that fill; an author's own fill keeps the author's label.
                        if (kind(pair, inButton) == "button" && add.containsKey(pair)) {
                            val fill = current(pair)
                            if (fill != null && MessageDarkDefault.contrast(hex, fill) < 3) add[k] = MessageDarkDefault.readableInk(fill)
                        }
                    } else if (!labelsOnPage && buttonFill != null && m(k.lowercase(), "^(cta_|button_)?(text|label)_colou?r$")) {
                        if (buttonFillKey != null && add.containsKey(buttonFillKey) && MessageDarkDefault.contrast(hex, buttonFill) < 3) add[k] = MessageDarkDefault.readableInk(buttonFill)
                    } else if (MessageDarkDefault.contrast(hex, REF) < 4.5) {
                        add[k] = MessageDarkBlocks.darkText(hex, REF)
                    }
                }
                "stroke" -> if (MessageDarkDefault.contrast(hex, PAGE) < 1.5) add[k] = MessageDarkBlocks.STROKE
            }
        }
        // A fill this walk moved whose label is NOT authored: the renderer would draw its default label (white) on the
        // new light ink, where it cannot be read. Write the label it will draw: the readable ink on the new fill.
        if (!labelsOnPage) {
            for (f in add.keys.filter { kind(it, inButton) == "button" }.sorted()) {
                val label = buttonLabelKey(f)
                val re = labelPattern(f)
                val authored = o.keys.any { it is String && re.containsMatchIn(it.lowercase()) && hexOf(o[it]) != null } ||
                    own.keys.any { it is String && re.containsMatchIn(it.lowercase()) && own[it] != null }
                if (!authored && !add.containsKey(label)) add[label] = MessageDarkDefault.readableInk(hexOf(add[f])!!)
            }
        }
        val out = linkedMapOf<String, Any?>()
        for ((k0, x) in o) {
            val k = k0 as? String ?: continue
            if (k == "dark") continue
            out[k] = if (x is Map<*, *> || x is List<*>) walk(x, inButton || k == "cta" || (k == "style" && inButton)) else x
        }
        val dark = linkedMapOf<String, Any?>()
        dark.putAll(add)
        for ((k, x) in own) if (k is String) dark[k] = x
        if (dark.isNotEmpty()) out["dark"] = dark
        return out
    }

    fun paywallOnSystemPage(doc: Map<String, Any?>): Boolean {
        val layout = doc["layout"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
        return layout["background"] == null && (layout["dark"] as? Map<*, *>)?.get("background") == null
    }

    /** The paywall document with `dark` entries added where its authored colours fail on the system dark page. */
    @Suppress("UNCHECKED_CAST")
    fun paywall(doc: Map<String, Any>): Map<String, Any> {
        if (!paywallOnSystemPage(doc)) return doc
        val out = doc.toMutableMap()
        doc["cta"]?.let { out["cta"] = walk(it, true)!! }
        doc["dismiss"]?.let { out["dismiss"] = walk(it, false)!! }
        val layout = doc["layout"] as? Map<String, Any?>
        val sections = layout?.get("sections") as? List<*>
        if (layout != null && sections != null) {
            out["layout"] = layout.toMutableMap().also { l -> l["sections"] = sections.map { s -> walk(s, (s as? Map<*, *>)?.get("type") == "cta") } }
        }
        // A plan's own text colour is drawn on BOTH tiles: lifted for the dark (unselected) tile, it would sit light on a
        // light selected tile, which then takes the readable ink on its own fill unless the author set one. Plans live
        // at the root and/or in the plans section's `config.plans`.
        fun hasDark(p: Any?): Boolean = (((p as? Map<*, *>)?.get("dark") as? Map<*, *>) ?: emptyMap<Any?, Any?>()).isNotEmpty()
        var rootLifted = false
        (doc["plans"] as? List<*>)?.let { plans ->
            val walked = plans.map { walk(it, false) }
            out["plans"] = walked as Any
            rootLifted = walked.any { hasDark(it) }
        }
        val l = out["layout"] as? Map<String, Any?>
        val secs = l?.get("sections") as? List<*>
        if (l != null && secs != null) {
            out["layout"] = l.toMutableMap().also { ml ->
                ml["sections"] = secs.map { s ->
                    val sec = s as? Map<String, Any?> ?: return@map s
                    val cfg = sec["config"] as? Map<String, Any?> ?: return@map s
                    if (sec["type"] != "plans") return@map s
                    val lifted = rootLifted || ((cfg["plans"] as? List<*>)?.any { hasDark(it) } ?: false)
                    val fill = hexOf(cfg["selected_bg_color"])
                    val own = cfg["dark"] as? Map<String, Any?> ?: emptyMap()
                    if (!lifted || fill == null || cfg["selected_text_color"] != null || own["selected_text_color"] != null ||
                        MessageDarkDefault.readableInk(fill) != MessageDarkDefault.LIGHT_INK) return@map s
                    sec.toMutableMap().also { ms ->
                        ms["config"] = cfg.toMutableMap().also { mc -> mc["dark"] = own.toMutableMap().also { d -> d["selected_text_color"] = MessageDarkDefault.readableInk(fill) } }
                    }
                }
            }
        }
        return out as Map<String, Any>
    }

    fun stepOnSystemPage(step: Map<*, *>, settings: Map<*, *>?): Boolean {
        val layout = step["layout"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
        val own = layout["background"] ?: step["background"]
        val flow = settings?.get("background")
        val darkPage = (layout["dark"] as? Map<*, *>)?.get("background") ?: (settings?.get("dark") as? Map<*, *>)?.get("background")
        return own == null && flow == null && darkPage == null
    }

    /** The onboarding flow document with `dark` entries added on every step drawn on the system dark page. */
    @Suppress("UNCHECKED_CAST")
    fun flow(doc: Map<String, Any>): Map<String, Any> {
        val steps = doc["steps"] as? List<*> ?: return doc
        val settings = doc["settings"] as? Map<*, *>
        val out = doc.toMutableMap()
        out["steps"] = steps.map { raw ->
            val step = raw as? Map<String, Any?> ?: return@map raw
            if (!stepOnSystemPage(step, settings)) return@map raw
            val next = step.toMutableMap()
            (step["content_blocks"] as? List<*>)?.let { next["content_blocks"] = walk(it, false) }
            val layout = step["layout"] as? Map<String, Any?>
            val blocks = layout?.get("content_blocks") as? List<*>
            if (layout != null && blocks != null) next["layout"] = layout.toMutableMap().also { it["content_blocks"] = walk(blocks, false) }
            next
        }
        return out as Map<String, Any>
    }
}
