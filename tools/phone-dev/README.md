# phone-dev

A fake PamCal calendar, so the phone page can be tried and tested on a computer. Node 18, no npm packages.

| File | What it is |
|---|---|
| `server.js` | Serves `app/src/main/assets/phone/` and fakes every call, with plans kept in memory. |
| `API.md` | The exact shape of every call and error. The server in the app is built to this. |
| `test.js` | Checks the calls against `API.md`. Takes a base URL. |
| `browser-check.js` | Drives the page in headless Chrome against the fake: add, an offer, More options, edit, erase, a failed call. |

## Try the page

```
node tools/phone-dev/server.js          # http://localhost:8080/
node tools/phone-dev/server.js 9000     # another port
```

Open it in a desktop browser with the phone view on (390 wide), or on a phone on the same network at `http://<computer's address>:8080/`. It starts with sample plans around today; restart it to put them back.

- Type `Bake cookies at 3pm`: a chip appears 300 ms after the last key. `every week`, `for 3 days`, `until Sunday`, `birthday` and `noon` give offers too; `Buy 3 pies` does not. The fake's offers come from a few simple patterns; the real ones come from `PlanParser`, so only the shape matters.
- Fake-only calls for trying failures: `POST /dev/down` `{"down":true}` makes every `/api` call hang up (`false` brings it back), `/dev/delay` `{"ms":2000}` slows calls, `/dev/reset` puts the sample plans back (`{"empty":true}` for none), `GET /dev/state` shows the plans, the clock and the last calls.

## Test the calls

```
node tools/phone-dev/test.js                          # starts the fake on a free port and tests it
node tools/phone-dev/test.js http://192.168.43.1:8080 # tests the real server, from a computer on the PamCal Wi-Fi
```

Prints one line per check and exits 0 when all pass. It writes plans only in March 2031, February 2031, February 2032 and June 2030, and erases them. It sends the computer's clock and zone to `POST /api/time`, so a calendar with the right time is left as it is.

## Check the page in a browser

```
node tools/phone-dev/browser-check.js
node tools/phone-dev/browser-check.js --shot docs/screenshots/phone-editor.png   # also saves the picture
WIDTH=320 HEIGHT=640 node tools/phone-dev/browser-check.js                       # another phone size
```

Uses Chrome at its default Windows path, or `CHROME=<path>`, in a throwaway profile, against its own copy of the fake. Touch is emulated, so it is not an iPhone and not Safari.
