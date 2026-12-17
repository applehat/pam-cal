# Phone calls: the exact shapes

This is the contract between the phone page (`app/src/main/assets/phone/`) and the server on the frame. It fills in what `docs/architecture.md` "Phone calls" leaves open: the JSON that comes back, and every error. The fake server in `server.js` follows it, and `test.js` checks it. The server on the frame is built to this file and must pass `node tools/phone-dev/test.js http://192.168.43.1:8080`.

The paths, methods and request fields in the `docs/architecture.md` table are fixed. Where this file adds a field to a reply, the page reads only the fields written here.

## Rules for all calls

- Plain HTTP on port 8080. No cookies, no sign-in, no CORS headers. The page and the calls are the same origin.
- Every reply to a `/api/` call is JSON with `Content-Type: application/json; charset=utf-8`, and `Cache-Control: no-store`. Send a `Content-Length`. Close the connection after each reply if that is easier: the page does not rely on keep-alive.
- Requests with a body send `Content-Type: application/json`. Bodies are at most 8 KiB. The body is one JSON object. Fields that are not named here are ignored.
- Dates are `YYYY-MM-DD` and must be real days (`2027-02-29` is refused). Years 2000 to 2099 only. A date is the frame's local calendar day. There is no time zone in a date.
- A time is an integer, minutes after midnight, 0 to 1439, or `null` for no time.
- `repeat` is one of `none`, `week`, `2week`, `month`, `year`.
- The page may send a field as `null` or leave it out. For `time` and `endDate` that is the same thing, and for `repeat` it means `none`.
- Text: trimmed by the server. At least one character after trimming, at most 120 characters (count code points, not bytes), no line breaks. The server stores the trimmed text and returns it.
- A plan's **first day** is the `date` it was added with. `PUT` never moves it.
- Errors: see "Errors" below. They are always `{ "error": <code>, "message": <words for the person> }`.
- The page waits 8 seconds for any call. Answer faster than that, or hang up.

### Plan item

Everywhere a plan is returned it has exactly these fields:

```json
{ "id": 12, "text": "Bake cookies", "time": 900, "startDate": "2026-12-18", "endDate": null, "repeat": "none" }
```

| Field | Meaning |
|---|---|
| `id` | The plan's number. An integer, stable until the plan is erased. |
| `text` | The words, trimmed. |
| `time` | Minutes after midnight, or `null`. Always `null` when `endDate` is set. |
| `startDate` | The plan's first day. For a plan that repeats, the day it was first written. |
| `endDate` | `null`, or the last day of a plan that runs more than one day. |
| `repeat` | `none`, `week`, `2week`, `month` or `year`. |

For a plan that repeats, `startDate` and `endDate` are always the first run's. A page showing the plan on a later day is not given that day's own start and end.

### Rules the server enforces on a plan

These come from `docs/architecture.md` "Plans". Anything that breaks one is a `400 bad_request`.

1. `text`: as above.
2. `time`: `null` or an integer from 0 to 1439.
3. `repeat`: one of the five.
4. `endDate`, when not `null`: a real date, 1 to 31 days after the plan's first day.
5. A plan with an `endDate` has `time` `null`, and its `repeat` is `none` or `year`.
6. No end date for a repeat. Repeats go on until the plan is erased.

On `POST`, the first day is `date`. On `PUT`, it is the stored `startDate`.

## `GET /`

The page. `200 text/html`. Also served by plain `GET` from the same folder: `/app.css`, `/app.js`, `/logo.png`, and `/fonts/...`.

- The font files have `[`, `]` and `,` in their names, and the page asks for them percent-encoded: `/fonts/Figtree%5Bwght%5D.ttf`, `/fonts/Fraunces%5BSOFT%2CWONK%2Copsz%2Cwght%5D.ttf`. The server must **decode the path before it looks for the file**.
- Content types: `.html` `text/html; charset=utf-8`, `.css` `text/css; charset=utf-8`, `.js` `application/javascript; charset=utf-8`, `.png` `image/png`, `.ttf` `font/ttf`.
- A path that climbs out of the folder (`..`, encoded or not) is `403` or `404`.
- Anything not found is `404 text/plain`. `HEAD` may be answered like `GET`. Other methods are `405`.
- Anything that is not under `/api/` and not a file is a 404, not the page. There is no client-side routing.

## `GET /api/month?y=2026&m=12`

Everything the page draws for one month, ready to show. The server has already worked out repeats, runs of days and skipped days, so the page does no date arithmetic on plans.

`y` is four digits, 2000 to 2099. `m` is 1 to 12 (a leading zero is fine).

```json
{
  "y": 2026,
  "m": 12,
  "today": "2026-12-15",
  "days": [
    { "date": "2026-12-01", "holiday": null, "items": [] },
    { "date": "2026-12-03", "holiday": null, "items": [
      { "id": 1, "text": "Trash day", "time": null, "startDate": "2026-12-03", "endDate": null, "repeat": "week" }
    ] },
    { "date": "2026-12-24", "holiday": "Christmas Eve", "items": [
      { "id": 9, "text": "Kids visiting", "time": null, "startDate": "2026-12-24", "endDate": "2026-12-27", "repeat": "none" },
      { "id": 1, "text": "Trash day", "time": null, "startDate": "2026-12-03", "endDate": null, "repeat": "week" },
      { "id": 4, "text": "Dr. Lewis", "time": 570, "startDate": "2026-12-24", "endDate": null, "repeat": "none" }
    ] }
  ]
}
```

(The example is cut short. The real reply has one entry per day of the month, 28 to 31, in date order, every day present even when empty.)

| Field | Meaning |
|---|---|
| `y`, `m` | The month asked for, as integers. |
| `today` | The frame's own idea of today, after any `POST /api/time`. A date string, always present. |
| `days[].date` | The day. |
| `days[].holiday` | The printed holiday on that day, as the frame prints it ("Christmas Eve"), or `null`. At most one. Holidays are not plans and cannot be edited. Include them only when the frame's holiday setting is on. |
| `days[].items` | The plans that fall on that day, as plan items. A plan that repeats appears on every day it falls on. A plan that runs several days appears on every one of its days. A day erased with `DELETE ?date=` is left out. |

Order of `items` on a day: plans that run more than one day first, then plans with no time in the order they were written (`position`), then plans with a time, earliest first. Ties keep the order written.

Which days a plan falls on, from `docs/architecture.md` "Plans":

- `none`: its first day through its `endDate`.
- `week`: every 7 days from the first day. `2week`: every 14 days. Nothing before the first day.
- `month`: the same day number each month, from the first day on. A plan on the 29th, 30th or 31st falls on the last day of a shorter month (January 31 gives February 28 in 2027).
- `year`: the same month and day each year, from the first day on. February 29 falls on February 28 in a common year. With an `endDate`, it falls on that many days after each year's start.
- A day skipped by `DELETE ...?date=` is missing for that plan only. The rest remain.

Errors: `400 bad_request` for a missing, malformed or out-of-range `y` or `m`.

## `POST /api/plans`

Request: `{ "date": "2026-12-18", "text": "Bake cookies", "time": 900, "endDate": null, "repeat": "none" }`

`date` is required. `text` is required. The rest may be left out.

Reply `201` with the new plan item:

```json
{ "id": 12, "text": "Bake cookies", "time": 900, "startDate": "2026-12-18", "endDate": null, "repeat": "none" }
```

The new plan goes to the end of the day's written order. Errors: `400 bad_request` for anything in "Rules the server enforces", and for a `date` that is missing, not real, or outside 2000 to 2099.

The month on the frame redraws within two seconds of this reply.

## `PUT /api/plans/{id}`

Request: `{ "text": "Bake cookies and pie", "time": null, "endDate": null, "repeat": "week" }`

This **replaces** `text`, `time`, `endDate` and `repeat`. A field left out means `null` (or `none` for `repeat`), not "keep it". The page always sends all four. The first day does not change, and the change applies to every run of a repeating plan.

Reply `200` with the plan item as it is now. Errors: `404 not_found` if there is no such plan; `400 bad_request` for a rule broken. An `endDate` is counted from the plan's stored first day, not from the day the person happened to tap.

## `DELETE /api/plans/{id}`

Erases the plan, every run of it, and its skipped days. Reply `200`:

```json
{ "ok": true }
```

Errors: `404 not_found` if there is no such plan.

## `DELETE /api/plans/{id}?date=2026-12-18`

Erases just that day of a plan that repeats. The plan stays, and that one day is skipped from now on. Reply `200 {"ok": true}`.

- If the plan does not repeat (`repeat` is `none`), there is no "just this day". The `date` is ignored and the whole plan is erased, same as with no `date`. (A plan of several days that does not repeat is one plan.)
- If the plan repeats but does not fall on that date: `404 not_found`.
- If `date` is not a real `YYYY-MM-DD`: `400 bad_request`.
- Skipping a day that is already skipped: `404 not_found` (it no longer falls there).

## `GET /api/offers?date=2026-12-18&text=Bake%20cookies%20at%203pm`

The offers the frame's `PlanParser` finds in the words. `date` is the plan's first day (the day the sheet belongs to). `text` is the box as typed, URL-encoded, up to 400 characters. Spaces may arrive as `%20` or `+`. Text is not trimmed or changed by the server. An empty `text` is allowed and gives no offers.

```json
{
  "offers": [
    {
      "kind": "time",
      "label": "Set the time to 3:00 PM",
      "chip": "3:00 PM",
      "note": "Takes “at 3pm” out of the words.",
      "set": { "time": 900 },
      "textAfter": "Bake cookies"
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `kind` | `time`, `repeat` or `days`. At most one offer of each kind, so at most three. Order: time, repeat, days. |
| `label` | The words on the chip: "Set the time to 3:00 PM", "Repeat every week", "Through Sunday, December 27". |
| `chip` | What is shown after the offer is taken: "3:00 PM", "Every week", "Through Sunday, December 27". |
| `note` | The line under the chip: `Takes “at 3pm” out of the words.` For birthday and anniversary it is `The words stay.` |
| `set` | What taking it sets. Exactly one key: `{ "time": 900 }`, `{ "repeat": "week" }` or `{ "endDate": "2026-12-27" }`. |
| `textAfter` | The whole text once the matched words are taken out and the leftovers tidied (extra spaces, a dangling "at"). Her capitals and spelling are kept. The same as `text` when the words stay. |

The page takes an offer by setting `set` and putting `textAfter` in the box. It does not repeat any of the parser's work. Nothing here changes a plan. An offer is only ever applied when the person taps it.

Cases, from `docs/design.md` "Reading what she typed":

- `Bake cookies at 3pm` gives one `time` offer, `3:00 PM`, `textAfter` `Bake cookies`. `Bake Cookies at 3pm` gives `Bake Cookies`.
- `Buy 3 pies`, `Bus 12`, `350 degrees`, `Call 555-0142`, `at 14 Elm Street` give `{ "offers": [] }`.
- `Trash day every week` gives a `repeat` offer, `week`. `every Tuesday` on a Friday's plan gives none.
- `Kids visiting until Sunday` on Thursday 2026-12-24 gives a `days` offer, `endDate` `2026-12-27`.
- `Ruthie birthday` gives a `repeat` offer, `year`, and `textAfter` equals the text.

Errors: `400 bad_request` for a `date` that is missing or not real, or `text` missing or over 400 characters. The page hides an offer whose kind is already set, so the server does not need to.

## `POST /api/time`

Request: `{ "epochMs": 1797352800000, "zone": "America/Chicago" }`

`epochMs` is milliseconds since 1970 (the page sends `Date.now()`), between 1.5e12 and 4.1e12. `zone` is an IANA name, as the phone reports it, or `null` if the phone would not say, in which case the frame keeps the zone it has.

If the frame's clock differs from `epochMs` by more than two minutes (120000 ms), the frame sets its own clock from it, and uses `zone` for "today". If `zone` is given and different from the frame's, the frame also takes the zone.

Reply `200`:

```json
{ "ok": true, "changed": true, "today": "2026-12-15" }
```

`changed` is `true` when the clock was set. `today` is the frame's date after the call, the same value the next `GET /api/month` gives. The page sends this once when it opens, before anything else. If it fails, it sends it once more after the first call that works. The frame has no other way to learn the date.

Errors: `400 bad_request` for a missing or non-number `epochMs`, one outside the range, or a `zone` that is not a zone the frame knows.

## `GET /api/ping`

Reply `200`: `{ "ok": true }`. Nothing else happens. The page sends it about once a minute while it is open and on screen (not while the tab is hidden), because the calendar closes its Wi-Fi ten minutes after the last call to it. Requests the calendar answers with its sign-in redirect (any other web site, the phones' internet checks) do not count. So the Wi-Fi stays up while someone has the page open, and closes ten minutes after the page is closed or the phone leaves.

## Errors

Every error is JSON, with a code the page can test and a message it can show to a person as is (plain words, no exclamation marks):

```json
{ "error": "bad_request", "message": "A plan can be 120 letters at most." }
```

| Status | `error` | When |
|---|---|---|
| 400 | `bad_request` | Body is not a JSON object, a field is missing or wrong, a rule is broken. `message` says which, in words for Pam's family. |
| 404 | `not_found` | No such plan, or that plan does not fall on that day, or no such call under `/api/`. |
| 405 | `method_not_allowed` | The path exists, the method does not. Send an `Allow` header if easy. |
| 413 | `too_large` | The body is over 8 KiB. |
| 500 | `server_error` | Something broke on the frame. `message` is plain: "PamCal ran into a problem." |
| 503 | `unavailable` | The database could not be opened. Same shape. |

Other failures are not replies at all: when the connect screen is closed, the server is not listening and the connection is refused. When the frame is off or the phone has left the Wi-Fi, the page's request times out. The page says "The calendar is not answering. Its Wi-Fi may have turned off. On the calendar, tap Use my phone, then tap Try again here." for both; for a save it starts "Not saved yet:" and ends "Your words are kept.", and it keeps whatever the person typed, so Try again saves it once the phone is back on the calendar's Wi-Fi.

Examples of messages the page shows as they are: "Write something first.", "A plan is one line.", "A plan can be 120 letters at most.", "That time is not right.", "A plan can run up to 31 days after its first day.", "A plan of more than one day has no time.", "A plan of more than one day can only repeat every year.", "That plan is not on the calendar any more."

## Order of events when the page opens

1. `GET /` and its files.
2. `POST /api/time` (once; once more after the first successful call if it failed).
3. `GET /api/month` for the month on the phone's clock.
4. As the person types, `GET /api/offers` 300 ms after the last key.
5. Save: `POST /api/plans` or `PUT /api/plans/{id}`, then `GET /api/month` again. Erase: `DELETE`, then `GET /api/month`.
6. While the page is on screen, `GET /api/ping` about once a minute; none while it is hidden, one at once when it shows again.

## Fake-only calls

`server.js` also has `/dev/reset`, `/dev/down`, `/dev/delay` and `/dev/state` for testing the page. The server on the frame must not have them.
