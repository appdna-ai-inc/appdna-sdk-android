package ai.appdna.sdk.paywalls

/**
 * The paywall document's `render_revision`: which drawing rules the paywall was published under.
 *
 * The console stamps the current revision on every publish. A paywall published before the stamp existed carries
 * none (read as 0) and draws exactly as it always has, so a newer SDK never changes a paywall that is already live;
 * re-publishing it opts it in. Each rule is applied to the document before it is parsed, so every site that draws
 * the parsed value follows it and nothing else needs to know about revisions.
 *
 * Revisions:
 * - 1: a section's container (`style.container`) and each of its element styles (`style.elements.<key>`, flattened
 *   or under `element_style`) that names no `corner_radius` takes its `border.radius`, as the console preview draws
 *   it. Below 1 such a container is clipped square, as before.
 *
 * iOS `PaywallRenderRevision`; shared fixture `paywall_container_border_radius`.
 */
internal object PaywallRenderRevision {
    /** The first revision whose containers take `border.radius`. */
    const val CONTAINER_BORDER_RADIUS = 1

    /** The document's revision: a whole, positive number, else 0 (absent, a string, a bool, a fraction). */
    fun of(doc: Map<String, Any?>): Int {
        val n = doc["render_revision"] as? Number ?: return 0
        val d = n.toDouble()
        return if (d >= 1 && d == Math.rint(d) && d < 1_000_000) d.toInt() else 0
    }

    /** `doc` with every rule its revision reaches applied; `doc` itself when it reaches none. */
    @Suppress("UNCHECKED_CAST")
    fun applied(doc: Map<String, Any>): Map<String, Any> {
        if (of(doc) < CONTAINER_BORDER_RADIUS) return doc
        val out = doc.toMutableMap()
        (out["sections"] as? List<*>)?.let { list -> out["sections"] = list.map { s -> (s as? Map<String, Any>)?.let(::section) ?: s } }
        (out["layout"] as? Map<String, Any>)?.let { layout ->
            (layout["sections"] as? List<*>)?.let { list ->
                out["layout"] = layout.toMutableMap().also { l -> l["sections"] = list.map { s -> (s as? Map<String, Any>)?.let(::section) ?: s } }
            }
        }
        return out
    }

    @Suppress("UNCHECKED_CAST")
    private fun section(s: Map<String, Any>): Map<String, Any> {
        val style = s["style"] as? Map<String, Any> ?: return s
        val newStyle = style.toMutableMap()
        (style["container"] as? Map<String, Any>)?.let { newStyle["container"] = promoted(it) }
        (style["elements"] as? Map<String, Any>)?.let { els ->
            newStyle["elements"] = els.mapValues { (_, v) -> (v as? Map<String, Any>)?.let(::promoted) ?: v }
        }
        return s.toMutableMap().also { it["style"] = newStyle }
    }

    /** The container with `corner_radius` filled from `border.radius` when it names none; its nested `element_style` likewise. */
    @Suppress("UNCHECKED_CAST")
    private fun promoted(m: Map<String, Any>): Map<String, Any> {
        val out = m.toMutableMap()
        if (m["corner_radius"] == null) {
            val r = (m["border"] as? Map<String, Any>)?.get("radius") as? Number
            if (r != null) out["corner_radius"] = r
        }
        (m["element_style"] as? Map<String, Any>)?.let { out["element_style"] = promoted(it) }
        return out
    }
}
