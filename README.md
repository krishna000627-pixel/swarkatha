# SwarKatha

Hindi audiobook player for Divya Amar Academy that narrates chapters on-device with Android's built-in text-to-speech — no server voices, no streaming. Kotlin + Jetpack Compose (`com.krishna.swarkatha`, min SDK 26).

## Features

- **Multi-voice TTS** — separate voice, speech rate and pitch for Narrator (`N:`), Male (`M:`) and Female (`F:`) lines, with a "Test 3" button to hear all three before you settle.
- **Read-along transcript** — the current line is highlighted as it is spoken; tap any line to jump there.
- **BGM moods** — `calm.mp3`, `tense.mp3` and `battle.mp3` loop automatically per segment, with SoundPool SFX cues (`thunder`, `sword_clash`, `bell`, `chime`, `door_slam`, `heavy_impact`, `whoosh`).
- **Dark player UI** — obsidian background, amber accents, animated waveform bars while playing.
- **Usable on a low-end phone** — it runs comfortably on 4 GB RAM devices (tested on a Moto G35) because the voices are Android's own offline TTS engine, not audio files.

## Chapter packs

A chapter is a `ch_XXX.json` manifest. Each line is tagged `N:`, `M:` or `F:` to choose which voice speaks it, and segments can carry a mood for the background music.

- Bundled examples: `ch_242.json` and `ch_243.json`.
- Tap **Import** to load more `ch_XXX.json` files, or the full `Divya_Amar_v10_Starter_Kit.zip`. Imported packs are copied into app storage and persist between launches — the player does not need the original files afterwards.

## First-time voice tip

For multiple Hindi voices, install the offline voice pack once:

**Settings → System → Languages → Text-to-speech output → Speech Services by Google → Install Hindi (India)** (`hi-IN`).

Without it Android usually offers only one generic voice, and the narrator/male/female separation has nothing to separate.

## Permissions

Deliberately few: foreground-service media playback (so narration keeps playing with the screen off), notifications, wake lock, and a request to ignore battery optimisation. No network permission is declared — importing a pack is a local file pick, and playback never leaves the phone.

## Build

Android Studio (Koala/Ladybug or newer), AGP 8.7.3, Kotlin 2.0.21, `compileSdk`/`targetSdk` 35, `minSdk` 26, JDK 17. There is no committed Gradle wrapper script; run `gradle wrapper` once locally if you want one.

CI (`.github/workflows/build.yml`) builds the signed release APK on pushes to `main` and on manual dispatch. Unlike some of my other projects it **fails hard if the `KEYSTORE_BASE64` secret is missing** — the same `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` secrets complete the signing — and publishes the APK as a `build-<run number>` GitHub Release.

## Project layout

```
app/src/main/java/com/krishna/swarkatha/
  audio/   MultiVoiceTtsEngine, BgmSfxEngine, playback service/runtime
  data/    Chapter manifest models, repository and import tools, prefs
  ui/      Library, novel details, player, reader, settings, glossary
```

Personal/educational project for Divya Amar Academy chapters. If the voices sound like one person, it is the Hindi voice pack missing (see above), not the app.
