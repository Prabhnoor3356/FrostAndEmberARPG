# Frost & Ember: Prequel Arena

Native Android Action RPG built with **libGDX** (OpenGL ES) + a dedicated Java **Multiplayer Arena Server** (`shared`, `core`, `android`, `server`). Zero external art/audio files or HTML/WebView — all pixel sprites, UI panels, and sound effects are synthesized procedurally in memory.

## Features
- **3-Option Starting Menu**: Single Player, Multiplayer, Settings
- **6 Playable Races**:
  - **Shark** (*Defence* — high Armor, HP, Shield Block, Tidal slams)
  - **Warrior** (*Attack* — Battle Rage, Physical & Fire Melee slashes)
  - **Mage** (*Magic* — strictly **Ice Magic**, Frost Volley, Glacial Lance, Cryo Nova, Blizzard)
  - **Vampire** (*Life Steal* — Blood Siphon, Crimson Fang, Frost-Blood arts)
  - **Rabbit** (*Speed* — Flash Step, Rapid Flurry, Cyclone Kick, Hyper Overdrive)
  - **Angel** (*Flying / Recovery* — glides safely over floor spikes & lava hazards, HP/Mana regen, Grace Revive)
- **Hybrid Rune Fusion & Race Skill Trees**: Upgrade 4 Active Skills + 3 Passives per race, allocate Stat Points, and unlock/fuse any secondary Race Soul Rune (15 prestige Hybrid titles).
- **8 Equipment Slots & Set Bonuses**: Weapon, Shield, Helmet, Chestplate, Leggings, Boots, Trinket, Gear across 6 Rarity tiers + 2pc/3pc Set Bonuses + Blacksmith `+1..+10` upgrades using **Blue Gems**.
- **Single Player (Town Hub & 12 Story Levels)**: Walkable Town Hub (Forge, Rune Altar, Gem Shop, Training Dummy, Story Portal) + 12 escalating dungeons across 4 biomes with telegraphed Boss AoEs.
- **Online Multiplayer PvP (30s Random Weapon Drops)**: Authoritative `ArenaServer` generating random seeded arena maps, spawning random non-gun Weapon/Shield drops every 30 seconds, plus AI bot backfill and 1-tap Host Local/LAN Server from Android.

## Build & Run
- **Build Signed Android APK & Server JAR**:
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
