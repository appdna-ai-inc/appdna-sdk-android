package ai.appdna.sdk.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * Award laurels, big-number stats and a press-logo row.
 *
 * One shape on every surface: the `social_proof` content block (onboarding, and a message's content blocks) carries
 * `field_config.sub_type` + `field_config.proof_items`, and a paywall `social_proof` section the same keys in its
 * config. Each item is `{ title, subtitle, image_url }`. Pinned on every platform by the shared fixture
 * `dto_parsing/social_proof_variants` (iOS `SocialProofVariants`, console `social-proof-variants.ts`).
 */
object SocialProofVariants {
    val VARIANTS = listOf("award", "stats", "logos", "avatars")

    data class Item(val title: String?, val subtitle: String?, val imageUrl: String?)
    data class Resolved(val variant: String, val items: List<Item>)

    fun maxItems(variant: String): Int = if (variant == "logos" || variant == "avatars") 5 else 3

    /** avatars: the photo diameter, `field_config.avatar_size` clamped 24..96, default 44 (console `avatarSize`). */
    fun avatarSize(v: Any?): Float {
        val n = (v as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 44.0
        return n.coerceIn(24.0, 96.0).toFloat()
    }

    /**
     * award: a laurel branch's height, `laurel_size` (a block's `field_config`, a paywall section's config) clamped 24..96,
     * default 44; its width keeps the branch's 18 x 44 box (#2795, console `laurelSize`).
     */
    fun laurelSize(v: Any?): Float {
        val n = (v as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 44.0
        return n.coerceIn(24.0, 96.0).toFloat()
    }

    /** The laurel branch's width for a height (the 18 x 44 box). */
    fun laurelWidth(height: Float): Float = height * 18f / 44f

    /** avatars: how far each photo overlaps the previous one (console `avatarOverlap`). */
    fun avatarOverlap(size: Float): Float = Math.round(size * 12f / 44f).toFloat()

    private fun text(v: Any?): String? = (v as? String)?.trim()?.takeIf { it.isNotEmpty() }

    private fun imageUrl(v: Any?): String? = text(v)?.takeIf {
        val l = it.lowercase()
        l.startsWith("http://") || l.startsWith("https://")
    }

    /**
     * The variant and the items to draw, or null when [subType] is not award / stats / logos / avatars. Object entries
     * only; strings trimmed, blank = absent; an image URL must be http(s); award and stats keep an item with a title,
     * logos one with an image or a title, avatars one with an image; the first [maxItems] kept items are drawn.
     */
    fun resolve(subType: Any?, proofItems: Any?): Resolved? {
        val v = subType as? String ?: return null
        if (v !in VARIANTS) return null
        val raw = proofItems as? List<*> ?: emptyList<Any?>()
        val items = mutableListOf<Item>()
        for (entry in raw) {
            val e = entry as? Map<*, *> ?: continue
            val item = Item(text(e["title"]), text(e["subtitle"]), imageUrl(e["image_url"]))
            val keep = when (v) {
                "logos" -> item.imageUrl != null || item.title != null
                "avatars" -> item.imageUrl != null
                else -> item.title != null
            }
            if (keep) items.add(item)
            if (items.size >= maxItems(v)) break
        }
        return Resolved(v, items)
    }

    data class Leaf(val cx: Double, val cy: Double, val rx: Double, val ry: Double, val rotate: Double)

    private fun stemAt(t: Double): Pair<Double, Double> = Pair(13 - 9 * Math.sin(Math.PI * t * 0.9), 42 - 38 * t)

    /** The stem of a laurel branch in an 18 × 44 box, 12 points bottom to top (console `laurelStem`). */
    fun laurelStem(mirrored: Boolean): List<Pair<Double, Double>> = (0 until 12).map { i ->
        val (x, y) = stemAt(i / 11.0)
        Pair(if (mirrored) 18 - x else x, y)
    }

    /** Seven outer and five inner leaves along the stem, each 40° off it (console `laurelLeaves`, iOS `LaurelBranch`). */
    fun laurelLeaves(mirrored: Boolean): List<Leaf> {
        val out = mutableListOf<Leaf>()
        for (i in 0 until 7) {
            val t = (i + 0.5) / 7
            val (x, y) = stemAt(t)
            val dx = -9 * 0.9 * Math.PI * Math.cos(Math.PI * t * 0.9)
            val dy = -38.0
            val len = Math.hypot(dx, dy)
            val nx = dy / len
            val ny = -dx / len
            val phi = Math.toDegrees(Math.atan2(dx, -dy))
            out.add(Leaf(x + 2.6 * nx, y + 2.6 * ny, 1.8, 4.6, phi - 40))
            if (i in 1..5) out.add(Leaf(x - 2.2 * nx, y - 2.2 * ny, 1.5, 3.8, phi + 40))
        }
        return if (mirrored) out.map { it.copy(cx = 18 - it.cx, rotate = -it.rotate) } else out
    }
}

/** One laurel branch: a curved stem with seven outer and five inner leaves. */
@Composable
internal fun LaurelBranch(mirrored: Boolean, color: Color, modifier: Modifier = Modifier, height: Float = 44f) {
    Canvas(modifier.size(SocialProofVariants.laurelWidth(height).dp, height.dp)) {
        val sx = size.width / 18f
        val sy = size.height / 44f
        val stem = SocialProofVariants.laurelStem(mirrored)
        for (k in 1 until stem.size) {
            drawLine(color, Offset((stem[k - 1].first * sx).toFloat(), (stem[k - 1].second * sy).toFloat()),
                Offset((stem[k].first * sx).toFloat(), (stem[k].second * sy).toFloat()), strokeWidth = sx, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        for (l in SocialProofVariants.laurelLeaves(mirrored)) {
            val c = Offset((l.cx * sx).toFloat(), (l.cy * sy).toFloat())
            rotate(l.rotate.toFloat(), pivot = c) {
                drawOval(
                    color,
                    topLeft = Offset(c.x - (l.rx * sx).toFloat(), c.y - (l.ry * sy).toFloat()),
                    size = Size((l.rx * 2 * sx).toFloat(), (l.ry * 2 * sy).toFloat()),
                )
            }
        }
    }
}

/**
 * The row a `social_proof` block or section draws for award / stats / logos. [ink] is the surface's unstyled text
 * colour (Unspecified = the theme's content colour); [accentHex] colours the laurels / numbers / logos, [textHex] the
 * words. Unset: both follow the ink.
 */
@Composable
fun SocialProofVariantRow(
    resolved: SocialProofVariants.Resolved,
    caption: String?,
    ink: Color,
    accentHex: String?,
    textHex: String?,
    modifier: Modifier = Modifier,
    /** avatars: `field_config.avatar_size` (a block; a paywall passes null = 44). */
    avatarSizeValue: Any? = null,
    /** avatars: `field_config.ring_color`, else [surfaceHex] (a paywall's page), else white under dark ink / black under light. */
    ringHex: String? = null,
    surfaceHex: String? = null,
    /** award: `laurel_size` ([SocialProofVariants.laurelSize]); null = 44. */
    laurelSizeValue: Any? = null,
) {
    if (resolved.items.isEmpty()) return
    val base = ink.takeOrElse { LocalContentColor.current }
    val fg = textHex?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: base
    val strong = accentHex?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: fg
    Column(
        modifier = modifier.fillMaxWidth().testTag("social_proof.${resolved.variant}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (resolved.variant != "avatars") caption?.trim()?.takeIf { it.isNotEmpty() }?.let {
            Text(it.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp,
                color = fg.copy(alpha = 0.6f), textAlign = TextAlign.Center)
        }
        when (resolved.variant) {
            "award" -> Row(horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                resolved.items.forEach { item ->
                    val label = listOfNotNull(item.title, item.subtitle).joinToString(", ")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.testTag("social_proof.award_item").clearAndSetSemantics { contentDescription = label },
                    ) {
                        LaurelBranch(false, strong, height = SocialProofVariants.laurelSize(laurelSizeValue))
                        // Up to 140 wide (was 96, which wrapped a "4.8 ★★★★★" / "100K+ store ratings" award onto four lines),
                        // and line heights of 1.2× the size: the theme's fixed 24sp line height spread an 11sp subtitle
                        // into a column taller than the laurels. iOS and the console use the same 140.
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 140.dp)) {
                            Text(item.title ?: "", fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = fg, textAlign = TextAlign.Center, maxLines = 2)
                            item.subtitle?.let { Text(it, fontSize = 11.sp, lineHeight = 13.sp, color = fg.copy(alpha = 0.7f), textAlign = TextAlign.Center, maxLines = 2) }
                        }
                        LaurelBranch(true, strong, height = SocialProofVariants.laurelSize(laurelSizeValue))
                    }
                }
            }
            "stats" -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                resolved.items.forEachIndexed { i, item ->
                    if (i > 0) Box(Modifier.width(1.dp).height(32.dp).background(fg.copy(alpha = 0.15f)))
                    val label = listOfNotNull(item.title, item.subtitle).joinToString(" ")
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f).testTag("social_proof.stat_item").clearAndSetSemantics { contentDescription = label },
                    ) {
                        Text(item.title ?: "", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        item.subtitle?.let { Text(it, fontSize = 13.sp, lineHeight = 16.sp, color = fg.copy(alpha = 0.7f), textAlign = TextAlign.Center, maxLines = 2) }
                    }
                }
            }
            "avatars" -> {
                val size = SocialProofVariants.avatarSize(avatarSizeValue)
                val ring = ringHex?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
                    ?: surfaceHex?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
                    ?: if (fg.luminance() < 0.5f) Color.White else Color.Black
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-SocialProofVariants.avatarOverlap(size)).dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    resolved.items.forEach { item ->
                        AsyncImage(
                            model = item.imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(size.dp).clip(CircleShape).background(fg.copy(alpha = 0.12f))
                                .border(2.dp, ring, CircleShape)
                                .testTag("social_proof.avatar_item").clearAndSetSemantics { contentDescription = item.title ?: "" },
                        )
                    }
                }
                // the caption sits BELOW the row, sentence case.
                caption?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    Text(it, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = fg, textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("social_proof.avatar_caption"))
                }
            }
            else -> {
                val tint = accentHex?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: fg.copy(alpha = 0.6f)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    resolved.items.forEach { item ->
                        val m = Modifier.testTag("social_proof.logo_item").clearAndSetSemantics { contentDescription = item.title ?: "Logo" }
                        if (item.imageUrl != null) {
                            // Monochrome: the logo is drawn in one colour.
                            AsyncImage(
                                model = item.imageUrl, contentDescription = null, contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(tint),
                                modifier = m.widthIn(max = 88.dp).height(22.dp),
                            )
                        } else {
                            Text(item.title ?: "", fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = tint, maxLines = 1, modifier = m)
                        }
                    }
                }
            }
        }
    }
}
