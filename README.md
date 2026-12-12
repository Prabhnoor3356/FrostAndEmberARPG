# Frost & Ember: 3D Arena v2.0

Native Android 2.5D/3D Action RPG built with **libGDX** (OpenGL ES 3D `ModelBatch`, `PerspectiveCamera`, real-time shadow mapping, dynamic `PointLight`s) + a dedicated Java **Multiplayer Arena Server** (`shared`, `core`, `android`, `server`).

## What's New in v2.0 (Build 202 — 1440p / 3D Overhaul)
- **Full 2.5D/3D Real-Time Rendering & 1440p Assets (`1.54 GB` Signed APK, 962 Assets)**:
  - **68 Sculpted & Articulated 3D `.f3d` Models**: Multi-part rigged 3D characters for all **6 Races** (Shark dorsal fin, Warrior horns, Mage crystal wizard hat, Vampire winged collar, Rabbit articulated ears, Angel halo & flapping feathered wings), **15 Non-Gun Weapons & Shields** held directly in hand sockets, **8 Enemy Archetypes**, **12 Towering Story Bosses**, **6 Companion Pets**, plus sculpted 3D dungeon walls, fluted pillars, beveled floor slabs, floor spikes, chests, fountains, shrines, forge, and spinning portal rings.
  - **2048×2048 & 1024×1024 PBR Material Maps**: Diffuse, Specular, and Emissive maps with mipmapping + 2x MSAA hardware anti-aliasing, real-time `DirectionalShadowLight` shadows, and 6 dynamic `PointLight`s per frame.
  - **Native 1440p FreeType Fonts & Ray-Marched Artwork**: Crisp FreeType TrueType-rasterized `.fnt` atlases (`ui_large`, `ui_med`, `ui_small`), `2560×1440` studio biome backdrops, `1440×1440` ray-marched hero/boss/pet portraits, `512×512` VFX bursts & gear icons, and `8` stereo 44.1 kHz WAV soundtracks + `64` stereo SFX.
- **All Core Systems Preserved**: 6 Races, strictly zero guns, Ice-only magic & Physical/Fire melee, 8 Equipment Slots with Set Bonuses & Blue Gems, 3-Hit Combo Finishers & Race Awakening Ultimates, 12-Level Story Campaign, Boss Rush, Endless Abyss, Online Multiplayer PvP with 30s random drops, and Full Graphics/Camera/Audio Settings.

## Build & Run
- **Generate 3D/1440p Assets & Build Signed APK + Server JAR**:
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
