# checkin-app

A one-screen phone app for logging check-ins (gym, walk, application, learning, PCC, other) to
the daily brief. Install it from Chrome and it opens like any other app.

**App:** https://timefreak7.github.io/checkin-app/

## How it works

Tapping **Log** opens an issue titled `gym 45 min chest` in the private `akuma-briefs` repo. That
repo's `checkin` Action adds the row to `checkin.md` (IST date) and closes the issue. The app
then shows the last 5 rows under **Recent**. There's no server of its own.

This code is public on purpose (GitHub Pages is free only for public repos). It holds nothing
personal: the token and the check-ins never touch this repo.

## Set up on the phone (once)

1. **Make a token** at github.com → Settings → Developer settings → Personal access tokens →
   **Fine-grained tokens** → Generate new token:
   - Repository access: **Only select repositories** → `akuma-briefs`
   - Permissions: **Issues: Read and write**, **Contents: Read-only**. Nothing else.
   - Expiry: up to you (a year is fine). When it expires, the app says "token not accepted".
2. Open the app link in **Chrome** on the phone, paste the token under **Token**, tap **Save**.
3. Chrome ⋮ → **Install app** (or Add to Home screen).

The token stays in the phone's browser storage. **Forget** removes it.

## The Android app (`phone/`)

Replaces the web page once it has run well for a week. Same screen, and it also sends by itself:

- About every hour, and at 6 AM (with up to 3 more tries if there's no internet), it reads `checkin.md` and the file
  `planner-ticks.json` in a folder shared with the planner app. Ticks of finished days that aren't in the log yet go to
  GitHub as one issue. It then writes the log to `checkin-log.json` in the same folder, for the planner to read.
- It reads `gym-budy-ticks.json` from the same folder in the same way (`"app":"gym-budy"`). If both have a gym or walk for a
  day, only Gym Budy's row goes.
- The planner has no internet access and never sees the token.
- The token is kept locked with a key from the phone's own key store. It goes only to api.github.com.
- It refuses a folder that holds the planner's private backup.

`planner-ticks.json`: `{"app":"planner","version":1,"rows":[{"date":"2026-12-28","type":"application","note":"","count":2}]}`

Signing key, once: `scripts\make-keystore.ps1`. Build: `scripts\build-apk.ps1`.

## Notes

- 🎤 uses Chrome's built-in speech recognition (Google's servers, Indian English).
- Needs signal to send. If sending fails, the note stays in the box.
- The date is when you tap Log. To log yesterday, add it on the laptop with the `brief` skill.

## Develop

- Logic self-check: `node test.mjs`
- Android rules self-check: `javac -d out phone/app/src/main/java/com/timefreak7/checkin/Rules.java phone/test/RulesTest.java`,
  then `java -cp out com.timefreak7.checkin.RulesTest`
- Local preview: `python -m http.server 8765`, then open http://127.0.0.1:8765
