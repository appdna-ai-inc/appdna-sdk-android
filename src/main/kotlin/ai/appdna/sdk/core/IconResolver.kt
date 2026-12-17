package ai.appdna.sdk.core

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class IconReference(
    val library: String,   // "lucide", "sf-symbols", "material", "emoji"
    val name: String,
    val color: String? = null,
    val size: Float? = null,
)

@Composable
fun IconView(
    ref: IconReference,
    modifier: Modifier = Modifier,
    defaultSize: Float = 24f,
    /** draw the mapped icon's OUTLINED variant (`Icons.Outlined`); false = the filled icon, as mapped. */
    outline: Boolean = false,
) {
    val iconSize = (ref.size ?: defaultSize).dp
    val iconColor = ref.color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified

    // The vector, when any table reaches one (`iconVector`, the one ladder tests read); else each library's fallback.
    iconVector(ref, outline, lucideOutlineRule = LocalLucideConsoleOutline.current)?.let { vector ->
        Icon(imageVector = vector, contentDescription = null, modifier = modifier.size(iconSize), tint = iconColor)
        return
    }
    when (ref.library) {
        "material" -> {
            val vector = MaterialIconMapping.resolve(ref.name)
            if (vector != null) {
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    modifier = modifier.size(iconSize),
                    tint = iconColor,
                )
            } else {
                // Fallback to emoji mapping, then the tinted question-mark circle iOS draws (`questionmark.circle`).
                val emoji = MaterialIconMapping.toEmoji[ref.name]
                if (emoji != null) Text(text = emoji, fontSize = (ref.size ?: defaultSize).sp, modifier = modifier)
                else UnknownIconPlaceholder(modifier.size(iconSize), iconColor)
            }
        }

        "lucide" -> {
            // Map Lucide -> Material Icons (Android native)
            val materialName = LucideIconMapping.toMaterial[ref.name]
            if (materialName != null) {
                val vector = MaterialIconMapping.resolve(materialName)
                if (vector != null) {
                    Icon(
                        imageVector = vector,
                        contentDescription = null,
                        modifier = modifier.size(iconSize),
                        tint = iconColor,
                    )
                    return
                }
            }
            // Fallback to emoji, then the tinted question-mark circle iOS draws (`questionmark.circle`).
            val emoji = LucideIconMapping.toEmoji[lucideKey(ref.name)]
            if (emoji != null) Text(text = emoji, fontSize = (ref.size ?: defaultSize).sp, modifier = modifier)
            else UnknownIconPlaceholder(modifier.size(iconSize), iconColor)
        }

        "sf-symbols" -> {
            /*
             * Map SF Symbols -> Material Icons, then try the name AS a Material name.
             *
             * The second rung matters because a bare string reaches here now (see `resolveIcon`),
             * and the common bare values are plain words — `star`, `home`, `settings` — which ARE
             * valid SF Symbols, so iOS draws them, and are valid Material names too. Without it
             * they would fall to the emoji table and then to "?".
             */
            val materialName = SFSymbolMapping.toMaterial[ref.name] ?: ref.name
            val vector = MaterialIconMapping.resolve(materialName)
            if (vector != null) {
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    modifier = modifier.size(iconSize),
                    tint = iconColor,
                )
                return
            }
            // Fallback to emoji
            val emoji = SFSymbolMapping.toEmoji[ref.name]
            Text(
                text = emoji ?: "?",
                fontSize = (ref.size ?: defaultSize).sp,
                modifier = modifier,
            )
        }

        else -> {
            // "emoji" or unknown -- render as text
            Text(
                text = ref.name,
                fontSize = (ref.size ?: defaultSize).sp,
                modifier = modifier,
            )
        }
    }
}

/**
 * What a lucide or material name no table knows draws: a question mark in a circle, in the icon's own tint, as iOS draws
 * `questionmark.circle` and the console preview `HelpCircle`. It was a plain "?" in the default ink, so a typo in an
 * icon name drew differently on the two platforms.
 */
@Composable
internal fun UnknownIconPlaceholder(modifier: Modifier, tint: Color) {
    Icon(imageVector = UNKNOWN_ICON_VECTOR, contentDescription = null, modifier = modifier.testTag("icon_unknown_placeholder"), tint = tint)
}

/** The placeholder's vector (see [UnknownIconPlaceholder]). */
internal val UNKNOWN_ICON_VECTOR: ImageVector get() = Icons.AutoMirrored.Outlined.HelpOutline

/**
 * The vector [IconView] draws for [ref], or null when it falls back to an emoji or a "?":
 *  - `material`: the name in the Material table;
 *  - `lucide`: the name (a component name such as `CheckCircle` read as `check-circle`) through the Lucide table;
 *  - `sf-symbols`: the name through the SF Symbol table, else the name itself as a Material name.
 * Shared fixture `icon_name_resolution` holds every name the console offers or writes; iOS draws each of them too.
 */
internal fun iconVector(ref: IconReference, outline: Boolean = false, lucideOutlineRule: Boolean = false): ImageVector? {
    // Under the onboarding console's rule a Lucide name draws its OUTLINED twin unless the console draws it solid.
    val lucideOutline = lucideOutlineRule && ref.library == "lucide" && lucideKey(ref.name) !in LucideIconMapping.drawnSolid
    // Inside an onboarding step a Lucide outline is Lucide's OWN glyph, as the console and iOS draw it
    // (Material's outlined twins differ: a solid eye pupil, another pencil, `bar_chart`'s solid bars).
    if (lucideOutline) LucideIconMapping.lucideVector(lucideKey(ref.name))?.let { return it }
    val wantOutline = outline || lucideOutline
    val material = when (ref.library) {
        "material" -> ref.name
        "lucide" -> LucideIconMapping.toMaterial[lucideKey(ref.name)]
        "sf-symbols" -> SFSymbolMapping.toMaterial[ref.name] ?: ref.name
        else -> null
    } ?: return null
    // the outlined variant where the table has one; else the filled icon, so `outline` never drops a glyph.
    return (if (wantOutline) MaterialIconMapping.resolveOutlined(material) else null) ?: MaterialIconMapping.resolve(material)
}

/**
 * Whether a Lucide icon draws by the onboarding console's outline rule. Lucide glyphs are outlines; the onboarding
 * preview draws them as outlines except the silhouettes it fills to match the phones (`LucideIconMapping.drawnSolid`).
 * Android drew the FILLED Material twin of every Lucide name, so a lock, an info circle, an eye or a pencil that the
 * console and the source screen draw as an outline was a solid black shape. The onboarding step provides `true`; other
 * surfaces (paywalls, messages, surveys) keep their own icon conventions and leave it `false`. An explicit
 * `outline = true` still wins everywhere.
 */
val LocalLucideConsoleOutline = staticCompositionLocalOf { false }

/** A Lucide name as the tables key it: `check-circle` stays; the component name `CheckCircle` becomes `check-circle`. */
internal fun lucideKey(name: String): String {
    if (name.none { it.isUpperCase() }) return name
    val out = StringBuilder()
    name.forEachIndexed { i, ch ->
        if (ch.isUpperCase() && i > 0) out.append('-')
        out.append(ch.lowercaseChar())
    }
    return out.toString()
}

/**
 * Reads the two shapes `IconRefSchema` accepts — a bare string, or `{ library, name, color, size }`.
 *
 * 🔴 A BARE STRING IS NOT ALWAYS AN EMOJI, and calling it one printed the identifier on screen.
 * This returned `library = "emoji"` for every string, and `IconView`'s emoji branch draws the name
 * as text — so an authored `"star.fill"` rendered as a real SF Symbol on iOS and as the literal
 * words `star.fill` on Android, on every surface that takes an icon. iOS classifies by the first
 * scalar (`IconReference.init(from:)`); this is the same test, so the two agree, and the
 * `sf-symbols` branch below then maps the name to a Material icon.
 */
fun resolveIcon(value: Any?): IconReference? {
    if (value is IconReference) return value
    if (value is Map<*, *>) {
        val library = value["library"] as? String ?: return null
        val name = value["name"] as? String ?: return null
        return IconReference(
            library = library,
            name = name,
            color = value["color"] as? String,
            size = (value["size"] as? Number)?.toFloat(),
        )
    }
    if (value is String && value.isNotEmpty()) {
        return IconReference(library = if (isEmojiGlyph(value)) "emoji" else "sf-symbols", name = value)
    }
    return null
}

/**
 * Whether a bare icon string is an emoji rather than a symbol NAME.
 *
 * `OTHER_SYMBOL` is the Unicode category every pictographic emoji and every regional-indicator
 * flag sits in, and no identifier like `star.fill` or `thumb_up` does — which is the same
 * distinction iOS draws with `isEmojiPresentation || generalCategory == .otherSymbol`.
 */
internal fun isEmojiGlyph(value: String): Boolean {
    if (value.isEmpty()) return false
    val type = Character.getType(value.codePointAt(0))
    return type == Character.OTHER_SYMBOL.toInt() || type == Character.SURROGATE.toInt()
}

object MaterialIconMapping {
    fun resolve(name: String): ImageVector? = materialIcons[name]

    /** the `Icons.Outlined` twin of every icon [resolve] maps (an `icon_style: outline` timeline draws it). */
    fun resolveOutlined(name: String): ImageVector? = outlinedIcons[name]

    private val outlinedIcons: Map<String, ImageVector> by lazy {
        mapOf(
            "check_circle" to Icons.Outlined.CheckCircle,
            "cancel" to Icons.Outlined.Close,
            "star" to Icons.Outlined.Star,
            // Material's outlined "favorite" is still a solid heart; the hollow one is favorite_border.
            "favorite" to Icons.Outlined.FavoriteBorder,
            "home" to Icons.Outlined.Home,
            "settings" to Icons.Outlined.Settings,
            "person" to Icons.Outlined.Person,
            "search" to Icons.Outlined.Search,
            "notifications" to Icons.Outlined.Notifications,
            "email" to Icons.Outlined.Email,
            "phone" to Icons.Outlined.Phone,
            "camera_alt" to Icons.Outlined.CameraAlt,
            "image" to Icons.Outlined.Image,
            "calendar_today" to Icons.Outlined.DateRange,
            "schedule" to Icons.Outlined.Schedule,
            "place" to Icons.Outlined.Place,
            "add" to Icons.Outlined.Add,
            "remove" to Icons.Outlined.Remove,
            "edit" to Icons.Outlined.Edit,
            "delete" to Icons.Outlined.Delete,
            "share" to Icons.Outlined.Share,
            "lock" to Icons.Outlined.Lock,
            "visibility" to Icons.Outlined.Visibility,
            "visibility_off" to Icons.Outlined.VisibilityOff,
            "thumb_up" to Icons.Outlined.ThumbUp,
            "info" to Icons.Outlined.Info,
            "warning" to Icons.Outlined.Warning,
            "error" to Icons.Outlined.Error,
            "send" to Icons.Outlined.Send,
            "chat" to Icons.Outlined.Chat,
            "language" to Icons.Outlined.Language,
            "code" to Icons.Outlined.Code,
            "credit_card" to Icons.Outlined.CreditCard,
            "shopping_cart" to Icons.Outlined.ShoppingCart,
            "account_circle" to Icons.Outlined.AccountCircle,
            "arrow_back" to Icons.Outlined.ArrowBack,
            "arrow_forward" to Icons.Outlined.ArrowForward,
            "arrow_circle_right" to Icons.Outlined.ArrowCircleRight,
            "refresh" to Icons.Outlined.Refresh,
            "menu" to Icons.Outlined.Menu,
            "more_vert" to Icons.Outlined.MoreVert,
            "done" to Icons.Outlined.Done,
            "clear" to Icons.Outlined.Clear,
            "verified_user" to Icons.Outlined.VerifiedUser,
            "shield" to Icons.Outlined.Shield,
            "all_inclusive" to Icons.Outlined.AllInclusive,
            "arrow_downward" to Icons.Outlined.ArrowDownward,
            "arrow_upward" to Icons.Outlined.ArrowUpward,
            "auto_awesome" to Icons.Outlined.AutoAwesome,
            "bar_chart" to Icons.Outlined.BarChart,
            "battery_full" to Icons.Outlined.BatteryFull,
            "bolt" to Icons.Outlined.Bolt,
            "bookmark" to Icons.Outlined.Bookmark,
            "card_giftcard" to Icons.Outlined.CardGiftcard,
            "check_circle_outline" to Icons.Outlined.CheckCircleOutline,
            "chevron_left" to Icons.Outlined.ChevronLeft,
            "chevron_right" to Icons.Outlined.ChevronRight,
            "cloud" to Icons.Outlined.Cloud,
            "content_copy" to Icons.Outlined.ContentCopy,
            "dark_mode" to Icons.Outlined.DarkMode,
            "description" to Icons.Outlined.Description,
            "download" to Icons.Outlined.Download,
            "emoji_events" to Icons.Outlined.EmojiEvents,
            "expand_less" to Icons.Outlined.ExpandLess,
            "expand_more" to Icons.Outlined.ExpandMore,
            "filter_list" to Icons.Outlined.FilterList,
            "flag" to Icons.Outlined.Flag,
            "folder" to Icons.Outlined.Folder,
            "grid_view" to Icons.Outlined.GridView,
            "group" to Icons.Outlined.Group,
            "help" to Icons.Outlined.Help,
            "info_outline" to Icons.Outlined.Info,
            "inventory_2" to Icons.Outlined.Inventory2,
            "layers" to Icons.Outlined.Layers,
            "link" to Icons.Outlined.Link,
            "list" to Icons.Outlined.List,
            "local_fire_department" to Icons.Outlined.LocalFireDepartment,
            "local_fire_department_outline" to Icons.Outlined.LocalFireDepartment,
            "lock_open" to Icons.Outlined.LockOpen,
            "memory" to Icons.Outlined.Memory,
            "monetization_on" to Icons.Outlined.MonetizationOn,
            "monitor_heart" to Icons.Outlined.MonitorHeart,
            "music_note" to Icons.Outlined.MusicNote,
            "north_east" to Icons.Outlined.NorthEast,
            "near_me" to Icons.Outlined.NearMe,
            "open_in_new" to Icons.Outlined.OpenInNew,
            "palette" to Icons.Outlined.Palette,
            "pie_chart" to Icons.Outlined.PieChart,
            "sell" to Icons.Outlined.Sell,
            "sentiment_dissatisfied" to Icons.Outlined.SentimentDissatisfied,
            "sentiment_satisfied" to Icons.Outlined.SentimentSatisfied,
            "storage" to Icons.Outlined.Storage,
            "terminal" to Icons.Outlined.Terminal,
            "thumb_down" to Icons.Outlined.ThumbDown,
            "trending_up" to Icons.Outlined.TrendingUp,
            "tune" to Icons.Outlined.Tune,
            "upload" to Icons.Outlined.Upload,
            "videocam" to Icons.Outlined.Videocam,
            "wb_sunny" to Icons.Outlined.WbSunny,
            "wifi" to Icons.Outlined.Wifi,
            "workspace_premium" to Icons.Outlined.WorkspacePremium,
            "toggle_off" to Icons.Outlined.ToggleOff,
            "toggle_on" to Icons.Outlined.ToggleOn,
            // Option-list subjects.
            "directions_car" to Icons.Outlined.DirectionsCar,
            "directions_bike" to Icons.Outlined.DirectionsBike,
            "directions_bus" to Icons.Outlined.DirectionsBus,
            "tram" to Icons.Outlined.Tram,
            "directions_walk" to Icons.Outlined.DirectionsWalk,
            "local_taxi" to Icons.Outlined.LocalTaxi,
            "child_care" to Icons.Outlined.ChildCare,
            "pets" to Icons.Outlined.Pets,
            "account_balance" to Icons.Outlined.AccountBalance,
            "savings" to Icons.Outlined.Savings,
            "track_changes" to Icons.Outlined.TrackChanges,
            "support" to Icons.Outlined.Support,
            "handshake" to Icons.Outlined.Handshake,
            "eco" to Icons.Outlined.Eco,
            "restaurant" to Icons.Outlined.Restaurant,
            "flight" to Icons.Outlined.Flight,
            "medical_services" to Icons.Outlined.MedicalServices,
            "school" to Icons.Outlined.School,
            "park" to Icons.Outlined.Park,
            "headphones" to Icons.Outlined.Headphones,
            "play_arrow" to Icons.Outlined.PlayArrow,
            "smartphone" to Icons.Outlined.Smartphone,
            "movie" to Icons.Outlined.Movie,
            "local_cafe" to Icons.Outlined.LocalCafe,
            "fitness_center" to Icons.Outlined.FitnessCenter,
            "menu_book" to Icons.Outlined.MenuBook,
            "work" to Icons.Outlined.Work,
            "tv" to Icons.Outlined.Tv,
            "sports_esports" to Icons.Outlined.SportsEsports,
            "bed" to Icons.Outlined.Bed,
            "explore" to Icons.Outlined.Explore,
            "two_wheeler" to Icons.Outlined.TwoWheeler,
            "electric_scooter" to Icons.Outlined.ElectricScooter,
        )
    }

    /**
     * A FILLED open lock: Material's open-lock shackle over a SOLID body. `Icons.Filled.LockOpen` cuts the body out
     * (`M18,20H6V10h12v10z`) and draws it hollow, the same shape as the outlined one, while iOS draws `lock.open.fill`
     * and the console a solid body. This is that icon's outer contour, filled. The outlined open lock stays hollow.
     */
    val SolidLockOpen: ImageVector by lazy {
        ImageVector.Builder(name = "AppDNA.SolidLockOpen", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(
                    "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6h1.9c0,-1.71 1.39,-3.1 3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2H6" +
                        "c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2z",
                ),
                fill = SolidColor(Color.Black),
            )
            .build()
    }

    private val materialIcons: Map<String, ImageVector> = mapOf(
        "check_circle" to Icons.Filled.CheckCircle,
        "cancel" to Icons.Filled.Close,
        "star" to Icons.Filled.Star,
        "favorite" to Icons.Filled.Favorite,
        "home" to Icons.Filled.Home,
        "settings" to Icons.Filled.Settings,
        "person" to Icons.Filled.Person,
        "search" to Icons.Filled.Search,
        "notifications" to Icons.Filled.Notifications,
        "email" to Icons.Filled.Email,
        "phone" to Icons.Filled.Phone,
        "camera_alt" to Icons.Filled.CameraAlt,
        "image" to Icons.Filled.Image,
        "calendar_today" to Icons.Filled.DateRange,
        "schedule" to Icons.Filled.Schedule,
        "place" to Icons.Filled.Place,
        "add" to Icons.Filled.Add,
        "remove" to Icons.Filled.Remove,
        "edit" to Icons.Filled.Edit,
        "delete" to Icons.Filled.Delete,
        "share" to Icons.Filled.Share,
        "lock" to Icons.Filled.Lock,
        "visibility" to Icons.Filled.Visibility,
        "visibility_off" to Icons.Filled.VisibilityOff,
        "thumb_up" to Icons.Filled.ThumbUp,
        "info" to Icons.Filled.Info,
        "warning" to Icons.Filled.Warning,
        "error" to Icons.Filled.Error,
        "send" to Icons.Filled.Send,
        "chat" to Icons.Filled.Chat,
        "language" to Icons.Filled.Language,
        "code" to Icons.Filled.Code,
        "credit_card" to Icons.Filled.CreditCard,
        "shopping_cart" to Icons.Filled.ShoppingCart,
        "account_circle" to Icons.Filled.AccountCircle,
        "arrow_back" to Icons.Filled.ArrowBack,
        "arrow_forward" to Icons.Filled.ArrowForward,
        "arrow_circle_right" to Icons.Filled.ArrowCircleRight,
        "refresh" to Icons.Filled.Refresh,
        "menu" to Icons.Filled.Menu,
        "more_vert" to Icons.Filled.MoreVert,
        "done" to Icons.Filled.Done,
        "clear" to Icons.Filled.Clear,
        // The paywall guarantee badge's shields (its default is `checkmark.shield.fill`).
        "verified_user" to Icons.Filled.VerifiedUser,
        "shield" to Icons.Filled.Shield,
        // Every Material name the SF Symbol, Lucide and Material tables below can reach, so each one draws (the
        // shared fixture `icon_name_resolution` holds every name the console offers or writes).
        "all_inclusive" to Icons.Filled.AllInclusive,
        "arrow_downward" to Icons.Filled.ArrowDownward,
        "arrow_upward" to Icons.Filled.ArrowUpward,
        "auto_awesome" to Icons.Filled.AutoAwesome,
        "bar_chart" to Icons.Filled.BarChart,
        "battery_full" to Icons.Filled.BatteryFull,
        "bolt" to Icons.Filled.Bolt,
        "bookmark" to Icons.Filled.Bookmark,
        "card_giftcard" to Icons.Filled.CardGiftcard,
        "check_circle_outline" to Icons.Filled.CheckCircleOutline,
        "chevron_left" to Icons.Filled.ChevronLeft,
        "chevron_right" to Icons.Filled.ChevronRight,
        "cloud" to Icons.Filled.Cloud,
        "content_copy" to Icons.Filled.ContentCopy,
        "dark_mode" to Icons.Filled.DarkMode,
        "description" to Icons.Filled.Description,
        "download" to Icons.Filled.Download,
        "emoji_events" to Icons.Filled.EmojiEvents,
        "expand_less" to Icons.Filled.ExpandLess,
        "expand_more" to Icons.Filled.ExpandMore,
        "filter_list" to Icons.Filled.FilterList,
        "flag" to Icons.Filled.Flag,
        "folder" to Icons.Filled.Folder,
        "grid_view" to Icons.Filled.GridView,
        "group" to Icons.Filled.Group,
        "help" to Icons.Filled.Help,
        "info_outline" to Icons.Filled.Info,
        "inventory_2" to Icons.Filled.Inventory2,
        "layers" to Icons.Filled.Layers,
        "link" to Icons.Filled.Link,
        "list" to Icons.Filled.List,
        "local_fire_department" to Icons.Filled.LocalFireDepartment,
        // the outline flame the lucide `fire` maps to: outline whether or not the slot asks for outlines.
        "local_fire_department_outline" to Icons.Outlined.LocalFireDepartment,
        "lock_open" to SolidLockOpen,
        "memory" to Icons.Filled.Memory,
        "monetization_on" to Icons.Filled.MonetizationOn,
        "monitor_heart" to Icons.Filled.MonitorHeart,
        "music_note" to Icons.Filled.MusicNote,
        "near_me" to Icons.Filled.NearMe,
        // the plain diagonal arrow lucide `arrow-up-right` is (never mirrored).
        "north_east" to Icons.Filled.NorthEast,
        "open_in_new" to Icons.Filled.OpenInNew,
        "palette" to Icons.Filled.Palette,
        "pie_chart" to Icons.Filled.PieChart,
        "sell" to Icons.Filled.Sell,
        "sentiment_dissatisfied" to Icons.Filled.SentimentDissatisfied,
        "sentiment_satisfied" to Icons.Filled.SentimentSatisfied,
        "storage" to Icons.Filled.Storage,
        "terminal" to Icons.Filled.Terminal,
        "thumb_down" to Icons.Filled.ThumbDown,
        "trending_up" to Icons.Filled.TrendingUp,
        "tune" to Icons.Filled.Tune,
        "upload" to Icons.Filled.Upload,
        "videocam" to Icons.Filled.Videocam,
        "wb_sunny" to Icons.Filled.WbSunny,
        "wifi" to Icons.Filled.Wifi,
        "workspace_premium" to Icons.Filled.WorkspacePremium,
        "toggle_off" to Icons.Filled.ToggleOff,
        "toggle_on" to Icons.Filled.ToggleOn,
        // Option-list subjects.
        "directions_car" to Icons.Filled.DirectionsCar,
        "directions_bike" to Icons.Filled.DirectionsBike,
        "directions_bus" to Icons.Filled.DirectionsBus,
        "tram" to Icons.Filled.Tram,
        "directions_walk" to Icons.Filled.DirectionsWalk,
        "local_taxi" to Icons.Filled.LocalTaxi,
        "child_care" to Icons.Filled.ChildCare,
        "pets" to Icons.Filled.Pets,
        "account_balance" to Icons.Filled.AccountBalance,
        "savings" to Icons.Filled.Savings,
        "track_changes" to Icons.Filled.TrackChanges,
        "support" to Icons.Filled.Support,
        "handshake" to Icons.Filled.Handshake,
        "eco" to Icons.Filled.Eco,
        "restaurant" to Icons.Filled.Restaurant,
        "flight" to Icons.Filled.Flight,
        "medical_services" to Icons.Filled.MedicalServices,
        "school" to Icons.Filled.School,
        "park" to Icons.Filled.Park,
        "headphones" to Icons.Filled.Headphones,
        "play_arrow" to Icons.Filled.PlayArrow,
        "smartphone" to Icons.Filled.Smartphone,
        "movie" to Icons.Filled.Movie,
        "local_cafe" to Icons.Filled.LocalCafe,
        "fitness_center" to Icons.Filled.FitnessCenter,
        "menu_book" to Icons.Filled.MenuBook,
        "work" to Icons.Filled.Work,
        "tv" to Icons.Filled.Tv,
        "sports_esports" to Icons.Filled.SportsEsports,
        "bed" to Icons.Filled.Bed,
        "explore" to Icons.Filled.Explore,
        "two_wheeler" to Icons.Filled.TwoWheeler,
        "electric_scooter" to Icons.Filled.ElectricScooter,
    )

    val toEmoji: Map<String, String> = mapOf(
        "check_circle" to "\u2705",
        "star" to "\u2B50",
        "favorite" to "\u2764\uFE0F",
        "home" to "\uD83C\uDFE0",
        "notifications" to "\uD83D\uDD14",
        "email" to "\uD83D\uDCE7",
        "phone" to "\uD83D\uDCF1",
        "camera_alt" to "\uD83D\uDCF7",
        "calendar_today" to "\uD83D\uDCC5",
        "schedule" to "\uD83D\uDD50",
        "place" to "\uD83D\uDCCD",
        "thumb_up" to "\uD83D\uDC4D",
        "language" to "\uD83C\uDF0D",
        "shopping_cart" to "\uD83D\uDED2",
        "lock" to "\uD83D\uDD12",
    )
}

object LucideIconMapping {
    /**
     * The Lucide names the onboarding console draws SOLID, so they keep the filled Material glyph under
     * [LocalLucideConsoleOutline]: `LUCIDE_SOLID`, `LUCIDE_BARS` and the keys of `LUCIDE_KNOCKOUT` in
     * `src/lib/ui/editors/previews/lucide-solid.ts`. `lucide-solid-parity.test.tsx` holds this set equal to those.
     */
    val drawnSolid: Set<String> = setOf(
        "star", "heart", "home", "user", "users", "bell", "cloud", "zap", "flag", "bookmark", "moon", "shield", "crown",
        "tag", "send", "message-circle", "folder", "file", "pie-chart", "trophy", "gift", "thumbs-up", "thumbs-down",
        "sparkles",
        "bar-chart",
        "circle-arrow-right", "arrow-right-circle",
    )

    private val lucideVectors = java.util.concurrent.ConcurrentHashMap<String, ImageVector>()

    /**
     * Lucide's own glyph for [key] (from the lucide-react package the console draws with, `LucideGlyphData`, generated by
     * scripts/gen-android-lucide-glyphs.mjs): 2-unit round strokes on a 24 grid, no fill; Icon's tint colours the strokes.
     * Null when the name has no Lucide data (then the Material mapping draws).
     */
    fun lucideVector(key: String): ImageVector? {
        lucideVectors[key]?.let { return it }
        val paths = LucideGlyphData.paths[key] ?: return null
        val v = ImageVector.Builder(name = "Lucide.$key", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                for (d in paths) addPath(
                    pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                    strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round, strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
                )
            }
            .build()
        lucideVectors[key] = v
        return v
    }

    val toMaterial: Map<String, String> = mapOf(
        "check" to "done",
        // an outline flame on every surface, as the console draws lucide `Flame` (no longer the colour emoji).
        "fire" to "local_fire_department_outline",
        "check-circle" to "check_circle",
        "x" to "clear",
        "star" to "star",
        "heart" to "favorite",
        "home" to "home",
        "settings" to "settings",
        "user" to "person",
        "search" to "search",
        "bell" to "notifications",
        "mail" to "email",
        "phone" to "phone",
        "camera" to "camera_alt",
        "image" to "image",
        "calendar" to "calendar_today",
        "clock" to "schedule",
        "map-pin" to "place",
        "plus" to "add",
        "minus" to "remove",
        "edit" to "edit",
        "trash" to "delete",
        "share" to "share",
        "lock" to "lock",
        "eye" to "visibility",
        "eye-off" to "visibility_off",
        "thumbs-up" to "thumb_up",
        "info" to "info",
        "alert-circle" to "error",
        "send" to "send",
        "message-circle" to "chat",
        "globe" to "language",
        "code" to "code",
        "credit-card" to "credit_card",
        "shopping-cart" to "shopping_cart",
        "arrow-left" to "arrow_back",
        "arrow-right" to "arrow_forward",
        "circle-arrow-right" to "arrow_circle_right",
        "arrow-right-circle" to "arrow_circle_right",
        "refresh-cw" to "refresh",
        "menu" to "menu",
        "more-vertical" to "more_vert",
        // Every Lucide name iOS draws (`SFSymbolTables.lucide`), through the SF Symbol it draws there.
        "activity" to "monitor_heart",
        "arrow-down" to "arrow_downward",
        "arrow-up" to "arrow_upward",
        "bar-chart" to "bar_chart",
        "battery" to "battery_full",
        "bookmark" to "bookmark",
        "chevron-down" to "expand_more",
        "chevron-left" to "chevron_left",
        "chevron-right" to "chevron_right",
        "chevron-up" to "expand_less",
        "cloud" to "cloud",
        "copy" to "content_copy",
        "cpu" to "memory",
        "crown" to "workspace_premium",
        "dollar-sign" to "monetization_on",
        "download" to "download",
        "external-link" to "open_in_new",
        "file" to "description",
        "filter" to "filter_list",
        "flag" to "flag",
        "folder" to "folder",
        "frown" to "sentiment_dissatisfied",
        "gift" to "card_giftcard",
        "grid" to "grid_view",
        "hard-drive" to "storage",
        "help-circle" to "help",
        "layers" to "layers",
        "link" to "link",
        "list" to "list",
        "moon" to "dark_mode",
        "music" to "music_note",
        "navigation" to "near_me",
        "package" to "inventory_2",
        "palette" to "palette",
        "pie-chart" to "pie_chart",
        "rocket" to "local_fire_department",
        "shield" to "shield",
        "sliders" to "tune",
        "smile" to "sentiment_satisfied",
        "sparkles" to "auto_awesome",
        "sun" to "wb_sunny",
        "tag" to "sell",
        "terminal" to "terminal",
        "thumbs-down" to "thumb_down",
        "trending-up" to "trending_up",
        "trophy" to "emoji_events",
        "unlock" to "lock_open",
        // Canonical lucide names aliasing an icon already here, as iOS SFSymbolTables.lucide (flows10).
        "lock-open" to "lock_open",
        "shield-check" to "verified_user",
        "calendar-days" to "calendar_today",
        "bar-chart-2" to "bar_chart",
        // a switch, as lucide draws it (a pill and a knob); it drew Material `tune`, a sliders glyph.
        "toggle-left" to "toggle_off",
        "toggle-right" to "toggle_on",
        "circle-check" to "check_circle",
        "circle-arrow-out-up-right" to "open_in_new",
        // lucide-react names generated and imported icons carry that the picker did not offer.
        "pencil" to "edit",
        "arrow-up-right" to "north_east",
        "upload" to "upload",
        "users" to "group",
        "video" to "videocam",
        "wifi" to "wifi",
        "x-circle" to "cancel",
        "zap" to "bolt",
        // Option-list subjects; the Lucide glyph (LucideGlyphData) draws, Material is the fallback.
        "car" to "directions_car",
        "bike" to "directions_bike",
        "bus" to "directions_bus",
        "tram-front" to "tram",
        "footprints" to "directions_walk",
        "car-taxi-front" to "local_taxi",
        "baby" to "child_care",
        "paw-print" to "pets",
        "landmark" to "account_balance",
        "piggy-bank" to "savings",
        "target" to "track_changes",
        "life-buoy" to "support",
        "handshake" to "handshake",
        "sprout" to "eco",
        "utensils" to "restaurant",
        "plane" to "flight",
        "stethoscope" to "medical_services",
        "graduation-cap" to "school",
        "trees" to "park",
        "house" to "home",
        "headphones" to "headphones",
        "play" to "play_arrow",
        "smartphone" to "smartphone",
        "clapperboard" to "movie",
        "coffee" to "local_cafe",
        "dumbbell" to "fitness_center",
        "book-open" to "menu_book",
        "briefcase" to "work",
        "tv" to "tv",
        "gamepad-2" to "sports_esports",
        "bed" to "bed",
        "compass" to "explore",
        "motorbike" to "two_wheeler",
        "scooter" to "electric_scooter",
    )

    val toEmoji: Map<String, String> = mapOf(
        "check" to "\u2713",
        "check-circle" to "\u2705",
        "star" to "\u2B50",
        "heart" to "\u2764\uFE0F",
        "home" to "\uD83C\uDFE0",
        "settings" to "\u2699\uFE0F",
        "user" to "\uD83D\uDC64",
        "bell" to "\uD83D\uDD14",
        "mail" to "\uD83D\uDCE7",
        "phone" to "\uD83D\uDCF1",
        "camera" to "\uD83D\uDCF7",
        "calendar" to "\uD83D\uDCC5",
        "clock" to "\uD83D\uDD50",
        "map-pin" to "\uD83D\uDCCD",
        "gift" to "\uD83C\uDF81",
        "shield" to "\uD83D\uDEE1\uFE0F",
        "trophy" to "\uD83C\uDFC6",
        "flag" to "\uD83D\uDEA9",
        "thumbs-up" to "\uD83D\uDC4D",
        "thumbs-down" to "\uD83D\uDC4E",
        "smile" to "\uD83D\uDE0A",
        "zap" to "\u26A1",
        "rocket" to "\uD83D\uDE80",
        "sparkles" to "\u2728",
        "crown" to "\uD83D\uDC51",
        "fire" to "\uD83D\uDD25",
        "lock" to "\uD83D\uDD12",
        "globe" to "\uD83C\uDF0D",
        "dollar-sign" to "\uD83D\uDCB0",
    )
}

object SFSymbolMapping {
    val toMaterial: Map<String, String> = mapOf(
        "checkmark.circle.fill" to "check_circle",
        "xmark.circle.fill" to "cancel",
        "star.fill" to "star",
        "heart.fill" to "favorite",
        "house.fill" to "home",
        "gearshape.fill" to "settings",
        "person.fill" to "person",
        "magnifyingglass" to "search",
        "bell.fill" to "notifications",
        "envelope.fill" to "email",
        "phone.fill" to "phone",
        "camera.fill" to "camera_alt",
        "photo.fill" to "image",
        "calendar" to "calendar_today",
        "clock.fill" to "schedule",
        "mappin.circle.fill" to "place",
        "plus" to "add",
        "minus" to "remove",
        "pencil" to "edit",
        "trash.fill" to "delete",
        "square.and.arrow.up" to "share",
        "lock.fill" to "lock",
        "eye.fill" to "visibility",
        "eye.slash.fill" to "visibility_off",
        "hand.thumbsup.fill" to "thumb_up",
        "info.circle.fill" to "info",
        "exclamationmark.circle.fill" to "error",
        "paperplane.fill" to "send",
        "bubble.left.fill" to "chat",
        "globe" to "language",
        // The guarantee badge's default and the shield names authors write for it.
        "shield.checkmark.fill" to "verified_user",
        "checkmark.shield.fill" to "verified_user",
        "lock.shield.fill" to "verified_user",
        "shield.fill" to "shield",
        "shield" to "shield",
        // Every SF Symbol iOS's Lucide and Material tables draw, the console's SF picker offers, and the SDKs or the
        // console write as a default, so none of them draws "?" here.
        "arrow.clockwise" to "refresh",
        "arrow.down" to "arrow_downward",
        "arrow.down.circle.fill" to "download",
        "arrow.left" to "arrow_back",
        "arrow.right" to "arrow_forward",
        "arrow.right.circle.fill" to "arrow_circle_right",
        "arrow.up" to "arrow_upward",
        "arrow.up.circle.fill" to "upload",
        "arrow.up.right.square" to "open_in_new",
        "battery.100" to "battery_full",
        "bolt.fill" to "bolt",
        "bookmark.fill" to "bookmark",
        "cart.fill" to "shopping_cart",
        "chart.bar.fill" to "bar_chart",
        "chart.line.uptrend.xyaxis" to "trending_up",
        "chart.pie.fill" to "pie_chart",
        "checkmark" to "done",
        "checkmark.circle" to "check_circle_outline",
        "chevron.down" to "expand_more",
        "chevron.left" to "chevron_left",
        "chevron.left.forwardslash.chevron.right" to "code",
        "chevron.right" to "chevron_right",
        "chevron.up" to "expand_less",
        "cloud.fill" to "cloud",
        "cpu" to "memory",
        "creditcard.fill" to "credit_card",
        "crown.fill" to "workspace_premium",
        "doc.fill" to "description",
        "doc.on.doc" to "content_copy",
        "dollarsign.circle.fill" to "monetization_on",
        "exclamationmark.triangle.fill" to "warning",
        "face.dashed" to "sentiment_dissatisfied",
        "face.smiling" to "sentiment_satisfied",
        "flag.fill" to "flag",
        "flame.fill" to "local_fire_department",
        "folder.fill" to "folder",
        "gift.fill" to "card_giftcard",
        "hand.thumbsdown.fill" to "thumb_down",
        "heart" to "favorite",
        "heart.circle.fill" to "favorite",
        "house" to "home",
        "infinity" to "all_inclusive",
        "info.circle" to "info_outline",
        "internaldrive" to "storage",
        "line.3.horizontal.decrease" to "filter_list",
        "link" to "link",
        "list.bullet" to "list",
        "location.fill" to "near_me",
        "lock.open.fill" to "lock_open",
        "moon.fill" to "dark_mode",
        "music.note" to "music_note",
        "paintpalette.fill" to "palette",
        "person.2.fill" to "group",
        "person.crop.circle.fill" to "account_circle",
        "questionmark.circle.fill" to "help",
        "shippingbox.fill" to "inventory_2",
        "slider.horizontal.3" to "tune",
        "sparkles" to "auto_awesome",
        "square.3.layers.3d" to "layers",
        "square.grid.2x2.fill" to "grid_view",
        "star" to "star",
        "sun.max.fill" to "wb_sunny",
        "tag.fill" to "sell",
        "terminal.fill" to "terminal",
        "trophy.fill" to "emoji_events",
        "video.fill" to "videocam",
        "waveform.path.ecg" to "monitor_heart",
        "wifi" to "wifi",
        "xmark" to "clear",
    )

    val toEmoji: Map<String, String> = mapOf(
        "checkmark.circle.fill" to "\u2705",
        "star.fill" to "\u2B50",
        "heart.fill" to "\u2764\uFE0F",
        "house.fill" to "\uD83C\uDFE0",
        "bell.fill" to "\uD83D\uDD14",
        "envelope.fill" to "\uD83D\uDCE7",
        "phone.fill" to "\uD83D\uDCF1",
        "camera.fill" to "\uD83D\uDCF7",
        "calendar" to "\uD83D\uDCC5",
        "clock.fill" to "\uD83D\uDD50",
        "mappin.circle.fill" to "\uD83D\uDCCD",
        "hand.thumbsup.fill" to "\uD83D\uDC4D",
        "globe" to "\uD83C\uDF0D",
    )
}
