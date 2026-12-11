# Frost & Ember: Prequel Arena v2.0

Native Android Action RPG built with **libGDX** (OpenGL ES) + a dedicated Java **Multiplayer Arena Server** (`shared`, `core`, `android`, `server`).

## What's New in v2.0
- **1,186 UHD Assets (`234 MB` Signed APK)**:
  - `768×768` UHD Race, 12-Boss, and Companion Pet Portraits
  - `384×384` / `512×512` 8-frame animated Race sprites, 12 unique Story Bosses, 8 enemy archetypes, 128 weapon/shield variants, 160 armor/trinket/gear visuals, and 32 8-frame skill/ultimate VFX
  - `8` streamed 44.1 kHz stereo WAV soundtracks + `64` stereo combat SFX
  - Bounded LRU GPU texture streaming (`HdAssetRegistry`) for smooth 60fps performance without OOM
- **3-Hit Combo Finishers & Race Awakening Ultimates**: Build Awakening Gauge (`0–100%`) to unleash *Abyssal Maelstrom*, *Inferno Cataclysm*, *Absolute Permafrost*, *Blood Eclipse*, *Phantom Blitz*, or *Seraphic Judgment*.
- **6 Companion Pets & Blacksmith Enchanting**: Unlock and battle alongside *Frost Wisp*, *Ember Imp*, *Mini Shark*, *Blood Bat*, *Star Bunny*, or *Mini Cherub*, and enchant weapons with *Frostbite*, *Hellfire*, *Vampiric*, *Tempest*, *Fortress*, or *Arcane*.
- **New Modes**: **Boss Rush** (all 12 unique bosses back-to-back) & **Endless Abyss** alongside the **12-Level Story Campaign** and **Online 30s-Drop PvP Arena** (now with killstreak announcements!).
- **Android Crash Diagnostics & Font Fix**: Internal `assets/fonts/` font loading (`Gdx.files.internal`), `extractNativeLibs="true"`, `largeHeap="true"`, and on-screen fatal error reporter in `AndroidLauncher`.

## Build & Run
- **Generate UHD Assets & Build Signed APK + Server JAR**:
  ```bash
  ./scripts/build_apk.sh
  ```
  Outputs:
  - `out/FrostAndEmberARPG-debug.apk`
  - `out/frost-ember-server.jar`
- **Run Dedicated Online Server**:
  ```bash
  java -jar out/frost-ember-server.jar 7777 true
  ```
