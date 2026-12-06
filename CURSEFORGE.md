# RhythmCraft

Interactive rhythm-based minigames (`rhythmcraft`) for core Minecraft progression mechanics on Fabric and NeoForge (`1.21.1` – `26.3`, Java `21` / `25`, Client & Server).

---

<p><img src="https://i.imgur.com/a95OeMy.png" alt="About"></p>

**RhythmCraft** replaces passive RNG interactions with short, BPM-synced rhythm minigames across enchanting, anvil forging, fishing, archaeology, and villager trading. Performance is evaluated on a unified 5-tier scale (`FULL_FAIL`, `FAIL`, `SUCCESS`, `PERFECT`, `FULL_PERFECT`) that directly scales rewards and penalties.

---

<p><img src="https://i.imgur.com/hUmgCjE.png" alt="Features"></p>

- **Three Rhythm Engines:** `Piano` (falling note lanes), `Pulse` (BPM heartbeat ring), and `Catch` (timing bar).
- **Enchanting Table:** Guarantees the selected base enchantment on `FAIL`, adds vanilla bonus rolls on `SUCCESS`/`PERFECT`, and clears item enchantments on `FULL_FAIL`.
- **Anvil Forging:** Integrates `AnvilGuard` warnings for conflicting or downgraded enchantments; consumes XP without merging on `FAIL` and resets target enchantments on `FULL_FAIL`.
- **Fishing & Archaeology:** Preview-driven catch streaks for fishing; empty digs on `FAIL` and temporary sand suffocation, blindness, and inventory shuffle on `FULL_FAIL` in archaeology.
- **Villager Trading & Curing:** Temporary price markups on `FAIL`, emerald discounts on `PERFECT`, and maximum trade discounts when curing zombie villagers.
- **Session Summary:** Displays accuracy, `PERFECT` / `GOOD` / `MISS` breakdown, and item or trade outcomes after each minigame.

---

<p><img src="https://i.imgur.com/piXKIQv.png" alt="Commands"></p>

| Command / File | Access | Description |
| :--- | :--- | :--- |
| `/rhythmcraft` | Operator (`OP 2`) | Reload configuration and inspect active minigame profiles. |
| `config/rhythmcraft.json` | Server / Singleplayer | Configure BPM ranges, hit windows, enabled features, and grade thresholds. |

---

<p><img src="https://i.imgur.com/Z6dUxRR.png" alt="Permissions"></p>

| Node | Default | Description |
| :--- | :--- | :--- |
| `rhythmcraft.play` | `true` (All Players) | Allows triggering rhythm minigames during gameplay interactions. |
| `rhythmcraft.admin` | `OP 2` | Allows reloading configuration and inspecting status via `/rhythmcraft`. |

---

<p><img src="https://i.imgur.com/O3GSUy9.png" alt="Dependencies"></p>

<p>
  <a href="https://www.curseforge.com/minecraft/mc-mods/heynightlib"><img src="https://i.imgur.com/PE97aWD.png" alt="HeyNightLib" width="96" height="96"></a>
</p>

- **HeyNightLib** (`>= 1.0.0`) — [CurseForge](https://www.curseforge.com/minecraft/mc-mods/heynightlib) (Required)
- **Architectury API** (`>= 13.0.0`) — [CurseForge](https://www.curseforge.com/minecraft/mc-mods/architectury-api) (Required)
- **Fabric API** — [CurseForge](https://www.curseforge.com/minecraft/mc-mods/fabric-api) (Required on Fabric)
- **YetAnotherConfigLib (YACL)** — [CurseForge](https://www.curseforge.com/minecraft/mc-mods/yacl) (Optional, Client)