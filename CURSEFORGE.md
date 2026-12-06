# RhythmCraft

Server-authoritative rhythm minigames integrated into vanilla Minecraft mechanics (`rhythmcraft`, Fabric & NeoForge, Client & Server, `en_us` / `ru_ru` / `tr_tr`).

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/about.png" alt="About" width="260"></p>

RhythmCraft replaces or augments seven vanilla actions with deterministic server-verified rhythm sessions. Every mechanic shares a unified 5-tier grade (`FULL_FAIL`, `FAIL`, `SUCCESS`, `PERFECT`, `FULL_PERFECT`) evaluated from HUD accuracy and outputs a post-session summary card plus a concise chat mini-report.

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/features.png" alt="Features" width="260"></p>

### Grading Scale (`SessionGrade`)

| Grade | Condition |
| :--- | :--- |
| `FULL_FAIL` | `totalMisses > totalHits * 3.0` (e.g., 76+ misses on 25 hits, or 0 hits with misses). |
| `FAIL` | Below `successAccuracyThreshold` without exceeding the `FULL_FAIL` ratio. |
| `SUCCESS` | `accuracy >= successAccuracyThreshold`. |
| `PERFECT` | `accuracy >= perfectAccuracyThreshold`. |
| `FULL_PERFECT` | `accuracy >= 95%` with up to 1–2 forgiven misses, or 0 misses at `>=92%`. |

### Mechanics

| Mechanic | Trigger | Default Mode | Outcomes |
| :--- | :--- | :--- | :--- |
| **Fishing** | Reeling in a biting bobber | `PIANO` | Pre-resolved catch category preview (`FISH`, `TREASURE`, `JUNK`), biome-aware timbres, combo XP multiplier, bonus treasure roll on `PERFECT`+. |
| **Forging (Anvil)** | Clicking Anvil result slot | `PIANO` | Pre-merge `AnvilGuard` enchantment-loss warning banner and result tooltip; `FAIL` spends XP without merging; `FULL_FAIL` spends XP, cancels merge, and wipes target enchantments; `SUCCESS`+ discounts XP (25%/30%/60%), preserves anvil, and restores durability. |
| **Enchanting** | Selecting an Enchanting Table option | `OSU` | `FULL_FAIL` consumes XP/lapis and wipes enchantments; `FAIL` applies strictly the single guaranteed slot clue enchantment (zero bonus enchants); `SUCCESS` applies vanilla roll; `PERFECT`+ refunds lapis/levels and boosts/adds enchants. |
| **Brewing** | Right-clicking an active Brewing Stand | `DUEL` | Instant brew on `SUCCESS`; upgraded duration/amplifier and bonus duplication on `PERFECT`+. |
| **Archaeology** | Brushing a suspicious block | `OSU` | `FAIL` crumbles block with no loot; `FULL_FAIL` drops 3 sand/gravel blocks overhead, applies 6s `Blindness`, and losslessly shuffles inventory slots `0..35`; `SUCCESS`+ yields clean excavation and bonus rolls. |
| **Smelting** | Taking Furnace result output | `PULSE` | Bonus smelted items (+1/+2) and XP (+10/+25) on `PERFECT`/`FULL_PERFECT`. |
| **Trading & Zombie Cure** | Taking a Villager trade OR curing a `ZombieVillager` | `CATCH` | `FAIL`/`FULL_FAIL` applies temporary markup (2.5–3 min); `PERFECT`+ discounts emerald trades and rebates payments; `PERFECT`+ on Zombie Villager curing drops emerald purchase costs to 1 emerald while keeping resource buybacks profitable. |

### Rhythm Modes

- **Piano (`PIANO`)**: Falling-note lanes (`D`, `F`, `J`, `K`), tempo shifts, `3+` streak polyphonic chords, feedback popups placed in the lower-left free zone outside the note highway.
- **osu! (`OSU`)**: Flow-linked approach circles (`LMB`/`RMB` or `Z`/`X`).
- **Duel Dance (`DUEL`)**: 4-direction parry arena (Arrow keys) with feint prompts.
- **Rhythm Catch (`CATCH`)**: Horizontal drop catcher (`A`/`D`, Arrows, Mouse + `Shift` dash).
- **Pulse (`PULSE`)**: Single-button collapsing ring (`Space` / `LMB`) with double-peak BPM heartbeat visuals and double low `note_block.basedrum` cues.

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/commands.png" alt="Commands" width="260"></p>

No slash commands are registered. All minigames trigger automatically on gameplay actions; keybinds are configured in Minecraft Controls (`D/F/J/K`, Arrow keys, `Space`/`LMB`, `O` for YACL config).

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/permissions.png" alt="Permissions" width="260"></p>

| Role | Gameplay Minigames | Client HUD & Keybinds | Server Config (`config/rhythmcraft.json`) |
| :--- | :---: | :---: | :---: |
| `PLAYER` | Allowed | Allowed | Read-only |
| `MEDIA` | Allowed | Allowed | Read-only |
| `MODER` | Allowed | Allowed | Read-only |
| `ADMIN` | Allowed | Allowed | Read-only |
| `OWNER` | Allowed | Allowed | Full file access (server host) |

---

### Configuration

`config/rhythmcraft.json` controls per-mechanic `enabled`, `mode`, `difficulty`, timing windows (`perfectWindowMs`, `goodWindowMs`), accuracy thresholds, fishing tiers/timbres, anvil cap removal (`removeAnvilTooExpensive`), and enchanting overcap limits.

---

<p><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/banners/dependencies.png" alt="Dependencies" width="260"></p>

<p>
  <a href="https://www.curseforge.com/minecraft/mc-mods/heynightlib"><img src="https://raw.githubusercontent.com/Heysh1n/heynight-mods/main/docs/icons/HNLib.png" alt="HeyNightLib" width="64" height="64"></a>
</p>

- **Required**: [HeyNightLib](https://www.curseforge.com/minecraft/mc-mods/heynightlib) (`>= 1.0.0`)
- **Required**: [Architectury API](https://www.curseforge.com/minecraft/mc-mods/architectury-api) (`>= 13.0.0`)
- **Required (Fabric only)**: [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api)
- **Optional (Client)**: [YetAnotherConfigLib (YACL)](https://www.curseforge.com/minecraft/mc-mods/yacl)
