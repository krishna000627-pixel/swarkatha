# SwarKatha v1 (Divya Amar Academy Edition) (Kotlin + Jetpack Compose)

On-device multi-voice Hindi TTS audiobook player for **Divya Amar Academy** (`ch_XXX.json` manifests with `N:` / `M:` / `F:` tags, looping BGM moods, and SoundPool SFX cues).

## Features
- **Dribbble-inspired Dark Mode UI**: Obsidian canvas (`#050211`), warm orange/amber accents (`#F97316` / `#FBBF24`), glowing medallion player, animated waveform bars, and live synced read-along transcript (tap any line to jump).
- **Multi-Voice On-Device TTS**: Separate Android `TextToSpeech` voice picker, speech rate, and pitch sliders for **Narrator (`N:`)**, **Male (`M:`)**, and **Female (`F:`)** with a **"Test 3"** button.
- **BGM & SFX Engine**: Loops `calm.mp3`, `tense.mp3`, and `battle.mp3` automatically per segment + fires `sfx/*.wav` cues (`thunder`, `sword_clash`, `bell`, `chime`, `door_slam`, `heavy_impact`, `whoosh`) via `SoundPool`.
- **Import Any Chapter Pack**: Works out of the box with bundled `ch_242.json` and `ch_243.json`. Tap **Import** to load multiple `ch_XXX.json` files or the full `Divya_Amar_v10_Starter_Kit.zip` — imported chapters persist inside app storage.

## How to Build in Android Studio
1. Extract this ZIP and open the `DivyaAmarPlayer` folder in **Android Studio** (Koala / Ladybug or newer).
2. Wait for Gradle Sync to finish (uses AGP `8.7.3`, Kotlin `2.0.21`, Compose BOM `2024.12.01`, `minSdk 24`, `targetSdk 35`).
3. Run on your phone (works smoothly on 4 GB RAM devices like Moto G35 since it uses Android's built-in TTS engine).

## First-Time Voice Tip
On your phone: **Settings → System → Languages → Text-to-speech output → Speech Services by Google → Install Hindi (India)** for multiple offline `hi-IN` voices.
