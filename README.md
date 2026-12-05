<div align="center">

# RhythmCraft

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%20%E2%80%93%2026.3-62B47A?style=flat-square&logo=minecraft&logoColor=white)](https://www.minecraft.net/)
[![Loaders](https://img.shields.io/badge/Loaders-Fabric%20%7C%20NeoForge-5B7FFF?style=flat-square)](https://architectury.dev/)
[![Version](https://img.shields.io/badge/Version-1.0.0-F59E0B?style=flat-square)]()
[![Side](https://img.shields.io/badge/Side-Client%20%26%20Server-8B5CF6?style=flat-square)]()
[![License](https://img.shields.io/badge/License-MIT-10B981?style=flat-square)](https://opensource.org/licenses/MIT)

*Modular, server-authoritative rhythm minigames woven into everyday Minecraft mechanics.*

</div>

---

## Overview

- **7 integrated gameplay modules** — Fishing, Anvil Forging, Enchanting, Brewing, Archaeology, Furnace Smelting, and Villager Trading — each independently toggleable and configurable.
- **5 distinct rhythm minigame modes** (`Piano`, `osu! Circles`, `Duel Dance`, `Rhythm Catch`, `Pulse Ring`) plus a `Random` selector.
- **Server-authoritative chart generation & scoring** (`RhythmSessionHub`, `RhythmPattern`) using seeded deterministic charts, server-side timing validation, anti-cheat elapsed-time checks, and graceful fallback when a client lacks the mod channel.
- **3 difficulty presets** (`Easy`, `Normal`, `Hard`) scaling BPM, note density, hit windows, tempo shifts, and trap pauses.
- **Reward progression** across 4 outcomes (`FAIL`, `SUCCESS`, `PERFECT`, `FULL_PERFECT`), including bonus loot rolls, XP discounts, overcap enchantments (with Roman numerals VI–X), instant brewing, upgraded potions, and trade rebates.
- **In-game configuration UI** via optional **YetAnotherConfigLib (YACL)** (hotkey `O`, ModMenu on Fabric, or NeoForge Mods screen) and localization in **English** (`en_us`), **Russian** (`ru_ru`), and **Turkish** (`tr_tr`).

---

## Features & Rhythm Modes

### Integrated Minecraft Mechanics

| Mechanic | Feature Class | Default Mode | Trigger | Rewards on Success / Perfect / Full Perfect |
| :--- | :--- | :--- | :--- | :--- |
| **Fishing** | `FishingSessionManager`, `FishingLoot` | `PIANO` | Reeling in a biting bobber (or optional auto-start on bite) | 4 loot tiers (`Junk`, `Common Fish`, `Treasure`, `Rare`), biome-aware note-block timbres (`ocean`, `river`, `swamp`, `warm_water`, `cave`), combo XP multiplier, Perfect bonus treasure roll, server-side sounds & particles |
| **Forging (Anvil)** | `ForgingFeature` | `PIANO` | Clicking the Anvil result slot | XP cost discounts (25% / 30% / 60%), anvil preservation on Success, optional removal of the 39-level "Too Expensive!" cap, extra durability restore, bonus `Unbreaking I–III` / `Mending` chance |
| **Enchanting** | `EnchantingFeature` | `OSU` | Clicking an Enchanting Table option | Lapis refund (50% Success / 100% Perfect), level refund on Success, +1 enchantment level boost or compatible bonus enchantment, optional overcap enchantments up to level X |
| **Brewing** | `BrewingFeature` | `DUEL` | Right-clicking an active Brewing Stand (empty hand or sneaking) | Instant brew completion on Success, upgraded potion duration/amplifier on Perfect/Full Perfect, bonus potion duplication |
| **Archaeology** | `ArchaeologyFeature` | `OSU` | Brushing a suspicious block (`BrushableBlockEntity`) | Instant clean excavation, extra rare loot rolls, bonus archaeological drop + configurable `valuableTrophyPool` treasures |
| **Smelting (Furnace)** | `SmeltingFeature` | `PULSE` | Taking smelted items from a Furnace result slot | Bonus smelted items (+1 / +2) and bonus experience orbs (+10 / +25 XP) on Perfect / Full Perfect |
| **Trading (Villager)** | `TradingFeature` | `CATCH` | Taking the output from a Villager trade slot | Primary payment rebate (25% / 50%), bonus emeralds (+1 / +2), and bonus XP (+8 / +20) on Perfect / Full Perfect |

### Playable Rhythm Modes

| Mode ID | Screen / Controller | Controls | Gameplay Description |
| :--- | :--- | :--- | :--- |
| `piano` | `PianoScreen` | `D`, `F`, `J`, `K` (2–6 configurable lanes) | Vertical falling-note highway with beat markers, tempo shifts, and trap pauses |
| `osu` | `OsuScreen`, `OsuController` | Mouse hover + `LMB`/`RMB` or `Z` / `X` | Flow-linked approach circles with combo groups and hit bursts |
| `duel` | `DuelScreen`, `DuelController` | `←`, `↑`, `↓`, `→` (customizable) | 4-direction directional parry arena with feint attacks (`X = Feint`, hold!) and streak counters |
| `catch` | `CatchScreen` | `A`/`D`, `←`/`→`, or Mouse (`+ Shift` dash) | Catch falling rhythm drops across a horizontal lane with dash bursts |
| `pulse` | `PulseScreen` | `Space` or `LMB` | Single-button timing ring synced to collapsing beat shockwaves |
| `random` | `RhythmMode.resolvePlayable` | Mode-dependent | Randomly selects one of the 5 playable modes per session |

### Keybindings & Network Payloads

| Keybinding / Payload | Identifier | Purpose |
| :--- | :--- | :--- |
| Lanes 1–4 | `key.rhythmcraft.lane_1` … `lane_4` (`D`, `F`, `J`, `K`) | Piano lane hits |
| Duel Directions | `key.rhythmcraft.duel_left` / `up` / `down` / `right` (Arrows) | Duel Dance directional parries |
| Open Settings | `key.rhythmcraft.open_config` (`O`) | Opens YACL configuration screen when no GUI is open |
| S2C Payloads | `rhythmcraft:session_start`, `session_abort_s2c`, `session_result` | Server-to-client session chart seed, abort notifications, and scored results |
| C2S Payloads | `rhythmcraft:session_finish`, `session_abort_c2s` | Client-to-server recorded `NoteInput` list and manual abort packets |

---

## Installation & Build

### Requirements

- **Java**: `21+` (Minecraft `1.21.x`) / `25` (Minecraft `26.x`)
- **Required Dependencies**: `heynightlib` (`>= 1.0.0`), Architectury API (`>= 13.0.0`), Fabric API (on Fabric)
- **Optional Client Dependencies**: YetAnotherConfigLib (`yet_another_config_lib_v3`) for the in-game config screen, ModMenu (Fabric)
- **Optional Mod Compatibility**: `life_xp_challenge` (recognizes `life_bottle`, `dynamic_xp_bottle`, `shield_core` as `RARE` fishing tier)

### Building from Source

```bash
# Build RhythmCraft (and HeyNightLib) for Minecraft 26.2
./gradlew build -Pmc=26.2

# Build only RhythmCraft for a specific version profile
./gradlew :modules:rhythmcraft:build -Pmc=26.2
```

Compiled release JARs are copied automatically to `releases/rhythmcraft/`.

### Configuration Paths

```text
config/
└── rhythmcraft.json   # Per-module enable flags, mode, difficulty, hit windows, BPM/timbres, rewards, and fishing tier profiles
```

---

## Architecture

```text
modules/rhythmcraft/
├── common/
│   ├── build.gradle
│   └── src/main/
│       ├── java/com/hs1n/rhythmcraft/
│       │   ├── Rhythmcraft.java
│       │   ├── config/
│       │   │   ├── RhythmConfigOpener.java
│       │   │   ├── RhythmCraftConfig.java
│       │   │   └── YaclConfigScreen.java
│       │   ├── core/
│       │   │   ├── HitRating.java
│       │   │   ├── RhythmClient.java
│       │   │   ├── RhythmDifficulty.java
│       │   │   ├── RhythmFeatureType.java
│       │   │   ├── RhythmKeyBindings.java
│       │   │   ├── RhythmMode.java
│       │   │   ├── RhythmPattern.java
│       │   │   ├── RhythmScreenBase.java
│       │   │   ├── RhythmSessionHub.java
│       │   │   ├── RhythmSoundPlayer.java
│       │   │   ├── catchgame/CatchScreen.java
│       │   │   ├── duel/{DuelController.java, DuelScreen.java}
│       │   │   ├── osu/{OsuController.java, OsuScreen.java}
│       │   │   ├── piano/PianoScreen.java
│       │   │   └── pulse/PulseScreen.java
│       │   ├── feature/
│       │   │   ├── archaeology/ArchaeologyFeature.java
│       │   │   ├── brewing/BrewingFeature.java
│       │   │   ├── enchanting/EnchantingFeature.java
│       │   │   ├── fishing/{FishingLoot.java, FishingSession.java, FishingSessionManager.java, FishingTier.java}
│       │   │   ├── forging/ForgingFeature.java
│       │   │   ├── smelting/SmeltingFeature.java
│       │   │   └── trading/TradingFeature.java
│       │   ├── mixin/
│       │   │   ├── AbstractContainerMenuMixin.java
│       │   │   ├── AnvilMenuMixin.java
│       │   │   ├── AnvilScreenMixin.java          # Client-only mixin
│       │   │   ├── BrushableBlockEntityMixin.java
│       │   │   ├── EnchantmentMenuMixin.java
│       │   │   ├── EnchantmentMixin.java
│       │   │   ├── FishingHookMixin.java
│       │   │   └── *Accessor.java                 # Container/BlockEntity accessors
│       │   └── network/
│       │       ├── RhythmNetworking.java
│       │       └── RhythmPayloads.java
│       └── resources/
│           ├── rhythmcraft.mixins.json
│           └── assets/rhythmcraft/lang/{en_us.json, ru_ru.json, tr_tr.json}
├── fabric/
│   ├── build.gradle
│   └── src/main/
│       ├── java/com/hs1n/rhythmcraft/fabric/
│       │   ├── RhythmcraftFabric.java
│       │   ├── RhythmcraftFabricClient.java
│       │   └── RhythmcraftModMenu.java
│       └── resources/fabric.mod.json
└── neoforge/
    ├── build.gradle
    └── src/main/
        ├── java/com/hs1n/rhythmcraft/neoforge/
        │   ├── RhythmcraftNeoForge.java
        │   └── RhythmcraftNeoForgeClient.java
        └── resources/META-INF/neoforge.mods.toml
```

---

## License

Licensed under the **MIT License**.
