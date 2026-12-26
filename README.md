![OreRadar Banner](curseforge/oreradar-banner.png)

# OreRadar

**OreRadar** is a lightweight, 100% **client-side** Fabric mod for **Minecraft 26.4 & 26.4.1** that scans nearby chunks for ores and prints their counts, distances, relative directions, and clickable coordinates locally in your chat — visible **only to you**.

> **Downloads:** Official release `.jar` files are distributed exclusively on **CurseForge** — no prebuilt binaries or releases are hosted on GitHub.

---

## Features

- **100% Client-Side:** Works in both **Singleplayer** and **Multiplayer** without requiring anything installed on the server.
- **Private Local Chat Output:** Messages are sent directly to your client chat HUD (`addClientSystemMessage`), never transmitted over the network and invisible to other players.
- **Relative Direction & Elevation:** Shows compass bearing and vertical offset next to distances (e.g., `8.2m (↓3 NE)`), toggleable in config.
- **Clickable Coordinates:** Click any coordinate in chat to copy `X Y Z` directly to your clipboard (with hover tooltip).
- **Ore Filtering:** Focus scans on a specific ore (e.g., `/oreradar filter diamond 48 detail`) with full tab-completion.
- **Persistent Configuration:** Saves your preferred default radius and toggles automatically to `config/oreradar.json`.
- **Fabric 26.4 Scoped Keybind:** Uses `KeyMappingContext.IN_GAME` so the scan key never creates false conflicts with screen/inventory keybinds.
- **Crisp Native Icons & Distinct Colors:** Uses glyphs verified in Minecraft's default bitmap font along with distinct RGB colors for every ore type.
- **Vanilla & Modded Ore Support:**
  - `★` **Ancient Debris**
  - `◆` **Diamond Ore** *(Stone & Deepslate)*
  - `♦` **Emerald Ore** *(Stone & Deepslate)*
  - `●` **Gold, Iron, Copper** *(including optional Raw Ore Blocks & Nether Gold)* & **Lapis Lazuli**
  - `⚡` **Redstone Ore** *(Stone & Deepslate)*
  - `■` **Coal Ore** & `◇` **Nether Quartz Ore**
  - `☆` **Modded Ores:** Supports `BlockTags.ORES`, Fabric `ConventionalBlockTags` (`c:ores/...`), and `*_ore` blocks, displaying each modded ore separately with its localized block name.
- **Zero-Allocation High-Performance Scanner:**
  - Precomputes an immutable, lock-free `IdentityHashMap` lookup containing only ore blocks (rebuilt automatically on tag sync or world/server switch).
  - Skips empty and non-matching 16×16×16 chunk sections at the `PalettedContainer` palette level (`maybeHas`), including targeted filter pruning.
  - Uses exact spherical row/slice bounds, `Y -> Z -> X` memory-order iteration, a 1-element MRU non-ore state cache, and primitive packed top-K tracking with zero per-block heap allocations or `Math.sqrt` calls during scanning.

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
| `/oreradar` | Scans within your configured default radius and summarizes nearby ores. |
| `/oreradar <radius>` | Scans within a custom radius (`1`–`64` blocks). *(e.g. `/oreradar 32`)* |
| `/oreradar detail [radius]` | Lists up to 5 nearest individual coordinates per ore *(or `/oreradar <radius> detail`)*. |
| `/oreradar filter <ore> [radius] [detail]` | Scans only for a specific ore type (`diamond`, `ancient_debris`, `emerald`, `gold`, `iron`, `copper`, `redstone`, `lapis`, `coal`, `quartz`, `other`). |
| `/oreradar config` | Displays current settings from `config/oreradar.json`. |
| `/oreradar config radius <1-64>` | Updates and saves the default scan radius (also used by the keybind). |
| `/oreradar config rawblocks <true\|false>` | Toggles raw ore block detection (`RAW_IRON_BLOCK`, `RAW_GOLD_BLOCK`, `RAW_COPPER_BLOCK`). |
| `/oreradar config modded <true\|false>` | Toggles modded ore detection. |
| `/oreradar config direction <true\|false>` | Toggles relative direction & elevation indicators. |
| `/oreradar help` | Displays the command guide and your currently bound key. |

---

## Installation

1. Install **Fabric Loader (`>=0.20.0`)** and **Fabric API (`>=0.167.0`)** for **Minecraft 26.4** or **26.4.1**.
2. Drop `oreradar-1.1.0+26.4.jar` into your Minecraft `mods` folder:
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

The compiled JAR is generated at `build/libs/oreradar-1.1.0+26.4.jar`.

---

## License

This project is licensed under the **MIT License** — see [`LICENSE`](LICENSE) for details.
