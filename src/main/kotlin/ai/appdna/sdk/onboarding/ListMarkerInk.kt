package ai.appdna.sdk.onboarding

/**
 * The colour a list's marker is drawn in, the same on iOS and in the console preview (shared fixture
 * `dto_parsing/list_marker_ink`). A marker takes the ink of the item it numbers: the list's authored text colour,
 * else the unstyled ink read off what is behind the list (`color == null`). A number is text, so it is drawn at full
 * strength: at 0.6 even a near-black ink fell below WCAG AA (4.5:1) on a pale card. A bullet dot is decoration and
 * keeps 0.5. A check mark is its own `check_color` (else green).
 */
internal object ListMarkerInk {
    data class Resolved(val color: String?, val alpha: Double)

    fun resolve(style: String?, textColor: String?, checkColor: String?): Resolved {
        val authored = textColor?.takeIf { it.isNotEmpty() }
        return when (style ?: "bullet") {
            "numbered" -> Resolved(authored, 1.0)
            "check" -> Resolved(checkColor?.takeIf { it.isNotEmpty() } ?: "#22C55E", 1.0)
            else -> Resolved(authored, 0.5)
        }
    }
}
