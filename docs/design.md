# Design

The look, the layout and the words of PamCal. The source of truth is the code: `app/src/main/java/com/pamcal/ui/Tokens.kt` holds every color, size and word, and the views in `ui/`, `settings/`, `welcome/` and `net/` draw from it. The pictures in [screenshots/](screenshots/) are rendered from that code by the tests, in both hangs; file names below refer to them.

## Principles

1. **Real size.** Every number is a device pixel on the 1920×1080 glass at 141 pixels per inch (141 px is one inch). 28 px text has capitals about 3.5 mm tall, like neat handwriting on a paper calendar.
2. **Two reading distances.** The month is read standing at the calendar. The green panel is for the doorway: today's date and plans in type three times larger.
3. **The look comes from the logo.** Sun gold, the green of her shirt, cream paper and warm brown ink in place of black. A soft serif for dates and titles, a plain sans for anything she reads or taps.

## Screens

| Pictures | What it shows |
|---|---|
| `wide-home`, `tall-home`, `wide-sixrow`, `wide-empty` | At rest: the month, Today and Coming up |
| `wide-day`, `tall-day` | A tapped day in the panel |
| `wide-write`, `wide-taken`, `wide-time`, `wide-days`, `wide-edit`, `wide-erase` | Writing a plan, an offer taken, More options, editing and erasing |
| `wide-phone-*`, `tall-phone-*` | Use my phone: starting, ready, a phone joined, the fallback network, failed |
| `wide-settings*`, `wide-setdate*`, `wide-confirm-*` | Settings, Set the date, the Restart and Turn off questions |
| `wide-welcome*` | The welcome after a boot, and its "lost track" version |
| `wide-safe*` | The safe screen after a crash loop |
| `wide-<season>`, `wide-<holiday>`, `wide-birthday*` | The seasonal and holiday looks |
| `phone-editor.png` | The phone page, 390 px wide |

**Pop-overs.** Use my phone, Settings, its questions and Set the date are cards over the calendar: the write sheet's dark scrim over the whole glass and one paper card 32 px in from every edge, with 28 px corners and no shadow. Taps on the scrim do nothing (on a question, the scrim is Cancel). They appear and leave in one picture. The welcome is a full, opaque layer.

**Settings** rows, top to bottom: Set the date and time; Week starts on; Printed holidays and Seasonal looks side by side; Coming up shows (1 week, 2 weeks, 1 month, 3 months); How it hangs; Screen brightness (Dimmer, Brighter); At night; Night is from (only when At night is not Stay on); When left alone; Start-up song with Quieter and Louder; More, with Android settings, Restart the calendar and Turn the calendar off; the app version, small. "Back to the calendar" sits top right. The rows scroll under a fixed title, with a scroll bar that never fades. Untouched for two minutes, Settings closes, except while Restart or Turn off is under way.

**Set the date**: month, day, year, hour and minute, each with up and down arrows; AM and PM as two buttons; the whole date written out below; Cancel and Set. It opens on the calendar's best guess of now ([clock.md](clock.md)).

**The welcome**: wide, the panel on the left (760) in the day's look with Pam (340), the wordmark (130), "Welcome to PamCal!" in Fraunces 76 cream and "Your Wi-Fi-free calendar." in Figtree 34 sage; on the paper, "Is this still right?" in Fraunces 76, the date in Figtree 46, the time in Fraunces 120, and a gold "Yes, that's right" beside a quiet "Fix the date and time", both 96 tall. Tall, the panel is 860 on top. How it behaves: [clock.md](clock.md#the-welcome-after-each-boot).

**Use my phone**: two cards with a 340 px QR code each. Card 1 joins the Wi-Fi (`PamCal`, no password); card 2 opens `http://pam.cal`, with the numeric address small underneath ([phone-wifi.md](phone-wifi.md)).

**Seasonal looks.** The look follows today, never the month on screen. A holiday wears its look on the day itself only; Christmas is Eve and Day, New Year's is December 31 and January 1. Every other day wears its season: winter December to February, spring March to May, summer June to August, autumn September to November. On the birthday (March 26) its look outranks every season, and in the seven days before it a countdown shows. The rules are in `core/Seasons.kt`; Seasonal looks Off shows the plain green look every day.

## Colors

| Name | Hex | Used for |
|---|---|---|
| paper | `#FFF9EC` | Screen background behind the month |
| cell | `#FFFDF6` | Day boxes, quiet buttons |
| paper-dim | `#F8EFDA` | Boxes of the month before or after |
| rule | `#E6D9BB` | Grid lines, quiet button outlines |
| ink | `#33261A` | Main text on paper |
| ink-2 | `#77634C` | Weekday names, the year, past dates |
| ink-faint | `#C2B294` | Dates outside this month |
| past-plan | `#6A5843` | Plans on days that are over |
| gold | `#FFC704` | Today's sun, big date, labels on green, the main button |
| butter | `#FFEAA3` | Today's box |
| green | `#2C4A2B` | The panel |
| green-2 | `#3B6137` | Save, selected-day outline, "+2 more" |
| green-line | `#55784D` | Lines and outlines on the panel |
| cream | `#FFF6DD` | Text on green |
| sage | `#BCCBA8` | Second-level text on green |
| clay | `#B3452B` | Printed holidays, Erase |
| row-card | cream at 9% over green | Plan rows on the day panel |
| ribbon | `#D3E2C1` | The band for a plan that runs several days |

These are the plain look; the seasonal looks change them (`ui/Themes.kt`). The gold wordmark and sun only work on green or white, never on butter or gold.

## Type

Two families under the Open Font License, shipped in the APK as fixed files cut with every axis pinned (`app/src/main/res/font/`, [building.md](building.md#fonts)).

- **Fraunces** for titles, dates and holidays. Upright Fraunces has `SOFT` 100; the month name also has `WONK` 0; italics (holidays, the "Nothing written" lines) have `SOFT` 0.
- **Figtree** for everything she reads or taps. (Its zero has no slash, so "9:30" reads right.)

| Role | Family | Weight | Size / line | Notes |
|---|---|---|---|---|
| Month name | Fraunces | 700 | 96 / 96 (tall: 92) | Tracking −0.02em |
| Year | Fraunces | 400 | 56 | ink-2 |
| Weekday header | Figtree | 700 | 21 | Capitals, tracking 0.09em, ink-2. Full names wide, three letters tall. |
| Date in a box | Fraunces | 600 | 36, in a 46 px row | Past: 500, ink-2. Other month: 400, ink-faint. |
| Today's date in its sun | Fraunces | 700 | 30 | ink on gold |
| Plan in a box | Figtree | 600 | 28 / 32 (tall: 26 / 30) | The smallest text she must read. |
| Holiday in a box | Fraunces italic | 500 | 22 / 26 (tall: 20 / 22) | clay. One line wide, wraps tall. |
| Time in a box | Figtree | 700 | 86% of the plan size | green-2. Short: "3pm", "9:30am". |
| Ribbon text | Figtree | 600 | 25, in a 36 px band (tall: 23) | ink |
| "+2 more" | Figtree | 700 | 22 / 28 | green-2 |
| Panel label | Figtree | 700 | 22 | Capitals, tracking 0.16em, gold |
| Panel big date | Fraunces | 700 | 168, line 0.86 | gold |
| Panel weekday | Fraunces | 600 | 56 | cream |
| Panel month and year | Figtree | 500 | 30 | sage, one line |
| Today's plan | Figtree | 600 | 42 / 50 | cream |
| Today's plan, its time | Figtree | 700 | 30 / 34 | gold, on its own line above. Long: "12:30 PM". |
| Empty line | Fraunces italic | 400 | 36 / 44 | sage |
| Coming up: weekday | Figtree | 700 | 20 | Capitals, gold. Also the month under a day in another month (JAN). |
| Coming up: date | Fraunces | 600 | 48 | cream |
| Coming up: text | Figtree | 600 | 32 / 38 | Two lines at most |
| Day panel plan row | Figtree | 600 | 38 / 46 | |
| Button | Figtree | 700 | 32 | Main "Write a plan": 36 |
| Sheet title | Fraunces | 700 | 54 | |
| Sheet field | Figtree | 600 | 46 / 56 | |
| Offer chip | Figtree | 700 | 30, chip 72 tall | butter fill, 3 px gold outline, clock icon |
| Option label | Fraunces | 600 | 36 | Time, Days, Repeats |
| Option pill | Figtree | 700 | 28, pill 88 tall | Chosen: green-2 fill, cream text |
| Time picker key | Figtree | 700 | 30, key 88 tall | Same chosen style |

## Layout

**Wide (1920×1080).** The month is 1420 wide, the panel 500 wide and full height. Month padding 26 top, 36 right, 32 bottom, 44 left: a 124 px header (month name, year, two round 88 px arrows 24 apart, and "Back to today" left of them when another month is shown), a 42 px weekday row, then the grid, 1340 × 856: seven columns of about 191, five rows of about 171 or six of about 142, 2 px lines, 18 px outer corners. A box has padding 6, 10, 6, 12; the date sits in a 46 px row at the top left, a holiday under it, plans in the rest. The panel (padding 32, 40, 36), top to bottom: logo 150 and wordmark 78 tall side by side; "Today"; the big date with weekday and "December 2026" beside it; today's plans with dotted lines between them; a 2 px line; "Coming up", which takes the leftover height; a footer with the "Use my phone" pill and a round Settings button, both 88.

**Tall (1080×1920).** The month is 1180 tall, the panel 740. Month padding 30, 32, 28, 32; the grid is 1016 × 956, columns about 145, five rows about 191 or six about 159. Box padding 6, 7, 6, 9. The panel (padding 36, 40) has two columns, 450 and the rest, split by a 2 px line with 44 px each side: Today on the left, Coming up on the right. Footer: "Use my phone", Settings, then the logo (108) and wordmark (58) at the right.

The wide hang never stacks; the tall hang never goes side by side. The numbers live in `ui/HomeLayout.kt` and `ui/Tokens.kt`.

## Parts

**Today's box.** Butter fill. The date sits in a small sun drawn in code: a gold disc 46 px across with twelve round-ended rays, each 4 × 10, in an 80 px square. (`sun.png` has no ray on its right side, so it is not shrunk for this.)

**Selected box.** A 5 px green-2 outline inside the box. Today keeps its fill and sun when selected.

**Past days.** Date in ink-2, plans in past-plan. Nothing is crossed out or hidden.

**Other-month boxes.** paper-dim fill, faint date, no plans, no tap.

**Times.** A plan has at most a start time; no end time, no alarm. In a box it leads the plan, short and green: "3pm". On the panel it is written out: "3:00 PM".

**Ribbons.** A plan of more than one day is a 36 px band in the ribbon color, under the date and above any holiday, running edge to edge through its boxes with round ends on its first and last day. Its words are on the first day and at the start of each week row. A box shows two ribbons at most.

**Holidays.** Clay italic under the date, from a list built into the app (`core/Holidays.kt`). They are not plans, cannot be edited, and never count toward "+N more". In the wide hang only the birthday may wrap to two lines.

**Buttons.** Every tap target is at least 88 px on its short side. Pills have fully round ends. Gold pill: the one main action ("Write a plan", 96 tall). Green pill: confirm (Save, Done). Quiet pill and round: cell fill, 3 px rule outline (Cancel, arrows). Ghost pill and round: no fill, 3 px green-line outline, cream text, panel only. Danger pill: clay text, pale clay outline (Erase).

**Logo.** `sun.png` and `girl.png` are both 1792×1008 and stack. To show the pair in a square of side S, scale both to 2.24 × S wide and shift them left 0.05 × S and up 0.1125 × S, with a cream disc behind them inset 17.25% on each side so the green does not show through Pam. `wordmark.png` is used as it is.

## Fitting plans in a box

This rule decides whether the month is readable. It is `core/CellFit.kt`.

1. Lay out each plan as wrapped text at the full plan size. Text never shrinks to fit.
2. Ribbons first, then plans with no time in the order written, then timed plans, earliest first, with a dotted line between plans.
3. If they do not all fit, drop whole plans from the end and show "+N more". N counts the dropped plans and any ribbon past the second.
4. If one plan alone is still too tall, cut it to the lines that fit and end it with an ellipsis.
5. Words break only at spaces, unless one word is wider than the box.

A box in a five-row wide month holds three lines, a six-row month two; tall holds four and three.

**Coming up** lists days after today that have a plan, nearest first, as far ahead as Settings, Coming up shows says (7, 14, 30 or 90 days, both ends included; `core/ComingUp.kt`). One row per day, its plans joined with a gold dot, two lines at most. Rows that do not fit whole are left out, with no "+N more". A repeating plan is listed on each of its days in the window, at most 12 rows. A day in another month gets its month under the number (FRI / 8 / JAN), and the year only if more than eleven months away.

## Behavior

- **At rest** the calendar shows the current month, Today and Coming up.
- **Tap a day**: the panel shows that day; the month does not move. The "Today" pill goes back to rest.
- **Arrows**, or a sideways swipe, change the month. Another month shows "Back to today".
- **Write a plan** opens the sheet over a dark scrim with the keyboard. Save needs one character. Cancel and the scrim throw the text away.
- **Offers** appear under the text 300 ms after the last key ("Reading what she typed").
- **More options** hides the keyboard and shows Time, Days and Repeats; "Fewer options" folds them. Tapping the words brings the keyboard back.
- **Time**: "No time" or a time. The picker has hours 1 to 12, minutes :00 :15 :30 :45 with −5 and +5, AM and PM. A new time starts at the next whole hour.
- **Days**: "One day" or "More than one day", which shows "Through" with a date and arrows, from one to 31 days after the plan's day. A plan of more than one day has no time.
- **Repeats**: Never, Every week, Every 2 weeks, Every month, Every year, with a line that says what it means ("Every Friday", "The 18th of every month"). A plan of more than one day can only be Never or Every year. A repeat has no end; to stop it, erase it.
- **Tap a plan row** to edit it in the same sheet, with Erase at the left. Changing a repeating plan changes every one of them.
- **Erase** asks once: "Erase this plan?" (Keep it, Erase), or for a repeating plan "Erase just this day, or every time?" (Keep it, Just this day, Every time).
- **Left alone for two minutes**, the calendar goes back to rest on the current month. An open sheet with typed words waits ten minutes; a pop-over holds the clock until it closes.
- **Screen rest.** Only the calendar rests, after the same two minutes. At night (from the start of Night is from to its end, which may cross midnight) it dims or goes off as At night says. When left alone dims after 15 minutes or an hour, day or night. A touch brings full brightness back at once; if the screen was off, that touch only wakes it. Dim is 12 of 255; Off is a black cover with the light switched off. If the date looks wrong the night rule is skipped. The rule is `core/ScreenRest.kt`.
- **Midnight**: today moves, and the calendar at rest follows into the next month.
- **Motion**: a screen change is one complete picture. No fades, no bounce, no sliding month ([display-flash.md](display-flash.md)).
- **Safe screen** after a crash loop: "Something went wrong." / "Your plans are safe.", with "Try again" and "Restart the calendar" ([crash-recovery.md](crash-recovery.md)).

## Words on screen

Plain words, sentence case, no exclamation marks except "Welcome to PamCal!". The words live in `ui/Tokens.kt`, `settings/Words.kt` and `welcome/Words.kt`.

**Never call it a frame on screen**, or a tablet. To the person using it, it is a calendar: "the calendar" or "PamCal" ("Restart the calendar", "the calendar's own Wi-Fi"). Where "calendar" would mean two things in one sentence, say "PamCal" for the thing on the wall ("Turns PamCal off and on again."). The phone page says "PamCal" or "the calendar on the wall". This covers every screen, the phone page and the phone API's error messages. Say "screen", never "display" or "backlight"; "the calendar's own Wi-Fi", never "hotspot". Code and docs may say frame.

A plan is one line of words with three optional extras: a time, an end day and a repeat. No colors, no categories, no end times, no alarms.

## Reading what she typed

No internet and no language model: a small set of fixed patterns (`core/PlanParser.kt`, cases in `core/src/test/resources/parser-cases.json`), run each time the text changes. It only offers.

- An offer is a chip under the text, "Set the time to 3:00 PM", with a line saying what happens to the words: "Takes “at 3pm” out of the words." The chip for a run of days reads "Through Sunday, December 27"; for a repeat, "Repeat every week".
- One tap takes it: "Bake cookies at 3pm" becomes "Bake cookies" at 3:00 PM. Only the matched words go; capitals and spelling are left alone, and stray spaces and a dangling "at" are tidied. Saved without a tap, the plan is kept as typed.
- A taken offer becomes a small green chip showing what is set; tapping it opens More options.
- At most one offer of each kind. An offer goes when its words go, or when that option is already set.

**Times**

| She types | Offer |
|---|---|
| at 3pm · 3pm · 3 pm · 3p · 3 p.m. | 3:00 PM |
| 3:30pm · at 3:30 · 3:30 | 3:30 PM |
| at 3 · at 3 o'clock | 3:00 PM |
| noon · at noon | 12:00 PM |
| midnight | 12:00 AM |
| at 8 tonight · 8 in the evening | 8:00 PM |
| at 8 in the morning | 8:00 AM |

With no AM or PM, 7 through 11 is morning, and 12 and 1 through 6 are afternoon. The chip shows the guess in full.

No offer for "Buy 3 pies", "Bus 12", "350 degrees", "Call 555-0142" or "at 14 Elm Street". A bare number is never a time. "at" plus a number counts only when the number ends the text or is followed by a comma, a period, or one of: am, pm, o'clock, today, tonight, in the morning, in the afternoon, in the evening.

**Repeats**

| She types | Offer |
|---|---|
| every week · weekly · every Friday (on a Friday's plan) | Repeat every week |
| every other week · every 2 weeks | Repeat every 2 weeks |
| every month · monthly | Repeat every month |
| every year · yearly · annual | Repeat every year |
| birthday · anniversary | Repeat every year; the words stay |

"every Tuesday" on a Friday's plan gets no offer.

**Runs of days**

| She types | Offer |
|---|---|
| for 3 days | Through two days later |
| until Sunday · through Sunday · till Sunday | Through the next Sunday |
| through the 27th · until the 27th | Through the 27th, if after the plan's day |

It never moves a plan to another day: the sheet belongs to the day she tapped, so "tomorrow" and "next Friday" stay as words.

## Phone page

`phone-editor.png`. One long list, a row per day of the month, today in butter. The plus on a row opens a text box and Save in the row, with the same offers and a "More options" link. Tapping a plan edits it; arrows change the month. Same colors and fonts, served by the calendar with the fonts included. When the calendar does not answer a save it says "Not saved yet: the calendar is not answering. Its Wi-Fi may have turned off. On the calendar, tap Use my phone, then tap Try again here. Your words are kept." and keeps the words. It has no Coming up list.

## Checks for a new screen

- At 100% zoom on a desktop monitor a screenshot is larger than life. To judge size, view it 13.6 inches wide, or put it on the calendar.
- No plan text under 26 px. No tap target under 88 px.
- Body text is at least 4.5 to 1 on its background (ink on cell is about 14 to 1, cream on green about 9 to 1, ink-2 on paper about 5 to 1).
- Check August 2026 (six rows) and February 2026 (four rows) in both hangs.
