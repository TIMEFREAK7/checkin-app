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

## Notes

- 🎤 uses Chrome's built-in speech recognition (Google's servers, Indian English).
- Needs signal to send. If sending fails, the note stays in the box.
- The date is when you tap Log. To log yesterday, add it on the laptop with the `brief` skill.

## Develop

- Logic self-check: `node test.mjs`
- Local preview: `python -m http.server 8765`, then open http://127.0.0.1:8765
