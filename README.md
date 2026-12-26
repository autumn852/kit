# Kit

A cozy Android app where taking care of a little fox means taking care of yourself. Log a meal (with a
photo and a Claude estimate, or just one tap), a glass of water, a break or some movement, and your fox
is fed, refreshed, rested and happy too. Gentle by design: the fox can get sleepy or peckish, but never
sick or sad, and nothing you earn is ever taken away.

See [DESIGN.md](DESIGN.md) for the full design.

## Install on a phone

1. Open the latest release on the phone (https://github.com/autumn852/kit/releases/latest) and download
   `kit-0.1.N.apk`.
2. Open the APK. Android asks once to allow installs from that app (Chrome or Files); allow it.
3. Open Kit and follow the welcome questions.

After that, Kit updates itself: it checks this repo's latest release a few times a day and shows "A new
version of Kit is ready" on the Fox tab. Tapping Update downloads it and opens Android's installer (the
first time, Android asks to allow installs from Kit). Data stays.

## Signing

Release builds are signed with a key stored only in GitHub Actions secrets (`KIT_KEYSTORE_BASE64`,
`KIT_KEYSTORE_PASSWORD`, `KIT_KEY_PASSWORD`). `tools/New-KitSigningKey.ps1` creates the key and sets the
secrets. Without them the workflow stops instead of publishing an unsigned or wrongly signed APK.

## Claude key

Photo estimates and onboarding answers typed in her own words use Claude (`claude-sonnet-5-6`, low effort, about 1 US cent
per photo). Create an API key in the Claude Console (https://platform.claude.com) and paste it
in Kit under Settings, Photo estimates, or on the first welcome screen ("Setting this up for someone?").
The key is encrypted with the Android Keystore and never leaves the phone except to call the API.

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
