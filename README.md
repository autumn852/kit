# Kit

A cozy Android app where taking care of a little fox means taking care of yourself. Log a meal (with a
photo and a Claude estimate, or just one tap), a glass of water, a break or some movement, and your fox
is fed, refreshed, rested and happy too. Gentle by design: the fox can get sleepy or peckish, but never
sick or sad, and nothing you earn is ever taken away.

See [DESIGN.md](DESIGN.md) for the full design.

## Install on a phone

1. Open the latest release in this repo on the phone (signed in to GitHub) and download `kit-0.1.N.apk`.
   Or download the `kit-0.1.N` artifact from the latest Actions run and copy the APK over.
2. Open the APK. Android asks to allow installs from that app (Chrome or Files) once; allow it.
3. Open Kit and follow the welcome questions.

New versions install over the old one and keep all data, because every build is signed with the same key
(`app/sideload.keystore`).

## Claude key

Photo estimates and free-text onboarding answers use Claude (`claude-opus-5-6`, low effort, roughly 1 to 2
US cents per photo). Create an API key in the Claude Console (https://platform.claude.com) and paste it
in Kit under Settings, Photo estimates, or on the first welcome screen ("Setting this up for someone?").
The key is encrypted with the Android Keystore and never leaves the phone except to call the API.
Claude Opus 5.6 needs 30-day data retention on the Console account, which is the default.

Without a key everything still works: meals are logged without estimates, and onboarding uses the quick
answers.

## Build locally

Requires JDK 17 and the Android SDK (API 35).

```
./gradlew :core:test :app:assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`.

## Project layout

- `core/`: plain Kotlin, unit tested. Fox engine (needs, moods, warmth), goals, onboarding answer
  reader, Claude client, export format.
- `app/`: Android app. Room database, DataStore settings, encrypted key, Compose UI, the fox drawn in
  Compose Canvas.
