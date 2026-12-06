# RhythmCraft

Server-authoritative rhythm minigames integrated into vanilla Minecraft mechanics (`rhythmcraft`).

- **Minecraft**: `26.2` – `26.3` (Java `25`)
- **Loaders**: Fabric, NeoForge (Architectury)
- **Environment**: Client & Server
- **Localization**: `en_us`, `ru_ru`, `tr_tr`
- **License**: MIT

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/about.png" alt="About" width="260"></p>

RhythmCraft intercepts seven vanilla gameplay actions and evaluates deterministic seeded rhythm charts on the server (`RhythmSessionHub`, `RhythmPattern`). All modes share a unified 5-tier grading scale (`SessionGrade`: `FULL_FAIL`, `FAIL`, `SUCCESS`, `PERFECT`, `FULL_PERFECT`) and emit a post-session HUD card plus a structured chat mini-report summarizing grade, accuracy, `P/G/M` counts, and concrete gameplay outcome.

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/features.png" alt="Features" width="260"></p>

### Grading Scale (`SessionGrade`)

| Grade | Condition |
| :--- | :--- |
| `FULL_FAIL` | `totalMisses > totalHits * 3.0` (e.g., 76+ misses on 25 hits, or 0 hits with misses). |
| `FAIL` | Below `successAccuracyThreshold` without exceeding the `FULL_FAIL` miss ratio. |
| `SUCCESS` | `accuracy >= successAccuracyThreshold`. |
| `PERFECT` | `accuracy >= perfectAccuracyThreshold`. |
| `FULL_PERFECT` | `accuracy >= 95%` with up to 1 missed note (`<20` notes) or 2 missed notes (`>=20` notes), or 0 misses at `>=92%`. |

### Mechanics

| Mechanic | Trigger | Default Mode | Outcome Summary |
| :--- | :--- | :--- | :--- |
| **Fishing** | Reeling in a biting bobber | `PIANO` | Pre-resolves catch category (`FISH` salmon/trout, `TREASURE`, `JUNK`) with HUD preview icon; biome-aware timbres; `FULL_FAIL`/`FAIL` loses catch; `PERFECT`/`FULL_PERFECT` adds bonus treasure roll and XP multiplier. |
| **Forging (Anvil)** | Clicking the Anvil result slot | `PIANO` | Displays `AnvilGuard` enchantment-loss warning banner and result tooltip before launch; `FAIL` spends XP without merging; `FULL_FAIL` spends XP, aborts merge, and clears enchantments on the target item; `SUCCESS`+ discounts XP (25%/30%/60%), preserves anvil, restores durability, and rolls `Unbreaking`/`Mending`. |
| **Enchanting** | Selecting an Enchanting Table slot | `OSU` | `FULL_FAIL` consumes XP/lapis and clears enchantments; `FAIL` applies strictly the single guaranteed slot clue enchantment (zero bonus enchants); `SUCCESS` applies standard vanilla roll; `PERFECT`/`FULL_PERFECT` refunds lapis/levels and adds +1 level or compatible bonus/overcap enchants (up to X). |
| **Brewing** | Right-clicking an active Brewing Stand | `DUEL` | `SUCCESS` completes brew immediately; `PERFECT`/`FULL_PERFECT` upgrades potion duration/amplifier and duplicates output. |
| **Archaeology** | Brushing a suspicious block | `OSU` | `FAIL` crumbles block with no loot; `FULL_FAIL` drops 3 falling sand/gravel blocks above the player, applies 6s `Blindness`, and performs a lossless shuffle of inventory slots `0..35`; `SUCCESS`+ grants clean excavation, bonus rolls, and trophy pool items. |
| **Smelting** | Taking Furnace result output | `PULSE` | `PERFECT`/`FULL_PERFECT` awards bonus smelted items (+1/+2) and bonus XP orbs (+10/+25). |
| **Trading & Zombie Cure** | Taking a Villager trade OR curing a `ZombieVillager` | `CATCH` | `FAIL`/`FULL_FAIL` applies temporary villager price markup (2.5–3 min); `PERFECT`/`FULL_PERFECT` discounts emerald trades, rebates payment (25%/50%), and awards bonus emeralds/XP; `PERFECT`/`FULL_PERFECT` on Zombie Villager curing sets emerald purchase costs to 1 emerald while keeping resource-to-emerald buybacks profitable. |

### Rhythm Modes

| Mode | Controls | Notes |
| :--- | :--- | :--- |
| `PIANO` | `D`, `F`, `J`, `K` (2–6 lanes) | Falling-note highway with tempo shifts, trap pauses, multi-note `PERFECT` chord bursts (`3+` streak), and feedback popups positioned lower in the left free area outside the note lane. |
| `OSU` | Mouse + `LMB`/`RMB` or `Z`/`X` | Flow-linked approach circles with combo groups. |
| `DUEL` | Arrow keys | 4-direction parry arena with feint prompts. |
| `CATCH` | `A`/`D`, Arrows, or Mouse (`+ Shift` dash) | Horizontal drop catcher with dash impulse. |
| `PULSE` | `Space` or `LMB` | Single-button collapsing ring with double-peak BPM heartbeat visuals and double low `note_block.basedrum` cues ahead of each beat. |
| `RANDOM` | Mode-dependent | Randomly selects one of the 5 modes per session. |

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/commands.png" alt="Commands" width="260"></p>

RhythmCraft registers no chat commands. All sessions start from vanilla gameplay interactions; client controls are bound via standard Minecraft Key Binds:

| Keybinding / Action | Default Key | Purpose |
| :--- | :--- | :--- |
| `key.rhythmcraft.lane_1` – `lane_4` | `D`, `F`, `J`, `K` | Piano lane hit inputs |
| `key.rhythmcraft.duel_left` / `up` / `down` / `right` | Arrow keys | Duel Dance directional inputs |
| `key.rhythmcraft.open_config` | `O` | Opens YACL config screen (when YACL is installed) |
| Pulse / osu! / Catch | `Space`, `LMB`/`RMB`, Mouse, `Shift` | Mode-specific hit and movement inputs |

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/permissions.png" alt="Permissions" width="260"></p>

RhythmCraft enforces no custom permission nodes; all gameplay validation runs server-side per player.

| Role | Gameplay Minigames | Client HUD & Keybinds | Server Config (`config/rhythmcraft.json`) |
| :--- | :---: | :---: | :---: |
| `PLAYER` | Allowed | Allowed | Read-only (synced via session start payload) |
| `MEDIA` | Allowed | Allowed | Read-only |
| `MODER` | Allowed | Allowed | Read-only |
| `ADMIN` | Allowed | Allowed | Read-only |
| `OWNER` | Allowed | Allowed | Full file access (server host) |

---

### Configuration

File path: `config/rhythmcraft.json` (also editable in-game via optional YACL screen).

```json
{
  "fishing": {
    "enabled": true,
    "mode": "PIANO",
    "difficulty": "NORMAL",
    "perfectWindowMs": 60.0,
    "goodWindowMs": 135.0,
    "successAccuracyThreshold": 0.55,
    "perfectAccuracyThreshold": 0.90
  },
  "forging": { "enabled": true, "mode": "PIANO", "removeAnvilTooExpensive": true },
  "enchanting": { "enabled": true, "mode": "OSU" },
  "brewing": { "enabled": true, "mode": "DUEL" },
  "archaeology": { "enabled": true, "mode": "OSU" },
  "smelting": { "enabled": true, "mode": "PULSE" },
  "trading": { "enabled": true, "mode": "CATCH" }
}
```

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/dependencies.png" alt="Dependencies" width="260"></p>

<p>
  <a href="https://github.com/Heysh1n/HeyNightLib"><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/icons/HNLib.png" alt="HeyNightLib" width="64" height="64"></a>
</p>

- **Required**: [HeyNightLib](https://github.com/Heysh1n/HeyNightLib) (`>= 1.0.0`)
- **Required**: [Architectury API](https://github.com/architectury/architectury-api) (`>= 13.0.0`)
- **Required (Fabric only)**: [Fabric API](https://github.com/FabricMC/fabric)
- **Optional (Client)**: YetAnotherConfigLib (`yet_another_config_lib_v3`), ModMenu (Fabric)

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/architecture.png" alt="Architecture" width="260"></p>

```text
modules/rhythmcraft/
├── common/src/main/
│   ├── java/com/hs1n/rhythmcraft/
│   │   ├── config/{RhythmConfigOpener, RhythmCraftConfig, YaclConfigScreen}.java
│   │   ├── core/{HitRating, RhythmClient, RhythmDifficulty, RhythmFeatureType, RhythmKeyBindings, RhythmMode, RhythmPattern, RhythmScreenBase, RhythmSessionHub, RhythmSoundPlayer, SessionGrade}.java
│   │   ├── core/{catchgame/CatchScreen, duel/DuelController, duel/DuelScreen, osu/OsuController, osu/OsuScreen, piano/PianoScreen, pulse/PulseScreen}.java
│   │   ├── feature/{archaeology, brewing, enchanting, fishing, forging, smelting, trading}/
│   │   ├── mixin/{AbstractContainerMenuMixin, AnvilMenuMixin, AnvilScreenMixin, AnvilTooltipMixin, BrushableBlockEntityMixin, EnchantmentMenuMixin, EnchantmentMixin, FishingHookMixin, VillagerMixin, ZombieVillagerAccessor, *Accessor}.java
│   │   └── network/{RhythmNetworking, RhythmPayloads}.java
│   └── resources/assets/rhythmcraft/lang/{en_us, ru_ru, tr_tr}.json
├── fabric/
└── neoforge/
```
