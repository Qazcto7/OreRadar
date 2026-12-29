![OreRadar Banner](curseforge/oreradar-banner.png)

# OreRadar

**OreRadar** is a lightweight, 100% **client-side** Fabric mod for **Minecraft 26.4 & 26.4.1** that scans nearby chunks for ores and prints their counts, distances, relative directions, and clickable coordinates locally in your chat — visible **only to you**.

> **Downloads:** Official release `.jar` files are distributed exclusively on **CurseForge** — no prebuilt binaries or releases are hosted on GitHub.

---

## Features

- **100% Client-Side & Zero Mixins:** Works in both **Singleplayer** and **Multiplayer** without requiring anything installed on the server and without conflicting with ESP/HUD or performance mods (`Sodium`, `Lithium`, `DiamondFinder`, etc.).
- **Private Local Chat Output:** Messages are sent directly to your client chat HUD (`addClientSystemMessage`), never transmitted over the network and invisible to other players.
- **Direct Single-Ore & Abbreviation Shorthand:** Type `/oreradar Netherite`, `/oreradar neth`, `/oreradar deb`, `/oreradar dia`, or `/oreradar elmas` to list **only** that ore's total count and up to 5–10 nearest clickable coordinates — supports English & Turkish names, diacritics, and unambiguous prefixes.
- **Relative Direction & Elevation:** Shows compass bearing and vertical offset next to distances (e.g., `20.9m (↓20 NW)`), toggleable in config.
- **Clickable Coordinates:** Click any coordinate in chat to copy `X Y Z` directly to your clipboard (with hover tooltip).
- **Full-Height Column Scan & Up to 128m Radius:** Optional `/oreradar config fullheight true` scans from world bottom to top within horizontal radius (`1`–`128` blocks).
- **Persistent Configuration:** Saves your preferred default radius and toggles automatically to `config/oreradar.json` (with `/oreradar config reset`).
- **English & Turkish Localization:** Full `en_us.json` and `tr_tr.json` translations.
- **Fabric 26.4 Scoped Keybind:** Uses `KeyMappingContext.IN_GAME` so the scan key (`O`) never creates false conflicts with screen/inventory keybinds.
- **Vanilla & Modded Ore Support:**
  - `★` **Netherite Debris (Ancient Debris)** *(priority #1)*
  - `◆` **Diamond Ore** *(Stone & Deepslate)*
  - `♦` **Emerald Ore** *(Stone & Deepslate)*
  - `●` **Gold, Iron, Copper** *(including Nether Gold, Gilded Blackstone & optional Raw Ore Blocks)* & **Lapis Lazuli**
  - `⚡` **Redstone Ore** *(Stone & Deepslate)*
  - `■` **Coal Ore** & `◇` **Nether Quartz Ore**
  - `☆` **Modded Ores:** Supports `BlockTags.ORES`, Fabric `ConventionalBlockTags` (`c:ores/...`), and `*_ore` blocks.
- **Zero-Allocation High-Performance Scanner:**
  - Precomputes an immutable, lock-free `IdentityHashMap` lookup with pre-built section predicates and a `presentTypeMask`.
  - Skips empty and non-matching 16×16×16 chunk sections at the `PalettedContainer` palette level (`maybeHas`).
  - Uses tight spherical bounds, `Y -> Z -> X` memory-order iteration, a 2-slot non-ore register cache, flat `OreDetectionResult[]` storage, and packed primitive top-K tracking with zero per-block heap allocations.

---

## Usage

### Keybind (Default: `O`)
- Press **`O`** while in-game to scan using your configured default radius (`20m` by default).
- Scoped to `KeyMappingContext.IN_GAME` — ignored while chat, menus, or inventories are open.
- Rebindable under **Options -> Controls -> Key Binds -> OreRadar**.

### Commands
Both `/oreradar` and `/orescan` work identically:

| Command | Description |
|---|---|
| `/oreradar` | Scans within your configured default radius and summarizes all nearby ores. |
| `/oreradar <ore> [radius] [detail]` | Scans **only** for one ore by name or abbreviation (e.g., `/oreradar Netherite`, `/oreradar neth 120`, `/oreradar dia detail`) and lists its count + closest clickable coordinates (top 5 by default, top 10 with `detail`). |
| `/oreradar <radius>` | Scans within a custom radius (`1`–`128` blocks). *(e.g. `/oreradar 64`)* |
| `/oreradar detail [radius]` | Lists up to 5 nearest individual coordinates per ore *(or `/oreradar <radius> detail`)*. |
| `/oreradar filter <ore> [radius] [detail]` | Explicit alias for single-ore scanning (full tab-completion). |
| `/oreradar config` | Displays current settings from `config/oreradar.json`. |
| `/oreradar config radius <1-128>` | Updates and saves the default scan radius (also used by the keybind). |
| `/oreradar config fullheight <true\|false>` | Toggles full-height column scanning (surface to bedrock / Nether roof). |
| `/oreradar config rawblocks <true\|false>` | Toggles raw ore block detection (`RAW_IRON_BLOCK`, `RAW_GOLD_BLOCK`, `RAW_COPPER_BLOCK`). |
| `/oreradar config modded <true\|false>` | Toggles modded ore detection. |
| `/oreradar config direction <true\|false>` | Toggles relative direction & elevation indicators. |
| `/oreradar config reset` | Resets all settings to defaults. |
| `/oreradar help` | Displays the command guide and your currently bound key. |

---

## Installation

1. Install **Fabric Loader (`>=0.20.1`)** and **Fabric API (`>=0.167.0`)** for **Minecraft 26.4** or **26.4.1**.
2. Drop `oreradar-1.2.0+26.4.1.jar` into your Minecraft `mods` folder:
   - **Windows:** `%appdata%\.minecraft\mods\`
   - **Linux:** `~/.minecraft/mods/`
   - **macOS:** `~/Library/Application Support/minecraft/mods/`
3. Launch Minecraft with your Fabric 26.4 / 26.4.1 profile.

---

## Building & Testing from Source

Requires **Java 25+** (e.g. OpenJDK 25 or 27) and uses **Gradle 9.9.4** (Kotlin DSL + Version Catalog):

```bash
./gradlew clean check build
```

The compiled JAR is generated at `build/libs/oreradar-1.2.0+26.4.1.jar`.

---

## License

This project is licensed under the **MIT License** — see [`LICENSE`](LICENSE) for details.
