# Changelog

All notable changes to **OreRadar** are documented in this file.

---

## [1.2.0] - 2026-12-29 (Minecraft 26.4 & 26.4.1)
**Supported Minecraft Versions:** `26.4`, `26.4.1` (Fabric — single universal JAR)
**Requirements:** Fabric Loader `>=0.20.1`, Fabric API `>=0.167.0`, Java `25+`

### Added
- **First-Class Netherite Debris Support:** Promoted `netherite_debris` (Ancient Debris) to top-priority display (`★`, priority `1`) with full English & Turkish alias support (`netherite`, `ancient_debris`, `debris`, `netherite_scrap`, `scrap`, `kalinti`, `antik_kalinti`, `antik`).
- **Direct Single-Ore & Abbreviation Shorthand Commands:** Scan exclusively for one ore without typing `filter`:
  - `/oreradar Netherite`, `/oreradar neth`, `/oreradar deb`, `/oreradar dia`, `/oreradar elmas`, `/oreradar altin`, `/oreradar kuv` (works identically with `/orescan`).
  - Supports optional radius and `detail` in either order (`/oreradar Netherite 120`, `/oreradar Netherite detail`, `/oreradar Netherite 120 detail`, `/oreradar 120 Netherite`).
  - Focused single-ore scans automatically display total count + nearest summary + up to **5 closest clickable coordinates** (`10` in `detail` mode) while hiding all other ores.
  - Smart Turkish diacritic folding (`ı/İ`, `ğ`, `ü`, `ş`, `ö`, `ç`) and unambiguous prefix matching with helpful disambiguation prompts for ambiguous short prefixes (e.g. `c` → `copper, coal`).
- **Expanded Block & Tag Detection:** Added `Blocks.GILDED_BLACKSTONE` (under Gold) and `ConventionalBlockTags.STORAGE_BLOCKS_RAW_{GOLD,IRON,COPPER}` when `rawblocks` is enabled.
- **Full-Height Column Scan & Config Reset:**
  - `/oreradar config fullheight <true|false>` — scans all loaded Y levels (surface to bedrock / Nether roof) within horizontal radius `R`.
  - `/oreradar config reset` — restores defaults and rewrites `config/oreradar.json`.
  - Raised `MAX_RADIUS` from `64` to **`128`** blocks.
- **Full Turkish Localization (`tr_tr.json`):** Complete Turkish translation covering all 50 keys, commands, hints, and ore names.
- **Transparent Zero-Ore Diagnostics:** When `0` ores are found, displays contextual hints (no loaded chunks yet, `fullheight` tip for deep Diamond/Netherite Debris, or loaded chunk count + multiplayer Anti-Xray awareness).

### Changed
- **Modernized `OreType` Architecture (Java 25):** Replaced 11 anonymous enum subclasses (`OreType$1..11.class`) with a single Java 25 `switch` expression and sealed `OreType.MatchResult`, reducing bytecode footprint.
- **Faster Scanner Hot Path:** Replaced `EnumMap` with a flat `OreDetectionResult[]` array, lazily allocates modded ore maps only when modded ores are hit, pre-builds section `Predicate<BlockState>` instances & `presentTypeMask` inside `OreLookup` (zero per-scan lambda capture), and upgraded the non-ore terrain cache to a 2-slot register cache (skips alternating Stone/Deepslate and Netherrack/Lava pairs in O(1)).
- **Strict Compiler Hygiene:** Enabled `-Xlint:all,-processing,-classfile -Werror` in `build.gradle.kts` with reproducible JAR timestamps/ordering.

### Fixed
- **Dead Code & Hardening:** Removed dead `OreRadarConfig.set(...)` and unused `OreLookup.matchesFilter(...)`, added null guards in `OreLookup` and `OreRadarConfig`, and cleaned up stray `.tmp` config files if atomic move fails.
- **Brigadier Argument Dispatch:** Eliminated sibling `<radius>` vs `<ore>` argument ambiguity by routing through a single unified shorthand argument with zero-exception integer parsing (`tryParseInt`) and smart tab-completion.

---

## [1.1.0+26.4] - 2026-12-20
**Supported Minecraft Versions:** `26.4`, `26.4.1` (Fabric)
**Requirements:** Fabric Loader `>=0.20.0`, Fabric API `>=0.167.0`, Java `25+`

### Added
- **Minecraft 26.4 & 26.4.1 Support:** Updated toolchain and API integration for the *Deep Freeze* (`26.4`) release and `26.4.1` hotfix in a single compatible JAR (`"minecraft": "~26.4"`).
- **Ore Filtering (`/oreradar filter <ore> [radius] [detail]`):** Scan exclusively for a specific ore (`diamond`, `ancient_debris`, `emerald`, `gold`, `iron`, `copper`, `redstone`, `lapis`, `coal`, `quartz`, `other`) with full tab-completion and section-level palette skipping.
- **Relative Direction & Elevation Indicator:** Displays 8-way compass direction and vertical offset next to each distance (e.g. `8.2m (↓3 NE)`).
- **Persistent Client Configuration (`config/oreradar.json`):** Manage and persist settings directly in-game via `/oreradar config`:
  - `/oreradar config radius <1-64>` — sets default scan radius (also used by the keybind).
  - `/oreradar config rawblocks <true|false>` — toggles raw ore blocks (`RAW_IRON_BLOCK`, `RAW_GOLD_BLOCK`, `RAW_COPPER_BLOCK`).
  - `/oreradar config modded <true|false>` — toggles modded ore detection.
  - `/oreradar config direction <true|false>` — toggles relative direction indicators.
- **Fabric 26.4 Scoped Keybind (`KeyMappingContext.IN_GAME`):** Keybind is now natively scoped to in-game contexts, preventing false keybind conflicts with screen/inventory shortcuts.
- **Automated Unit Test Suite:** Added JUnit 5 tests covering spherical scan bounds, compass/elevation math, top-K result tracking, and config persistence.

### Changed
- **Zero-Allocation Scanner Engine:** Rewrote `OreDetectionResult` with primitive `long[]` packed positions (`BlockPos.asLong`) and `double[]` squared distances; `Math.sqrt` and `BlockPos` instantiation are deferred strictly to final chat formatting.
- **Precomputed Immutable Ore Lookup:** Replaced lazy mutable block caching with an effectively immutable, lock-free `IdentityHashMap` built once per tag reload / world change.
- **Inner-Loop Speedups:** Added tight spherical slice/row bounds (`ScanMath`), direct `PalettedContainer` reads in `Y -> Z -> X` memory order, and a 1-element MRU non-ore state cache to skip contiguous underground stone/deepslate/air blocks in a single reference check.
- **Modernized Build System:** Upgraded to **Gradle 9.9.4**, **Fabric Loom 1.20.2**, **Kotlin DSL** (`build.gradle.kts` / `settings.gradle.kts`), Gradle Version Catalog (`libs.versions.toml`), and Configuration Cache support.

### Fixed
- **Minecraft 26.4 / 26.4.1 Compatibility Crash:** Removed legacy `Level.isDebug()` check (removed in Minecraft 26.4) that would cause a `NoSuchMethodError`.
- **Modded Block False Positives:** Narrowed fallback modded ore name heuristic to `*_ore` (in addition to `BlockTags.ORES` and `ConventionalBlockTags.ORES`) so modded machines such as `ore_crusher` or `ore_washer` are no longer falsely flagged as ores.
- **Exact Spherical Radius Bounds:** Fixed integer bounding-box rounding around block centers `(x + 0.5, y + 0.5, z + 0.5)` to avoid scanning unnecessary boundary slices or chunks.
- **Dead Code Cleanup:** Removed unused `Comparable` implementation, dead chat fallback path, unused Gradle `maven-publish` plugin, and connected `oreradar.ore.other` as a proper fallback label and filter option.

---

## [1.0.0] - 2026-11-24
**Supported Minecraft Versions:** `26.3` (Fabric)
**Requirements:** Fabric Loader `>=0.19.5`, Fabric API, Java `25+`

### Added
- Initial **100% client-side** release for Minecraft Fabric `26.3` (works in Singleplayer and Multiplayer with no server-side mod required).
- Private local chat output using `ChatComponent.addClientSystemMessage` (visible only to you).
- Keybind (`O` by default) and client commands (`/oreradar`, `/orescan`) with summary and `detail` (top-5 coordinates) modes.
- Clickable chat coordinates that copy `X Y Z` to the clipboard with hover tooltips.
- Support for all vanilla ores (including Deepslate, Nether, and Raw Ore blocks) plus modded ores via `BlockTags.ORES` and `ConventionalBlockTags`.
- Native Minecraft bitmap font glyphs and distinct RGB colors per ore type.
- Automatic cache invalidation on datapack tag reload and world/server switches.
