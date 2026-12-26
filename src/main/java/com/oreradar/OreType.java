package com.oreradar;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum OreType {
    ANCIENT_DEBRIS("ancient_debris", "oreradar.ore.ancient_debris", "★", 0xC084FC, 1) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.ANCIENT_DEBRIS
                || state.is(ConventionalBlockTags.NETHERITE_SCRAP_ORES);
        }
    },
    DIAMOND("diamond", "oreradar.ore.diamond", "◆", 0x55FFFF, 2) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.DIAMOND_ORE
                || block == Blocks.DEEPSLATE_DIAMOND_ORE
                || state.is(ConventionalBlockTags.DIAMOND_ORES);
        }
    },
    EMERALD("emerald", "oreradar.ore.emerald", "♦", 0x55FF55, 3) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.EMERALD_ORE
                || block == Blocks.DEEPSLATE_EMERALD_ORE
                || state.is(ConventionalBlockTags.EMERALD_ORES);
        }
    },
    GOLD("gold", "oreradar.ore.gold", "●", 0xFFAA00, 4) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.GOLD_ORE
                || block == Blocks.DEEPSLATE_GOLD_ORE
                || block == Blocks.NETHER_GOLD_ORE
                || (includeRawBlocks && block == Blocks.RAW_GOLD_BLOCK)
                || state.is(BlockTags.GOLD_ORES)
                || state.is(ConventionalBlockTags.GOLD_ORES);
        }
    },
    IRON("iron", "oreradar.ore.iron", "●", 0xE5E7EB, 5) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.IRON_ORE
                || block == Blocks.DEEPSLATE_IRON_ORE
                || (includeRawBlocks && block == Blocks.RAW_IRON_BLOCK)
                || state.is(BlockTags.IRON_ORES)
                || state.is(ConventionalBlockTags.IRON_ORES);
        }
    },
    COPPER("copper", "oreradar.ore.copper", "●", 0xE07A3B, 6) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.COPPER_ORE
                || block == Blocks.DEEPSLATE_COPPER_ORE
                || (includeRawBlocks && block == Blocks.RAW_COPPER_BLOCK)
                || state.is(BlockTags.COPPER_ORES)
                || state.is(ConventionalBlockTags.COPPER_ORES);
        }
    },
    REDSTONE("redstone", "oreradar.ore.redstone", "⚡", 0xFF5555, 7) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.REDSTONE_ORE
                || block == Blocks.DEEPSLATE_REDSTONE_ORE
                || state.is(ConventionalBlockTags.REDSTONE_ORES);
        }
    },
    LAPIS("lapis", "oreradar.ore.lapis", "●", 0x5555FF, 8) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.LAPIS_ORE
                || block == Blocks.DEEPSLATE_LAPIS_ORE
                || state.is(ConventionalBlockTags.LAPIS_ORES);
        }
    },
    COAL("coal", "oreradar.ore.coal", "■", 0x8C8C8C, 9) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.COAL_ORE
                || block == Blocks.DEEPSLATE_COAL_ORE
                || state.is(ConventionalBlockTags.COAL_ORES);
        }
    },
    NETHER_QUARTZ("quartz", "oreradar.ore.nether_quartz", "◇", 0xFFFFFF, 10) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            return block == Blocks.NETHER_QUARTZ_ORE
                || state.is(ConventionalBlockTags.QUARTZ_ORES);
        }
    },
    OTHER("other", "oreradar.ore.other", "☆", 0xFFFF55, 99) {
        @Override
        public boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres) {
            if (!includeModdedOres) {
                return false;
            }
            if (state.is(BlockTags.ORES) || state.is(ConventionalBlockTags.ORES)) {
                return true;
            }
            String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
            return path.endsWith("_ore");
        }
    };

    private static final OreType[] VALUES = values();
    private static final Map<String, OreType> BY_ID = Collections.unmodifiableMap(
            Arrays.stream(VALUES).collect(Collectors.toMap(OreType::getId, Function.identity()))
    );
    private static final List<String> ALL_IDS = Arrays.stream(VALUES).map(OreType::getId).toList();

    private static volatile OreLookup cachedLookup;

    /**
     * Effectively immutable, precomputed lookup containing only matching ore blocks.
     * Safe for concurrent lock-free reads and fits entirely in L1 CPU cache.
     */
    public static final class OreLookup {
        private final IdentityHashMap<Block, OreType> oreBlocks;
        private final boolean includeRawBlocks;
        private final boolean includeModdedOres;

        private OreLookup(IdentityHashMap<Block, OreType> oreBlocks, boolean includeRawBlocks, boolean includeModdedOres) {
            this.oreBlocks = oreBlocks;
            this.includeRawBlocks = includeRawBlocks;
            this.includeModdedOres = includeModdedOres;
        }

        public OreType classify(BlockState state) {
            return oreBlocks.get(state.getBlock());
        }

        public boolean isOre(BlockState state) {
            return oreBlocks.containsKey(state.getBlock());
        }

        public boolean matchesFilter(BlockState state, OreType filter) {
            OreType type = oreBlocks.get(state.getBlock());
            return filter == null ? type != null : type == filter;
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

    public abstract boolean matches(BlockState state, Block block, boolean includeRawBlocks, boolean includeModdedOres);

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

    public static OreType byId(String id) {
        if (id == null) {
            return null;
        }
        return BY_ID.get(id.toLowerCase(Locale.ROOT));
    }

    public static List<String> allIds() {
        return ALL_IDS;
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
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState defaultState = block.defaultBlockState();
            if (defaultState.isAir()) {
                continue;
            }
            for (OreType ore : VALUES) {
                if (ore.matches(defaultState, block, includeRawBlocks, includeModdedOres)) {
                    map.put(block, ore);
                    break;
                }
            }
        }
        return new OreLookup(map, includeRawBlocks, includeModdedOres);
    }
}
