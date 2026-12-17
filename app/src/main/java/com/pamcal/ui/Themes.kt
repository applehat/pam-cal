package com.pamcal.ui

import com.pamcal.core.Seasons
import com.pamcal.ui.Ornaments.balloon
import com.pamcal.ui.Ornaments.bat
import com.pamcal.ui.Ornaments.coin
import com.pamcal.ui.Ornaments.daisy
import com.pamcal.ui.Ornaments.egg
import com.pamcal.ui.Ornaments.flake
import com.pamcal.ui.Ornaments.heart
import com.pamcal.ui.Ornaments.leaf
import com.pamcal.ui.Ornaments.acorn
import com.pamcal.ui.Ornaments.melon
import com.pamcal.ui.Ornaments.pine
import com.pamcal.ui.Ornaments.pumpkin
import com.pamcal.ui.Ornaments.shamrock
import com.pamcal.ui.Ornaments.star
import com.pamcal.ui.Ornaments.sunny
import com.pamcal.ui.Ornaments.tie
import com.pamcal.ui.Ornaments.tulip
import java.time.LocalDate

/**
 * The colors a theme changes. Every default is the plain look's color from Tokens, so a theme
 * names only what it changes, as the mock's CSS blocks do. Names follow the mock's variables:
 * [panel] is --green, [panel2] --green-2, [panelLine] --green-line.
 */
data class Palette(
    /** The panel. */
    val panel: Int = Tokens.Color.GREEN,
    /** Times and "+N more" in the boxes, the open day's outline. */
    val panel2: Int = Tokens.Color.GREEN_2,
    /** Lines and outlines on the panel. */
    val panelLine: Int = Tokens.Color.GREEN_LINE,
    /** Second-level text on the panel. */
    val sage: Int = Tokens.Color.SAGE,
    /** Labels and the big date on the panel, the countdown card, "Write a plan". */
    val gold: Int = Tokens.Color.GOLD,
    /** Today's box. */
    val butter: Int = Tokens.Color.BUTTER,
    /** Grid lines and quiet button outlines. */
    val rule: Int = Tokens.Color.RULE,
    /** Printed holidays. */
    val clay: Int = Tokens.Color.CLAY,
    /** The band of a plan that runs several days. */
    val ribbon: Int = Tokens.Color.RIBBON,
    /** The sun in today's box. The mock keeps it gold except at Halloween. */
    val sun: Int = Tokens.Color.GOLD,
)

/** A CSS radial-gradient dot pattern over the panel: a dot of [radius] in [color], one per tile. */
data class DotLayer(val color: Int, val radius: Float, val tileW: Float, val tileH: Float, val offsetX: Float, val offsetY: Float)

/** A CSS linear-gradient over the panel at [angle] degrees (0 is up, clockwise). */
class PanelGradient(val angle: Float, val colors: IntArray, val stops: FloatArray)

/** Something along the very top of the screen. */
sealed class Edge {
    /** Christmas lights over the month. */
    object Lights : Edge()
    /** Pennants in [colors] by turn; across the whole screen when [fullWidth], else over the month. */
    class Bunting(val colors: IntArray, val fullWidth: Boolean) : Edge()
}

/**
 * One look: a palette, the ornament in the header's gap, and the extras some looks have. A theme
 * never changes the layout, a text size, or a tap target, with one exception copied from the
 * mock: under an [edge] the month header's items sit [Theme.EDGE_HEADER_DROP] px lower.
 */
class Theme(
    val name: String,
    val palette: Palette = Palette(),
    val ornament: Ornaments.Ornament? = null,
    val edge: Edge? = null,
    val dots: List<DotLayer> = emptyList(),
    val gradient: PanelGradient? = null,
    /** "Mother’s Day": the panel says "Today is" and this, above the big date. */
    val title: String? = null,
    /** The birthday only: a smaller big date, confetti, and the hat on the logo. */
    val party: Boolean = false,
) {
    companion object {
        /** The mock's ".mhead { margin-top: 18px; height: 106px }" under lights and bunting: the row's middle moves 9 px down. */
        const val EDGE_HEADER_DROP = 9f
    }
}

/** Everything the home screen needs to wear today's look. */
class ScreenLook(
    val theme: Theme,
    /** Today is the birthday. */
    val birthday: Boolean = false,
    /** Days left in the countdown, 1 to 7, or null. */
    val countdown: Int? = null,
    /** The birthday the countdown or the day itself is about, or null when neither is on. */
    val birthdayDate: LocalDate? = null,
) {
    companion object {
        val PLAIN = ScreenLook(Themes.PLAIN)
    }
}

/**
 * The palette and ornament of every season in com.pamcal.core.Seasons.TABLE, from the mock's CSS
 * ("seasonal themes", "the birthday", "more holidays", "the four plain seasons") and its DECO
 * functions. Adding a season: one line in Seasons.TABLE, one entry in [BY_SEASON].
 */
object Themes {

    private fun c(rgb: Long) = (0xFF000000 or rgb).toInt()
    private fun gap(vararg pieces: Ornaments.Piece) = Ornaments.Ornament(pieces.toList())
    private val WHITE = 0xFFFFFFFF.toInt()
    private val PINK = c(0xe2336b)

    /** No ornament, the original colors: "Seasonal looks: Off". */
    val PLAIN = Theme("Plain")

    /** The snow on the Christmas and winter panels: two dot layers. */
    private fun snow(alpha: Float) = listOf(
        DotLayer(white(alpha), 3.5f, 97f, 113f, 12f, 20f),
        DotLayer(white(0.1f), 2.5f, 61f, 71f, 40f, 60f),
    )
    private fun white(alpha: Float) = (Math.round(alpha * 255) shl 24) or 0xFFFFFF

    val CHRISTMAS = Theme(
        "Christmas",
        Palette(panel = c(0x17402b), panel2 = c(0x2f6a45), panelLine = c(0x3f7a55), clay = c(0xb3261e), butter = c(0xfde3a0)),
        gap(flake(60f, 56f, 26f, c(0x9fc3d8)), flake(150f, 40f, 16f, c(0xb9d4e3)), star(250f, 56f, 34f, Tokens.Color.GOLD), flake(350f, 62f, 22f, c(0x9fc3d8)), flake(430f, 36f, 14f, c(0xb9d4e3))),
        edge = Edge.Lights,
        dots = snow(0.16f),
    )
    val EASTER = Theme(
        "Easter",
        Palette(panel = c(0x56447f), panel2 = c(0x6a55a0), panelLine = c(0x8672b8), sage = c(0xddd3f3), butter = c(0xdff2d6), rule = c(0xe3d9ea), clay = c(0xb0407a), ribbon = c(0xf6cfe0)),
        gap(egg(60f, 56f, c(0xf7b6c9), WHITE), egg(150f, 56f, c(0xb9e0c2), c(0x5d4a8a)), egg(240f, 56f, c(0xffe08a), c(0xe2639b)), egg(330f, 56f, c(0xc7b8ef), WHITE), egg(420f, 56f, c(0xa9d8f0), Tokens.Color.GOLD)),
    )
    val THANKSGIVING = Theme(
        "Thanksgiving",
        Palette(panel = c(0x733714), panel2 = c(0x99501f), panelLine = c(0xa46a44), sage = c(0xf1d6ba), butter = c(0xffdca6), rule = c(0xead7b6), clay = c(0xa8421a), ribbon = c(0xf4d39a)),
        gap(leaf(50f, 56f, -28f, c(0xc8501e)), leaf(120f, 60f, 18f, c(0xe0a11b)), pumpkin(215f, 64f, 1.25f), leaf(310f, 58f, -14f, c(0xa8421a)), leaf(380f, 60f, 30f, c(0xd9791f)), leaf(445f, 56f, -34f, c(0xe0a11b))),
    )
    val HALLOWEEN = Theme(
        "Halloween",
        Palette(panel = c(0x2a1b3d), panel2 = c(0x5b3b8c), panelLine = c(0x5a4378), sage = c(0xcfc2e8), gold = c(0xff9f1c), butter = c(0xffd9a3), clay = c(0xc2500f), sun = c(0xff9f1c)),
        gap(Ornaments.moon(), bat(190f, 40f, 0.9f), bat(280f, 70f, 0.6f), pumpkin(370f, 66f, 1.1f), pumpkin(440f, 74f, 0.8f)),
    )
    val JULY_4 = Theme(
        "Fourth of July",
        Palette(panel = c(0x1d3461), panel2 = c(0x2a4f97), panelLine = c(0x47609a), sage = c(0xc8d5f1), butter = c(0xffe3df), clay = c(0xc22b2b), ribbon = c(0xcfdcf5)),
        gap(star(70f, 64f, 28f, c(0xc22b2b)), star(160f, 56f, 36f, c(0x1d3461)), star(260f, 64f, 28f, c(0xc22b2b)), star(350f, 56f, 36f, c(0x1d3461)), star(440f, 64f, 24f, c(0xc22b2b))),
        edge = Edge.Bunting(intArrayOf(c(0xc22b2b), WHITE, c(0x1d3461)), fullWidth = false),
    )
    val VALENTINES = Theme(
        "Valentine's Day",
        Palette(panel = c(0x8a2346), panel2 = c(0xa83258), panelLine = c(0xb65a78), sage = c(0xf8d2de), butter = c(0xffdbe6), clay = c(0xc2274f), rule = c(0xeed9d6), ribbon = c(0xf9cfe0)),
        gap(heart(50f, 52f, 1f, PINK), heart(130f, 62f, 0.7f, c(0xf48fb1)), heart(220f, 50f, 1.2f, c(0xc2274f)), heart(315f, 62f, 0.7f, c(0xf48fb1)), heart(400f, 52f, 1f, PINK)),
    )
    val NEW_YEAR = Theme(
        "New Year's",
        Palette(panel = c(0x14213d), panel2 = c(0x2b3f7a), panelLine = c(0x3b4a73), sage = c(0xc7cfea), butter = c(0xfff0b8)),
        gap(Ornaments.confettiPiece(5, 26), star(70f, 56f, 30f, Tokens.Color.GOLD), star(170f, 44f, 18f, c(0xc7cfea)), star(250f, 60f, 38f, Tokens.Color.GOLD), star(340f, 42f, 18f, c(0xc7cfea)), star(420f, 58f, 28f, Tokens.Color.GOLD)),
        dots = listOf(
            DotLayer((Math.round(0.5f * 255) shl 24) or 0xFFC704, 2.5f, 113f, 127f, 20f, 30f),
            DotLayer(white(0.3f), 2.5f, 71f, 83f, 50f, 10f),
        ),
    )
    val ST_PATRICKS = Theme(
        "St. Patrick's Day",
        Palette(panel = c(0x0f6b3a), panel2 = c(0x1f8a4c), panelLine = c(0x3f9463), sage = c(0xcfecd9), butter = c(0xe2f5c8), clay = c(0x1f8a4c), ribbon = c(0xcdeccf)),
        gap(shamrock(55f, 50f, 1f), coin(135f, 70f, 20f), shamrock(215f, 48f, 1.25f), coin(300f, 72f, 20f), coin(338f, 58f, 20f), shamrock(420f, 50f, 1f)),
    )
    val MOTHERS_DAY = Theme(
        "Mother's Day",
        Palette(panel = c(0x7d3566), panel2 = c(0x9c4580), panelLine = c(0xa9679a), sage = c(0xf3d3ea), butter = c(0xffe0ec), clay = c(0xb0407a)),
        gap(daisy(55f, 56f, 1f, WHITE), tulip(135f, 50f, c(0xe2639b)), daisy(225f, 54f, 1.3f, c(0xffd3e2)), tulip(315f, 50f, c(0xf08a24)), daisy(405f, 56f, 1f, WHITE)),
        title = "Mother’s Day",
    )
    val FATHERS_DAY = Theme(
        "Father's Day",
        Palette(panel = c(0x1f4e5f), panel2 = c(0x2c6a80), panelLine = c(0x4d7f92), sage = c(0xc9e3ec), butter = c(0xdff0f5)),
        gap(tie(60f, 56f, c(0x1f4e5f), Tokens.Color.GOLD), star(140f, 56f, 24f, Tokens.Color.GOLD), tie(225f, 56f, c(0xc22b2b), WHITE), star(310f, 56f, 24f, Tokens.Color.GOLD), tie(395f, 56f, c(0x2f6a45), Tokens.Color.PAPER)),
        title = "Father’s Day",
    )
    val SPRING = Theme(
        "Spring",
        Palette(panel = c(0x2f7a6b), panel2 = c(0x3a9282), panelLine = c(0x5aa596), sage = c(0xcfeee6), butter = c(0xffe3ee), clay = c(0xc0457f), ribbon = c(0xffd9e6)),
        gap(tulip(50f, 50f, c(0xe2639b)), daisy(130f, 58f, 1f, WHITE), tulip(215f, 50f, Tokens.Color.GOLD), daisy(300f, 58f, 1f, c(0xffd3e2)), tulip(385f, 50f, c(0xb085e0)), daisy(450f, 62f, 0.7f, WHITE)),
    )
    /** The original look, plus its ornament. */
    val SUMMER = Theme(
        "Summer",
        ornament = gap(sunny(60f, 56f, 22f), melon(165f, 60f), sunny(270f, 56f, 26f), melon(375f, 60f)),
    )
    val AUTUMN = Theme(
        "Autumn",
        Palette(panel = c(0x6e2a35), panel2 = c(0x8f3a47), panelLine = c(0x96606a), sage = c(0xf0d2d6), butter = c(0xffdfb0), clay = c(0xa8421a), ribbon = c(0xf4d39a)),
        gap(leaf(45f, 56f, -28f, c(0xc8501e)), acorn(115f, 56f, 14f), leaf(190f, 58f, 20f, c(0xe0a11b)), leaf(260f, 56f, -12f, c(0x8f2f3a)), acorn(335f, 56f, -16f), leaf(410f, 58f, 26f, c(0xd9791f))),
    )
    val WINTER = Theme(
        "Winter",
        Palette(panel = c(0x27496d), panel2 = c(0x345f8c), panelLine = c(0x56789c), sage = c(0xcfe0f0), butter = c(0xdcecf7), clay = c(0x2f5f8c), ribbon = c(0xcfe2f2)),
        gap(flake(45f, 50f, 22f, c(0x7fb0d0)), pine(125f, 58f, 1f), flake(205f, 62f, 16f, c(0xa9cbe0)), pine(285f, 56f, 1.15f), flake(365f, 46f, 24f, c(0x7fb0d0)), flake(440f, 70f, 14f, c(0xa9cbe0))),
        dots = snow(0.18f),
    )

    /** Cameron's birthday. */
    val BIRTHDAY = Theme(
        "Birthday",
        Palette(panel = c(0x7a1f6b), panel2 = c(0xa0277f), panelLine = c(0xb65aa0), sage = c(0xf3cfe9), butter = Tokens.Color.GOLD, clay = PINK),
        gap(balloon(70f, 46f, PINK), balloon(150f, 40f, Tokens.Color.GOLD), balloon(230f, 48f, c(0x2f7fd1)), balloon(310f, 40f, c(0x3b8f4a)), balloon(390f, 46f, c(0x8e44ad))),
        edge = Edge.Bunting(intArrayOf(PINK, Tokens.Color.GOLD, c(0x2f7fd1), c(0x3b8f4a), c(0x8e44ad)), fullWidth = true),
        gradient = PanelGradient(160f, intArrayOf(c(0xc2185b), c(0x7a1f6b), c(0x4a1a7a)), floatArrayOf(0f, 0.55f, 1f)),
        title = Birthday.TITLE,
        party = true,
    )

    /** The two balloons of the countdown, which take the ornament's place in the week before. */
    val COUNTDOWN_ORNAMENT = gap(balloon(200f, 44f, PINK), balloon(280f, 40f, Tokens.Color.GOLD))

    /** Each season of com.pamcal.core.Seasons.TABLE, by name. */
    val BY_SEASON: Map<String, Theme> = listOf(
        MOTHERS_DAY, FATHERS_DAY, NEW_YEAR, CHRISTMAS, THANKSGIVING, HALLOWEEN, JULY_4,
        EASTER, ST_PATRICKS, VALENTINES, WINTER, SPRING, SUMMER, AUTUMN,
    ).associateBy { it.name }

    /**
     * Today's look. The birthday outranks every season; in the countdown the day's own season
     * shows, with the two balloons in place of its ornament.
     */
    fun forLook(look: Seasons.Look, today: LocalDate): ScreenLook {
        if (look.birthday) return ScreenLook(BIRTHDAY, birthday = true, birthdayDate = today)
        val season = look.season?.let { BY_SEASON[it.name] ?: error("No theme for season ${it.name}") } ?: PLAIN
        val count = look.countdown ?: return ScreenLook(season)
        val withBalloons = Theme(season.name, season.palette, COUNTDOWN_ORNAMENT, season.edge, season.dots, season.gradient, season.title, season.party)
        return ScreenLook(withBalloons, countdown = count, birthdayDate = today.plusDays(count.toLong()))
    }
}
