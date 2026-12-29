package com.oreradar;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Supported ore categories ordered by display priority.
 * Uses a single {@code switch} matcher (zero anonymous subclass bytecode bloat),
 * an exact + unambiguous abbreviation resolver supporting English & Turkish names,
 * and an effectively immutable, lock-free {@link OreLookup} table.
 */
public enum OreType {
    ANCIENT_DEBRIS("netherite_debris", "oreradar.ore.ancient_debris", "★", 0xC084FC, 1),
    DIAMOND("diamond", "oreradar.ore.diamond", "◆", 0x55FFFF, 2),
    EMERALD("emerald", "oreradar.ore.emerald", "♦", 0x55FF55, 3),
    GOLD("gold", "oreradar.ore.gold", "●", 0xFFAA00, 4),
    IRON("iron", "oreradar.ore.iron", "●", 0xE5E7EB, 5),
    COPPER("copper", "oreradar.ore.copper", "●", 0xE07A3B, 6),
    REDSTONE("redstone", "oreradar.ore.redstone", "⚡", 0xFF5555, 7),
    LAPIS("lapis", "oreradar.ore.lapis", "●", 0x5555FF, 8),
    COAL("coal", "oreradar.ore.coal", "■", 0x8C8C8C, 9),
    NETHER_QUARTZ("quartz", "oreradar.ore.nether_quartz", "◇", 0xFFFFFF, 10),
    OTHER("other", "oreradar.ore.other", "☆", 0xFFFF55, 99);

    public static final OreType[] VALUES = values();
    public static final int COUNT = VALUES.length;

    /**
     * Sealed result of resolving a user-entered ore name or abbreviation.
     */
    public sealed interface MatchResult permits MatchResult.Exact, MatchResult.Ambiguous, MatchResult.None {
        record Exact(OreType ore) implements MatchResult {}
        record Ambiguous(List<OreType> matches) implements MatchResult {}
        enum None implements MatchResult { INSTANCE }
    }

    private static final List<String> ALL_IDS = Arrays.stream(VALUES).map(OreType::getId).toList();
    private static final List<String> SUGGESTED_ALIASES = List.of(
            "netherite", "ancient_debris", "debris", "netherite_scrap",
            "nether_quartz", "lapis_lazuli",
            "kalinti", "elmas", "zumrut", "altin", "demir", "bakir", "kiziltas", "komur", "kuvars"
    );

    /**
     * Canonical IDs and primary English/Turkish aliases participating in both exact and prefix matching.
     * Kept free of cross-ore prefixes (e.g. {@code nether_quartz} lives in {@link #EXACT_ONLY_ALIASES})
     * so common abbreviations such as {@code neth} / {@code nether} always resolve unambiguously to Netherite Debris.
     */
    private static final Map<String, OreType> PREFIX_ALIASES;

    /**
     * Secondary multi-word aliases that match strictly on exact equality so they never hijack short prefixes
     * belonging to another ore.
     */
    private static final Map<String, OreType> EXACT_ONLY_ALIASES = Map.of(
            "nether_quartz", NETHER_QUARTZ,
            "nether_gold", GOLD
    );

    static {
        Map<String, OreType> aliases = new LinkedHashMap<>(32);
        for (OreType type : VALUES) {
            aliases.put(type.id, type);
        }
        aliases.put("ancient_debris", ANCIENT_DEBRIS);
        aliases.put("netherite", ANCIENT_DEBRIS);
        aliases.put("debris", ANCIENT_DEBRIS);
        aliases.put("netherite_scrap", ANCIENT_DEBRIS);
        aliases.put("scrap", ANCIENT_DEBRIS);
        aliases.put("kalinti", ANCIENT_DEBRIS);
        aliases.put("antik_kalinti", ANCIENT_DEBRIS);
        aliases.put("antik", ANCIENT_DEBRIS);

        aliases.put("elmas", DIAMOND);
        aliases.put("zumrut", EMERALD);
        aliases.put("altin", GOLD);
        aliases.put("demir", IRON);
        aliases.put("bakir", COPPER);
        aliases.put("kiziltas", REDSTONE);
        aliases.put("lapis_lazuli", LAPIS);
        aliases.put("komur", COAL);
        aliases.put("kuvars", NETHER_QUARTZ);
        aliases.put("modded", OTHER);
        aliases.put("diger", OTHER);

        PREFIX_ALIASES = Map.copyOf(aliases);
    }

    private static volatile OreLookup cachedLookup;

    /**
     * Effectively immutable, precomputed lookup containing only matching ore blocks,
     * pre-built section predicates (zero per-scan lambda capture), and a bitmask of present ore types.
     */
    public static final class OreLookup {
        private final IdentityHashMap<Block, OreType> oreBlocks;
        private final boolean includeRawBlocks;
        private final boolean includeModdedOres;
        private final int presentTypeMask;
        private final Predicate<BlockState> anyOrePredicate;
        private final Predicate<BlockState>[] typePredicates;

        @SuppressWarnings("unchecked")
        private OreLookup(
                IdentityHashMap<Block, OreType> oreBlocks,
                boolean includeRawBlocks,
                boolean includeModdedOres,
                int presentTypeMask
        ) {
            this.oreBlocks = oreBlocks;
            this.includeRawBlocks = includeRawBlocks;
            this.includeModdedOres = includeModdedOres;
            this.presentTypeMask = presentTypeMask;
            this.anyOrePredicate = this::isOre;
            this.typePredicates = (Predicate<BlockState>[]) new Predicate<?>[COUNT];
            for (OreType type : VALUES) {
                this.typePredicates[type.ordinal()] = state -> classify(state) == type;
            }
        }

        public OreType classify(BlockState state) {
            return (state == null) ? null : oreBlocks.get(state.getBlock());
        }

        public boolean isOre(BlockState state) {
            return state != null && oreBlocks.containsKey(state.getBlock());
        }

        public boolean hasAnyFor(OreType filter) {
            return (filter == null) ? (presentTypeMask != 0) : ((presentTypeMask & filter.bit()) != 0);
        }

        public Predicate<BlockState> sectionPredicate(OreType filter) {
            return (filter == null) ? anyOrePredicate : typePredicates[filter.ordinal()];
        }

        private boolean matchesConfig(boolean includeRawBlocks, boolean includeModdedOres) {
            return this.includeRawBlocks == includeRawBlocks && this.includeModdedOres == includeModdedOres;
        }
    }

    private final String id;
    private final String translationKey;
    private final String icon;
    private final int colorRgb;
    private final int priority;

    OreType(String id, String translationKey, String icon, int colorRgb, int priority) {
        this.id = id;
        this.translationKey = translationKey;
        this.icon = icon;
        this.colorRgb = colorRgb;
        this.priority = priority;
    }

    public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
        if (state == null || block == null) {
            return false;
        }
        return switch (this) {
            case ANCIENT_DEBRIS -> block == Blocks.ANCIENT_DEBRIS
                    || state.is(ConventionalBlockTags.NETHERITE_SCRAP_ORES);
            case DIAMOND -> block == Blocks.DIAMOND_ORE
                    || block == Blocks.DEEPSLATE_DIAMOND_ORE
                    || state.is(ConventionalBlockTags.DIAMOND_ORES);
            case EMERALD -> block == Blocks.EMERALD_ORE
                    || block == Blocks.DEEPSLATE_EMERALD_ORE
                    || state.is(ConventionalBlockTags.EMERALD_ORES);
            case GOLD -> block == Blocks.GOLD_ORE
                    || block == Blocks.DEEPSLATE_GOLD_ORE
                    || block == Blocks.NETHER_GOLD_ORE
                    || block == Blocks.GILDED_BLACKSTONE
                    || (includeRawBlocks && (block == Blocks.RAW_GOLD_BLOCK
                            || state.is(ConventionalBlockTags.STORAGE_BLOCKS_RAW_GOLD)))
                    || state.is(BlockTags.GOLD_ORES)
                    || state.is(ConventionalBlockTags.GOLD_ORES);
            case IRON -> block == Blocks.IRON_ORE
                    || block == Blocks.DEEPSLATE_IRON_ORE
                    || (includeRawBlocks && (block == Blocks.RAW_IRON_BLOCK
                            || state.is(ConventionalBlockTags.STORAGE_BLOCKS_RAW_IRON)))
                    || state.is(BlockTags.IRON_ORES)
                    || state.is(ConventionalBlockTags.IRON_ORES);
            case COPPER -> block == Blocks.COPPER_ORE
                    || block == Blocks.DEEPSLATE_COPPER_ORE
                    || (includeRawBlocks && (block == Blocks.RAW_COPPER_BLOCK
                            || state.is(ConventionalBlockTags.STORAGE_BLOCKS_RAW_COPPER)))
                    || state.is(BlockTags.COPPER_ORES)
                    || state.is(ConventionalBlockTags.COPPER_ORES);
            case REDSTONE -> block == Blocks.REDSTONE_ORE
                    || block == Blocks.DEEPSLATE_REDSTONE_ORE
                    || state.is(ConventionalBlockTags.REDSTONE_ORES);
            case LAPIS -> block == Blocks.LAPIS_ORE
                    || block == Blocks.DEEPSLATE_LAPIS_ORE
                    || state.is(ConventionalBlockTags.LAPIS_ORES);
            case COAL -> block == Blocks.COAL_ORE
                    || block == Blocks.DEEPSLATE_COAL_ORE
                    || state.is(ConventionalBlockTags.COAL_ORES);
            case NETHER_QUARTZ -> block == Blocks.NETHER_QUARTZ_ORE
                    || state.is(ConventionalBlockTags.QUARTZ_ORES);
            case OTHER -> {
                if (!includeModdedOres) {
                    yield false;
                }
                if (state.is(BlockTags.ORES) || state.is(ConventionalBlockTags.ORES)) {
                    yield true;
                }
                yield BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_ore");
            }
        };
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String getId() {
        return id;
    }

    public Component getDisplayName() {
        return Component.translatable(translationKey);
    }

    public String getIcon() {
        return icon;
    }

    public int getColorRgb() {
        return colorRgb;
    }

    public int getPriority() {
        return priority;
    }

    /**
     * Normalizes user input by trimming, folding Turkish diacritics, lowercasing with {@link Locale#ROOT},
     * and normalizing hyphens/spaces to underscores.
     */
    public static String normalizeQuery(String input) {
        if (input == null) {
            return "";
        }
        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(trimmed.length());
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            char normalized = switch (c) {
                case 'İ', 'I', 'ı' -> 'i';
                case 'Ğ', 'ğ' -> 'g';
                case 'Ü', 'ü' -> 'u';
                case 'Ş', 'ş' -> 's';
                case 'Ö', 'ö' -> 'o';
                case 'Ç', 'ç' -> 'c';
                case '-', ' ' -> '_';
                default -> Character.toLowerCase(c);
            };
            sb.append(normalized);
        }
        return sb.toString();
    }

    /**
     * Resolves an ore name, alias, or unambiguous abbreviation (English & Turkish) to an {@link OreType}.
     */
    public static MatchResult resolve(String query) {
        String key = normalizeQuery(query);
        if (key.isEmpty()) {
            return MatchResult.None.INSTANCE;
        }

        // 1. Exact canonical / alias match (fastest and always unambiguous)
        OreType exact = PREFIX_ALIASES.get(key);
        if (exact != null) {
            return new MatchResult.Exact(exact);
        }
        OreType exactSecondary = EXACT_ONLY_ALIASES.get(key);
        if (exactSecondary != null) {
            return new MatchResult.Exact(exactSecondary);
        }

        // 2. Unambiguous prefix/abbreviation match across primary IDs & aliases
        int matchMask = 0;
        for (Map.Entry<String, OreType> entry : PREFIX_ALIASES.entrySet()) {
            if (entry.getKey().startsWith(key)) {
                matchMask |= entry.getValue().bit();
            }
        }

        int matchCount = Integer.bitCount(matchMask);
        if (matchCount == 0) {
            return MatchResult.None.INSTANCE;
        }
        if (matchCount == 1) {
            return new MatchResult.Exact(VALUES[Integer.numberOfTrailingZeros(matchMask)]);
        }

        List<OreType> matches = new ArrayList<>(matchCount);
        for (OreType type : VALUES) {
            if ((matchMask & type.bit()) != 0) {
                matches.add(type);
            }
        }
        return new MatchResult.Ambiguous(List.copyOf(matches));
    }

    /**
     * Resolves an ore ID, alias, or unambiguous abbreviation to an {@link OreType},
     * returning {@code null} when unknown or ambiguous.
     */
    public static OreType byId(String id) {
        return switch (resolve(id)) {
            case MatchResult.Exact(OreType ore) -> ore;
            case MatchResult.Ambiguous _, MatchResult.None _ -> null;
        };
    }

    public static List<String> allIds() {
        return ALL_IDS;
    }

    public static List<String> suggestedAliases() {
        return SUGGESTED_ALIASES;
    }

    /**
     * Invalidates the precomputed ore lookup table.
     * Called when block tags are synced, the client changes worlds/servers, or config toggles change.
     */
    public static void clearCache() {
        cachedLookup = null;
    }

    /**
     * Returns an immutable, lock-free lookup table for the given config options,
     * building it once from {@link BuiltInRegistries#BLOCK} when invalidated.
     */
    public static OreLookup getLookup(boolean includeRawBlocks, boolean includeModdedOres) {
        OreLookup current = cachedLookup;
        if (current != null && current.matchesConfig(includeRawBlocks, includeModdedOres)) {
            return current;
        }
        OreLookup rebuilt = buildLookup(includeRawBlocks, includeModdedOres);
        cachedLookup = rebuilt;
        return rebuilt;
    }

    private static OreLookup buildLookup(boolean includeRawBlocks, boolean includeModdedOres) {
        IdentityHashMap<Block, OreType> map = new IdentityHashMap<>(64);
        int presentMask = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState defaultState = block.defaultBlockState();
            if (defaultState.isAir()) {
                continue;
            }
            for (OreType ore : VALUES) {
                if (ore.matches(defaultState, block, includeRawBlocks, includeModdedOres)) {
                    map.put(block, ore);
                    presentMask |= ore.bit();
                    break;
                }
            }
        }
        return new OreLookup(map, includeRawBlocks, includeModdedOres, presentMask);
    }
}
