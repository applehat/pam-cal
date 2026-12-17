package com.pamcal.ui

import com.pamcal.R

/**
 * Every color, size, face and word from docs/design.md, in one place.
 *
 * Sizes are real pixels on the 1920×1080 glass (1080×1920 hung tall). Never
 * dp or sp: the frame reports a density of 170, which is wrong. Use these
 * numbers as they are, with TypedValue.COMPLEX_UNIT_PX or straight on a Paint.
 *
 * Where docs/design.md gives no number, the value came from the design mock
 * and says "mock" beside it.
 */
object Tokens {

    // ------------------------------------------------------------------ colors

    object Color {
        /** Screen background behind the month. */
        const val PAPER = 0xFFFFF9EC.toInt()
        /** Day boxes, quiet buttons. */
        const val CELL = 0xFFFFFDF6.toInt()
        /** Boxes that belong to the month before or after. */
        const val PAPER_DIM = 0xFFF8EFDA.toInt()
        /** Grid lines, quiet button outlines. */
        const val RULE = 0xFFE6D9BB.toInt()
        /** Main text on paper. */
        const val INK = 0xFF33261A.toInt()
        /** Weekday names, the year, past dates. */
        const val INK_2 = 0xFF77634C.toInt()
        /** Dates outside this month. */
        const val INK_FAINT = 0xFFC2B294.toInt()
        /** Plans on days that are over. */
        const val PAST_PLAN = 0xFF6A5843.toInt()
        /** Today's sun, big date, labels on green, the main button. */
        const val GOLD = 0xFFFFC704.toInt()
        /** Today's box. Never put the gold wordmark or sun on it. */
        const val BUTTER = 0xFFFFEAA3.toInt()
        /** The panel. */
        const val GREEN = 0xFF2C4A2B.toInt()
        /** Save button, selected-day outline, "+2 more". */
        const val GREEN_2 = 0xFF3B6137.toInt()
        /** Lines and outlines on the panel. */
        const val GREEN_LINE = 0xFF55784D.toInt()
        /** Text on green. */
        const val CREAM = 0xFFFFF6DD.toInt()
        /** Second-level text on green. */
        const val SAGE = 0xFFBCCBA8.toInt()
        /** Printed holidays, Erase. */
        const val CLAY = 0xFFB3452B.toInt()
        /** Plan rows on the day panel: cream at 9% over green (0.09 × 255 ≈ 0x17). */
        const val ROW_CARD = 0x17FFF6DD
        /** The band for a plan that runs several days. */
        const val RIBBON = 0xFFD3E2C1.toInt()

        /** Mock: the dotted line between plans in a box. */
        const val PLAN_DIVIDER = 0xFFDCCB9F.toInt()
        /** Mock: dark scrim behind the write sheet, rgba(38, 27, 14, .55). */
        const val SCRIM = 0x8C261B0E.toInt()
        /** Mock: the writing field's fill. */
        const val FIELD = 0xFFFFFFFF.toInt()
        /** Mock: the pale clay outline of the danger pill (Erase). */
        const val DANGER_OUTLINE = 0xFFE3BDB1.toInt()
        /** Mock: a done step on the phone screen, fill and outline. */
        const val STEP_DONE = 0xFFEEF3E4.toInt()
        const val STEP_DONE_OUTLINE = 0xFFB9CFA9.toInt()
        /** Mock: the QR code's dark modules and its white ground. */
        const val QR_DARK = INK
        const val QR_LIGHT = 0xFFFFFFFF.toInt()
    }

    // ------------------------------------------------------------------- type

    /**
     * One text style. [font] is a static face in res/font: every axis of the
     * variable fonts is pinned at cut time (see tools/fonts/cut_instances.py),
     * so nothing here needs fontVariationSettings. [tracking] is in em, the
     * same unit as Paint.letterSpacing. [line] is the line height in px.
     */
    data class Type(
        val font: Int,
        val size: Float,
        val line: Float = size,
        val tracking: Float = 0f,
        val caps: Boolean = false,
    )

    object Font {
        // Fraunces, SOFT 100. "w0" is WONK 0; the rest keep the font's WONK 1,
        // as the mock draws them.
        val MONTH_NAME = R.font.fraunces_700_o96_w0
        val YEAR = R.font.fraunces_400_o56
        val PANEL_WEEKDAY = R.font.fraunces_600_o56
        val SHEET_TITLE = R.font.fraunces_700_o54
        val COMING_UP_DATE = R.font.fraunces_600_o48
        val DATE = R.font.fraunces_600_o36
        val DATE_PAST = R.font.fraunces_500_o36
        val DATE_OTHER_MONTH = R.font.fraunces_400_o36
        val DATE_TODAY = R.font.fraunces_700_o30
        val BIG_DATE = R.font.fraunces_700_o144
        val OPTION_LABEL = R.font.fraunces_600_o36
        val CONNECT_TITLE = R.font.fraunces_700_o76
        val CONNECT_STEP_TITLE = R.font.fraunces_700_o42
        val CONNECT_STEP_NUMBER = R.font.fraunces_700_o44_s0
        // Fraunces italic. The mock sets no SOFT on italics, so they are SOFT 0.
        val HOLIDAY = R.font.fraunces_italic_500_o22
        val PANEL_HOLIDAY = R.font.fraunces_italic_500_o34
        val EMPTY_LINE = R.font.fraunces_italic_400_o36
        // Figtree.
        val TEXT_500 = R.font.figtree_500
        val TEXT_600 = R.font.figtree_600
        val TEXT_700 = R.font.figtree_700
        val TEXT_800 = R.font.figtree_800
    }

    object Text {
        // Month
        val MONTH_NAME = Type(Font.MONTH_NAME, 96f, 96f, tracking = -0.02f)
        val MONTH_NAME_TALL = Type(Font.MONTH_NAME, 92f, 92f, tracking = -0.02f)
        val YEAR = Type(Font.YEAR, 56f, 56f)
        /** Full names wide, three letters tall. */
        val WEEKDAY_HEADER = Type(Font.TEXT_700, 21f, 21f, tracking = 0.09f, caps = true)
        /** Sits in a 46 px row, see [Size.DATE_ROW]. */
        val DATE = Type(Font.DATE, 36f, 36f)
        val DATE_PAST = Type(Font.DATE_PAST, 36f, 36f)
        val DATE_OTHER_MONTH = Type(Font.DATE_OTHER_MONTH, 36f, 36f)
        /** ink on gold, inside today's sun. */
        val DATE_TODAY = Type(Font.DATE_TODAY, 30f, 30f)
        /** The smallest text Pam must read. Do not go below it. */
        val PLAN = Type(Font.TEXT_600, 28f, 32f)
        val PLAN_TALL = Type(Font.TEXT_600, 26f, 30f)
        /** One line wide, wraps tall. */
        val HOLIDAY = Type(Font.HOLIDAY, 22f, 26f)
        val HOLIDAY_TALL = Type(Font.HOLIDAY, 20f, 22f)
        /** A time in a box is Figtree 700 at this share of the plan size, in green-2. */
        const val TIME_IN_BOX_SCALE = 0.86f
        val TIME_IN_BOX = Type(Font.TEXT_700, 28f * TIME_IN_BOX_SCALE, 32f)
        val TIME_IN_BOX_TALL = Type(Font.TEXT_700, 26f * TIME_IN_BOX_SCALE, 30f)
        /** In a 36 px band, see [Size.RIBBON_HEIGHT]. */
        val RIBBON = Type(Font.TEXT_600, 25f, 36f)
        val RIBBON_TALL = Type(Font.TEXT_600, 23f, 36f)
        val MORE = Type(Font.TEXT_700, 22f, 28f)

        // Panel
        val PANEL_LABEL = Type(Font.TEXT_700, 22f, 22f, tracking = 0.16f, caps = true)
        /** Line 0.86. Tracking −0.03em from the mock. */
        val BIG_DATE = Type(Font.BIG_DATE, 168f, 168f * 0.86f, tracking = -0.03f)
        /** Line 1.04 from the mock. */
        val PANEL_WEEKDAY = Type(Font.PANEL_WEEKDAY, 56f, 56f * 1.04f)
        /** One line. Line 1.2 from the mock. */
        val PANEL_MONTH_YEAR = Type(Font.TEXT_500, 30f, 36f)
        val TODAY_PLAN = Type(Font.TEXT_600, 42f, 50f)
        /** On its own line above the plan. Tracking 0.04em from the mock. */
        val TODAY_PLAN_TIME = Type(Font.TEXT_700, 30f, 34f, tracking = 0.04f)
        val EMPTY_LINE = Type(Font.EMPTY_LINE, 36f, 44f)
        /** Mock: a holiday at the top of the Today or day panel, in gold. */
        val PANEL_HOLIDAY = Type(Font.PANEL_HOLIDAY, 34f, 40f)
        /** Tracking 0.12em from the mock. */
        val COMING_UP_WEEKDAY = Type(Font.TEXT_700, 20f, 20f, tracking = 0.12f, caps = true)
        val COMING_UP_DATE = Type(Font.COMING_UP_DATE, 48f, 48f)
        /** Two lines at most. */
        val COMING_UP_TEXT = Type(Font.TEXT_600, 32f, 38f)
        const val COMING_UP_MAX_LINES = 2
        /** The gold dot between one day's plans in Coming up. */
        val COMING_UP_DOT = Type(Font.TEXT_800, 32f, 38f)
        val DAY_ROW = Type(Font.TEXT_600, 38f, 46f)
        /** Mock: the sage line under a day row (time, repeat, run of days). */
        val DAY_ROW_CAPTION = Type(Font.TEXT_600, 24f, 30f)

        // Buttons and the write sheet
        val BUTTON = Type(Font.TEXT_700, 32f, 32f)
        /** "Write a plan". */
        val MAIN_BUTTON = Type(Font.TEXT_700, 36f, 36f)
        val SHEET_TITLE = Type(Font.SHEET_TITLE, 54f, 54f)
        val SHEET_FIELD = Type(Font.TEXT_600, 46f, 56f)
        val OFFER_CHIP = Type(Font.TEXT_700, 30f, 30f)
        /** Mock: the line beside an offer chip. */
        val OFFER_NOTE = Type(Font.TEXT_500, 26f, 26f * 1.2f)
        /** Line 88 wide, so it centers on the pills; line 1 tall (mock). */
        val OPTION_LABEL = Type(Font.OPTION_LABEL, 36f, 88f)
        val OPTION_LABEL_TALL = Type(Font.OPTION_LABEL, 36f, 36f)
        val OPTION_PILL = Type(Font.TEXT_700, 28f, 28f)
        /** Mock: "Every Friday" under the repeat pills. */
        val OPTION_CAPTION = Type(Font.TEXT_500, 28f, 28f * 1.2f)
        /** Mock: the word "Through". */
        val THROUGH = Type(Font.TEXT_500, 30f, 30f)
        /** Mock: the date after "Through". */
        val THROUGH_DATE = Type(Font.TEXT_700, 34f, 34f)
        val PICKER_KEY = Type(Font.TEXT_700, 30f, 30f)

        // Phone screen (mock only)
        val CONNECT_TITLE = Type(Font.CONNECT_TITLE, 76f, 76f)
        val CONNECT_LEAD = Type(Font.TEXT_500, 34f, 34f * 1.3f)
        val CONNECT_STEP_NUMBER = Type(Font.CONNECT_STEP_NUMBER, 44f, 44f)
        val CONNECT_STEP_TITLE = Type(Font.CONNECT_STEP_TITLE, 42f, 42f * 1.1f)
        val CONNECT_STEP_TEXT = Type(Font.TEXT_500, 30f, 30f * 1.3f)
        val CONNECT_KEY = Type(Font.TEXT_500, 26f, 26f * 1.5f)
        /** The Wi‑Fi name, password and address. The mock uses a monospace face, bold. */
        const val CONNECT_VALUE_SIZE = 32f
        const val CONNECT_VALUE_LINE = 32f * 1.25f
        const val CONNECT_VALUE_TRACKING = 0.02f
        val CONNECT_HINT = Type(Font.TEXT_500, 28f, 28f * 1.3f)
    }

    // ------------------------------------------------------------------ sizes

    /** Left, top, right, bottom, the order of Android's setPadding. */
    data class Insets(val left: Int, val top: Int, val right: Int, val bottom: Int)

    object Size {
        // Glass
        const val WIDE_WIDTH = 1920
        const val WIDE_HEIGHT = 1080
        const val TALL_WIDTH = 1080
        const val TALL_HEIGHT = 1920
        /** About 141 px to the inch on this glass. */
        const val PX_PER_INCH = 141

        // Wide hang: two columns
        const val WIDE_MONTH_WIDTH = 1420
        const val WIDE_PANEL_WIDTH = 500
        val WIDE_MONTH_PADDING = Insets(left = 44, top = 26, right = 36, bottom = 32)
        /**
         * 1340 × 856 (docs/design.md says 860; the mock's arithmetic gives 1080 − 26 − 32 − 124 − 42).
         * Inside the 2 px top and left lines, seven columns of 1338 / 7 = 191.14 and rows of
         * 854 / 5 = 170.8 or 854 / 6 = 142.33, each with its own 2 px right and bottom line.
         * MonthView works these out from its size; edges snap to whole pixels as Chrome's do.
         */
        const val WIDE_GRID_WIDTH = 1340
        const val WIDE_GRID_HEIGHT = 856
        const val WIDE_ROW_5 = 170.8f
        const val WIDE_ROW_6 = 142.33f
        val WIDE_BOX_PADDING = Insets(left = 12, top = 6, right = 10, bottom = 6)
        val WIDE_PANEL_PADDING = Insets(left = 40, top = 32, right = 40, bottom = 36)
        const val WIDE_LOGO = 150
        const val WIDE_WORDMARK_HEIGHT = 78

        // Tall hang: two rows
        const val TALL_MONTH_HEIGHT = 1180
        const val TALL_PANEL_HEIGHT = 740
        val TALL_MONTH_PADDING = Insets(left = 32, top = 30, right = 32, bottom = 28)
        /** 1016 × 956: columns of 1014 / 7 = 144.86, rows of 954 / 5 = 190.8 or 954 / 6 = 159. */
        const val TALL_GRID_WIDTH = 1016
        const val TALL_GRID_HEIGHT = 956
        const val TALL_ROW_5 = 190.8f
        const val TALL_ROW_6 = 159f
        val TALL_BOX_PADDING = Insets(left = 9, top = 6, right = 7, bottom = 6)
        val TALL_PANEL_PADDING = Insets(left = 40, top = 36, right = 40, bottom = 36)
        /** Today on the left, Coming up on the right. */
        const val TALL_PANEL_LEFT_COLUMN = 450
        /** Space on each side of the 2 px line between the panel columns. */
        const val TALL_PANEL_COLUMN_GAP = 44
        const val TALL_LOGO = 108
        const val TALL_WORDMARK_HEIGHT = 58

        // Month header and grid
        const val HEADER_HEIGHT = 124
        /** Mock: the gap between header items (name, year, arrows). */
        const val HEADER_GAP = 24
        /** Mock: the year sits this far below the top of the month name. */
        const val YEAR_TOP_OFFSET = 22
        const val ARROW_BUTTON = 88
        const val ARROW_GAP = 24
        /** Mock: the arrow icon inside a round button. */
        const val ROUND_ICON = 38
        const val WEEKDAY_ROW_HEIGHT = 42
        const val WEEKDAY_INSET = 12
        /** Mock. */
        const val WEEKDAY_TOP = 4
        const val GRID_LINE = 2
        const val GRID_CORNER = 18

        // Inside a box
        const val DATE_ROW = 46
        /** 5 px green-2 outline, inside the box. Mock: corner 4. */
        const val SELECTED_OUTLINE = 5
        const val SELECTED_CORNER = 4
        /** Mock: the dotted line between plans, and the space above and below it. */
        const val PLAN_DIVIDER = 2
        const val PLAN_DIVIDER_GAP = 3
        /** Mock: space above "+N more". */
        const val MORE_GAP = 3

        // Today's sun, drawn in code. Do not shrink sun.png for it.
        const val SUN_BOX = 80
        const val SUN_DISC = 46
        const val SUN_RAYS = 12
        const val SUN_RAY_WIDTH = 4
        const val SUN_RAY_LENGTH = 10
        /** Mock: in the 80 box, rays run from 3 to 13 px in from the edge. */
        const val SUN_RAY_INSET = 3
        /** Mock: the sun's 46 px date square sits 6 px in, 4 px lower, 2 px above the rest. */
        const val SUN_DATE_LEFT = 6
        const val SUN_DATE_TOP = 4
        const val SUN_DATE_BOTTOM = 2

        // Ribbons
        const val RIBBON_HEIGHT = 36
        /** Mock: space above and below the band. */
        const val RIBBON_GAP_TOP = 1
        const val RIBBON_GAP_BOTTOM = 5
        /** Mock: text inset on a run-through day; on the first day it is 14. */
        const val RIBBON_TEXT_INSET = 12
        const val RIBBON_TEXT_INSET_TALL = 9
        const val RIBBON_TEXT_INSET_FIRST = 14
        /** Round end on the first and last day. */
        const val RIBBON_END_RADIUS = 18
        const val RIBBONS_PER_BOX = 2

        // Panel spacing
        const val GAP_S = 12
        const val GAP_M = 24
        const val GAP_L = 32
        const val PANEL_LINE = 2
        /** Mock: logo to wordmark. */
        const val BRAND_GAP = 14
        /** Mock: big date to weekday. */
        const val BIG_DATE_GAP = 22
        /** Mock: weekday to "December 2026". */
        const val PANEL_MONTH_YEAR_TOP = 8
        /** Mock: dotted line between Today's plans, and space each side of it. */
        const val TODAY_DIVIDER = 2
        const val TODAY_DIVIDER_GAP = 14
        /** Mock: space under a holiday on the panel. */
        const val PANEL_HOLIDAY_BOTTOM = 10
        /** Mock: the empty line in Coming up sits this far down. */
        const val COMING_UP_EMPTY_TOP = 18
        /** Mock: Coming up row. Date column, gap, padding above and below. */
        const val COMING_UP_DATE_COLUMN = 92
        const val COMING_UP_COLUMN_GAP = 20
        const val COMING_UP_ROW_PADDING = 13
        const val COMING_UP_DATE_TOP = 4
        /** Mock: footer gap between "Use my phone" and Settings. */
        const val FOOTER_GAP = 16
        /** Mock: day panel plan row. */
        const val ROW_CARD_CORNER = 20
        val ROW_CARD_PADDING = Insets(left = 24, top = 18, right = 18, bottom = 18)
        const val ROW_CARD_ICON_COLUMN = 44
        const val ROW_CARD_ICON = 34
        const val ROW_CARD_GAP = 12
        const val ROW_CARD_CAPTION_TOP = 2

        // Buttons
        /** No tap target is smaller on its short side. 0.62 inch. */
        const val TAP_MIN = 88
        const val PILL_HEIGHT = 88
        /** Mock: side padding, icon, icon gap. */
        const val PILL_PADDING = 36
        const val PILL_ICON = 34
        const val PILL_ICON_GAP = 14
        /** Mock: "Use my phone" in the wide footer. */
        const val FOOTER_PILL_PADDING = 20
        const val MAIN_BUTTON_HEIGHT = 96
        /** Quiet, ghost and danger outlines. */
        const val BUTTON_OUTLINE = 3
        /** Mock: Save and Done are wider. */
        const val SAVE_PADDING = 56
        const val DONE_PADDING = 64

        // Logo: sun.png and girl.png stacked, shown in a square of side S
        const val LOGO_SCALE = 2.24f
        const val LOGO_SHIFT_X = -0.05f
        const val LOGO_SHIFT_Y = -0.1125f
        /** Cream disc behind Pam, inset this share of S on each side. */
        const val LOGO_DISC_INSET = 0.1725f

        // Write sheet (mock)
        const val SHEET_CORNER = 28
        val SHEET_PADDING = Insets(left = 44, top = 36, right = 44, bottom = 36)
        const val WIDE_SHEET_LEFT = 310
        const val WIDE_SHEET_TOP = 44
        const val WIDE_SHEET_WIDTH = 1300
        const val WIDE_SHEET_HEIGHT = 552
        const val WIDE_SHEET_HEIGHT_OPEN = 992
        const val TALL_SHEET_LEFT = 40
        const val TALL_SHEET_TOP = 560
        const val TALL_SHEET_WIDTH = 1000
        const val TALL_SHEET_HEIGHT = 640
        const val TALL_SHEET_TOP_OPEN = 150
        const val TALL_SHEET_HEIGHT_OPEN = 1400
        const val FIELD_TOP = 26
        const val FIELD_OUTLINE = 4
        const val FIELD_CORNER = 20
        val FIELD_PADDING = Insets(left = 28, top = 22, right = 28, bottom = 22)
        /** One-line field when More options is open. */
        const val FIELD_ONE_LINE_HEIGHT = 104
        const val FIELD_ONE_LINE_TOP_PADDING = 18
        const val CARET_WIDTH = 4
        const val CARET_HEIGHT = 50
        const val ACTIONS_TOP = 26
        const val ACTIONS_GAP = 18
        // Offer chip
        const val OFFER_TOP = 18
        const val OFFER_GAP = 20
        const val OFFER_CHIP_HEIGHT = 72
        const val OFFER_CHIP_OUTLINE = 3
        const val OFFER_CHIP_PADDING_LEFT = 22
        const val OFFER_CHIP_PADDING_RIGHT = 28
        const val OFFER_CHIP_ICON = 34
        const val OFFER_CHIP_ICON_GAP = 12
        // More options
        const val OPTIONS_TOP = 30
        const val OPTIONS_ROW_GAP = 30
        const val OPTION_LABEL_COLUMN = 160
        const val OPTION_LABEL_GAP = 20
        /** Tall: the label sits above its pills with this gap. */
        const val OPTION_LABEL_GAP_TALL = 12
        const val OPTION_PILL_HEIGHT = 88
        const val OPTION_PILL_PADDING = 20
        const val OPTION_PILL_MIN_WIDTH = 120
        const val OPTION_PILL_GAP = 12
        const val OPTION_CAPTION_TOP = 12
        const val THROUGH_TOP = 16
        const val THROUGH_GAP = 18
        const val THROUGH_DATE_MIN_WIDTH = 380
        // Time picker
        const val PICKER_TOP = 16
        const val PICKER_GROUP_GAP_X = 20
        const val PICKER_GROUP_GAP_Y = 10
        const val PICKER_KEY_GAP = 8
        const val PICKER_KEY_HEIGHT = 88
        const val PICKER_HOUR_WIDTH = 88
        const val PICKER_KEY_WIDTH = 96
        const val PICKER_KEY_CORNER = 16
        const val PICKER_HOUR_COLUMNS = 6
        const val PICKER_MINUTE_COLUMNS = 3

        // Phone screen (mock)
        val CONNECT_PADDING = Insets(left = 64, top = 44, right = 64, bottom = 48)
        const val CONNECT_LEAD_TOP = 16
        const val CONNECT_STEPS_TOP = 36
        const val CONNECT_STEPS_GAP = 40
        const val CONNECT_STEP_CORNER = 28
        const val CONNECT_STEP_OUTLINE = 3
        const val CONNECT_STEP_OUTLINE_ACTIVE = 5
        val CONNECT_STEP_PADDING = Insets(left = 40, top = 36, right = 40, bottom = 36)
        const val CONNECT_STEP_GAP = 36
        /** A step not reached yet is drawn at this opacity. */
        const val CONNECT_STEP_OFF_ALPHA = 0.42f
        const val QR_SIZE = 340
        const val QR_PADDING = 22
        const val QR_CORNER = 16
        const val QR_OUTLINE = 2
        const val CONNECT_STEP_NUMBER = 76
        const val CONNECT_STEP_TITLE_TOP = 20
        const val CONNECT_STEP_TEXT_TOP = 16
        const val CONNECT_KEYS_TOP = 20
        const val CONNECT_FOOTER_TOP = 32
    }

    // ----------------------------------------------------------------- timing

    object Time {
        /** Left alone this long, any screen but the phone screen goes back to rest. */
        const val REST_AFTER_MS = 2 * 60 * 1000L
        /** An open sheet with typed text waits this long instead. */
        const val REST_AFTER_TYPED_MS = 10 * 60 * 1000L
    }

    // ------------------------------------------------------------------ words

    /**
     * Every word on the frame, as written in docs/design.md "Words on screen".
     * Plain words, sentence case, no exclamation marks. Labels marked caps are
     * drawn in capitals by the view; the words here stay as written.
     */
    object Words {
        val MONTHS = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December",
        )
        /** Sunday first, as java.time's DayOfWeek is not. Index by DayOfWeek.value % 7. */
        val WEEKDAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        /** Tall weekday header and Coming up use the first three letters. */
        const val WEEKDAY_SHORT_LENGTH = 3

        // Panel
        const val TODAY_LABEL = "Today"
        const val COMING_UP_LABEL = "Coming up"
        const val NOTHING_TODAY = "Nothing written for today."
        const val NOTHING_AHEAD = "Nothing else written yet. Tap any day to write on it."
        const val NOTHING_ON_DAY = "Nothing written yet."
        /** Between one day's plans in Coming up, in gold. */
        const val COMING_UP_DOT = " · "
        /** Between the parts of a day row's caption: "9:30 AM · Every week". */
        const val CAPTION_SEPARATOR = " · "

        // Buttons
        const val WRITE_A_PLAN = "Write a plan"
        const val USE_MY_PHONE = "Use my phone"
        const val TODAY = "Today"
        const val BACK_TO_TODAY = "Back to today"
        const val SAVE = "Save"
        const val CANCEL = "Cancel"
        const val ERASE = "Erase"
        const val KEEP_IT = "Keep it"
        const val DONE = "Done"

        /** "+2 more". */
        fun more(count: Int) = "+$count more"

        // Write sheet
        const val SHEET_HINT = "Write it the way you would on paper."
        const val MORE_OPTIONS = "More options"
        const val FEWER_OPTIONS = "Fewer options"
        const val TIME = "Time"
        const val NO_TIME = "No time"
        const val PICK_A_TIME = "Pick a time"
        const val DAYS = "Days"
        const val ONE_DAY = "One day"
        const val MORE_THAN_ONE_DAY = "More than one day"
        const val THROUGH = "Through"
        const val REPEATS = "Repeats"
        const val NEVER = "Never"
        const val EVERY_WEEK = "Every week"
        const val EVERY_2_WEEKS = "Every 2 weeks"
        const val EVERY_MONTH = "Every month"
        const val EVERY_YEAR = "Every year"
        /** Picker keys. The minus is U+2212. */
        val PICKER_MINUTES = listOf(":00", ":15", ":30", ":45", "−5", "+5")
        const val AM = "AM"
        const val PM = "PM"

        // What a repeat means, under the pills
        /** "Every Friday". */
        fun everyWeekday(weekday: String) = "Every $weekday"
        /** "Every other Friday". */
        fun everyOtherWeekday(weekday: String) = "Every other $weekday"
        /** "The 18th of every month". [ordinal] is "18th". */
        fun dayOfEveryMonth(ordinal: String) = "The $ordinal of every month"
        /** "Every December 18". */
        fun everyYearOn(month: String, day: Int) = "Every $month $day"
        /** Mock: a ribbon's caption on the day panel, "Through Sunday the 27th". */
        fun throughCaption(weekday: String, ordinal: String) = "Through $weekday the $ordinal"
        /** Mock: the date after "Through", "Sunday, December 27". Also the sheet title. */
        fun longDate(weekday: String, month: String, day: Int) = "$weekday, $month $day"

        // Erase
        const val ERASE_PLAIN_QUESTION = "Erase this plan?"
        const val ERASE_REPEATING_QUESTION = "Erase just this day, or every time?"
        const val JUST_THIS_DAY = "Just this day"
        const val EVERY_TIME = "Every time"

        // Offers
        /** "Set the time to 3:00 PM". */
        fun offerTime(longTime: String) = "Set the time to $longTime"
        /** "Takes “at 3pm” out of the words." */
        fun offerTakesOut(matched: String) = "Takes “$matched” out of the words."
        const val OFFER_EVERY_WEEK = "Repeat every week"
        const val OFFER_EVERY_2_WEEKS = "Repeat every 2 weeks"
        const val OFFER_EVERY_MONTH = "Repeat every month"
        const val OFFER_EVERY_YEAR = "Repeat every year"
        /**
         * A run of days. docs/design.md gives the meaning ("Through the next Sunday")
         * but not the chip's words; this follows the Days row.
         */
        fun offerThrough(longDate: String) = "Through $longDate"

        // Phone screen. "Wi‑Fi" has a non-breaking hyphen (U+2011).
        const val CONNECT_TITLE = "Add plans from your phone"
        const val CONNECT_LEAD =
            "The calendar makes its own little Wi‑Fi just for this. It has no internet, and it turns off when you leave this screen."
        const val CONNECT_STEP1_TITLE = "Point your phone's camera at this square"
        const val CONNECT_STEP1_TEXT = "Tap the message that pops up to join the calendar's own Wi‑Fi."
        const val CONNECT_STEP1_DONE_TITLE = "Phone is connected"
        const val CONNECT_STEP1_DONE_TEXT = "Nice. One more square to go."
        const val CONNECT_STEP2_WAITING_TITLE = "Then this one opens the calendar"
        const val CONNECT_STEP2_WAITING_TEXT = "Waiting for your phone to join…"
        const val CONNECT_STEP2_TITLE = "Now point it at this one"
        const val CONNECT_STEP2_TEXT = "It opens the calendar on your phone. Type there and it shows up here."
        const val CONNECT_WIFI_NAME = "Wi‑Fi name"
        const val CONNECT_PASSWORD = "Password"
        const val CONNECT_TYPE_ADDRESS = "Or type this in the phone's browser"
        const val CONNECT_HINT = "Plans you add from the phone appear on the calendar right away."
    }
}
