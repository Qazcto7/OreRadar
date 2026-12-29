package com.oreradar;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

public final class OreScanner {
    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 128;

    private static final Comparator<OreDetectionResult> RESULT_ORDER = Comparator
            .comparingInt((OreDetectionResult r) -> r.getOreType().getPriority())
            .thenComparingDouble(OreDetectionResult::getMinDistanceSq);

    private OreScanner() {}

    /**
     * Sends a purely local client-side message directly to the chat HUD.
     * Never sent over the network, never routed through server chat logs or filters.
     */
    public static void sendClientChat(Minecraft client, Component message) {
        if (client == null || message == null || client.gui == null || client.gui.hud == null) {
            return;
        }
        client.gui.hud.getChat().addClientSystemMessage(message);
    }

    public static MutableComponent prefix() {
        return Component.empty()
                .append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal("OreRadar").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                .append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static void scan(Minecraft client, int radius, boolean detailed) {
        scan(client, radius, detailed, null);
    }

    public static void scan(Minecraft client, int radius, boolean detailed, OreType filter) {
        if (client == null || client.player == null || client.level == null) {
            return;
        }

        radius = OreRadarConfig.clampRadius(radius);
        OreRadarConfig config = OreRadarConfig.get();

        // Fast-path helpful feedback when user explicitly filters modded ores while modded detection is OFF
        if (filter == OreType.OTHER && !config.isIncludeModdedOres()) {
            sendClientChat(client, prefix().append(
                    Component.translatable("oreradar.filter.modded_disabled").withStyle(ChatFormatting.YELLOW)
            ));
            return;
        }

        OreType.OreLookup lookup = OreType.getLookup(config.isIncludeRawBlocks(), config.isIncludeModdedOres());
        if (!lookup.hasAnyFor(filter)) {
            sendNoneFound(client, radius, filter, 0, config.isFullHeightScan());
            return;
        }

        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        Vec3 playerPos = player.position();

        double px = playerPos.x;
        double py = playerPos.y;
        double pz = playerPos.z;
        double radiusSq = (double) radius * radius;
        boolean fullHeight = config.isFullHeightScan();
        int trackedEntriesPerOre = (filter != null)
                ? (detailed ? OreDetectionResult.MAX_FILTERED_DETAILED_ENTRIES : OreDetectionResult.MAX_DETAILED_ENTRIES)
                : (detailed ? OreDetectionResult.MAX_DETAILED_ENTRIES : 1);

        int minX = ScanMath.minBlockCoord(px, radius);
        int maxX = ScanMath.maxBlockCoord(px, radius);
        int minY = fullHeight ? level.getMinY() : Math.max(level.getMinY(), ScanMath.minBlockCoord(py, radius));
        int maxY = fullHeight ? level.getMaxY() : Math.min(level.getMaxY(), ScanMath.maxBlockCoord(py, radius));
        int minZ = ScanMath.minBlockCoord(pz, radius);
        int maxZ = ScanMath.maxBlockCoord(pz, radius);

        OreDetectionResult[] vanillaOres = new OreDetectionResult[OreType.COUNT];
        int vanillaTypesFound = 0;
        Map<Block, OreDetectionResult> moddedOres = null;
        int totalOresFound = 0;
        int loadedChunksScanned = 0;

        if (minX <= maxX && minY <= maxY && minZ <= maxZ) {
            Predicate<BlockState> sectionPredicate = lookup.sectionPredicate(filter);
            BlockState airState = Blocks.AIR.defaultBlockState();

            int minChunkX = minX >> 4;
            int maxChunkX = maxX >> 4;
            int minChunkZ = minZ >> 4;
            int maxChunkZ = maxZ >> 4;

            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                int chunkMinX = cx << 4;
                int chunkMaxX = chunkMinX + 15;
                int startX = Math.max(minX, chunkMinX);
                int endX = Math.min(maxX, chunkMaxX);
                double chunkDxSq = ScanMath.distSqPointToSegment(px, startX + 0.5, endX + 0.5);
                if (chunkDxSq > radiusSq) {
                    continue;
                }

                for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                    int chunkMinZ = cz << 4;
                    int chunkMaxZ = chunkMinZ + 15;
                    int startZ = Math.max(minZ, chunkMinZ);
                    int endZ = Math.min(maxZ, chunkMaxZ);
                    double chunkDxzSq = chunkDxSq + ScanMath.distSqPointToSegment(pz, startZ + 0.5, endZ + 0.5);
                    if (chunkDxzSq > radiusSq) {
                        continue;
                    }

                    LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                    if (chunk == null) {
                        continue;
                    }
                    loadedChunksScanned++;

                    LevelChunkSection[] sections = chunk.getSections();
                    int minSectionIdx = Math.max(0, chunk.getSectionIndex(minY));
                    int maxSectionIdx = Math.min(sections.length - 1, chunk.getSectionIndex(maxY));

                    for (int sIdx = minSectionIdx; sIdx <= maxSectionIdx; sIdx++) {
                        LevelChunkSection section = sections[sIdx];
                        if (section == null || section.hasOnlyAir()) {
                            continue;
                        }

                        int sectionMinY = chunk.getSectionYFromSectionIndex(sIdx) << 4;
                        int startY = Math.max(minY, sectionMinY);
                        int endY = Math.min(maxY, sectionMinY + 15);

                        if (!fullHeight) {
                            double sectionDistSq = chunkDxzSq + ScanMath.distSqPointToSegment(py, startY + 0.5, endY + 0.5);
                            if (sectionDistSq > radiusSq) {
                                continue;
                            }
                        }

                        PalettedContainer<BlockState> states = section.getStates();
                        // Palette-level check skips entire 16x16x16 section if no matching ore exists in its palette
                        if (!states.maybeHas(sectionPredicate)) {
                            continue;
                        }

                        // 2-slot register cache skips dominant alternating terrain states (e.g. Netherrack/Lava, Stone/Deepslate)
                        BlockState lastNonOre1 = airState;
                        BlockState lastNonOre2 = airState;

                        // Iterate Y -> Z -> X to match PalettedContainer's linear memory layout
                        for (int y = startY; y <= endY; y++) {
                            double dy = (y + 0.5) - py;
                            double dySq = dy * dy;

                            int z0;
                            int z1;
                            if (fullHeight) {
                                z0 = startZ;
                                z1 = endZ;
                            } else {
                                double remZ = radiusSq - dySq;
                                if (remZ < 0.0) continue;
                                double maxDz = Math.sqrt(remZ);
                                z0 = Math.max(startZ, ScanMath.minBlockCoord(pz, maxDz));
                                z1 = Math.min(endZ, ScanMath.maxBlockCoord(pz, maxDz));
                                if (z0 > z1) continue;
                            }

                            int localY = y & 15;

                            for (int z = z0; z <= z1; z++) {
                                double dz = (z + 0.5) - pz;
                                double dzSq = dz * dz;
                                double remX = fullHeight ? (radiusSq - dzSq) : (radiusSq - dySq - dzSq);
                                if (remX < 0.0) continue;

                                double maxDx = Math.sqrt(remX);
                                int x0 = Math.max(startX, ScanMath.minBlockCoord(px, maxDx));
                                int x1 = Math.min(endX, ScanMath.maxBlockCoord(px, maxDx));
                                if (x0 > x1) continue;

                                double dyzSq = dySq + dzSq;
                                int localZ = z & 15;

                                for (int x = x0; x <= x1; x++) {
                                    BlockState state = states.get(x & 15, localY, localZ);
                                    if (state == lastNonOre1 || state == lastNonOre2) {
                                        continue;
                                    }

                                    OreType ore = lookup.classify(state);
                                    if (ore == null || (filter != null && ore != filter)) {
                                        lastNonOre2 = lastNonOre1;
                                        lastNonOre1 = state;
                                        continue;
                                    }

                                    double dx = (x + 0.5) - px;
                                    double dxSq = dx * dx;
                                    double horizSq = dxSq + dzSq;
                                    double distSq = dyzSq + dxSq;
                                    if ((fullHeight ? horizSq : distSq) > radiusSq) {
                                        continue;
                                    }

                                    if (ore == OreType.OTHER) {
                                        Block block = state.getBlock();
                                        if (moddedOres == null) {
                                            moddedOres = new IdentityHashMap<>(8);
                                        }
                                        OreDetectionResult modRes = moddedOres.get(block);
                                        if (modRes == null) {
                                            modRes = new OreDetectionResult(OreType.OTHER, resolveBlockLabel(block), trackedEntriesPerOre);
                                            moddedOres.put(block, modRes);
                                        }
                                        modRes.addBlock(x, y, z, distSq);
                                    } else {
                                        int ord = ore.ordinal();
                                        OreDetectionResult res = vanillaOres[ord];
                                        if (res == null) {
                                            res = new OreDetectionResult(ore, ore.getDisplayName(), trackedEntriesPerOre);
                                            vanillaOres[ord] = res;
                                            vanillaTypesFound++;
                                        }
                                        res.addBlock(x, y, z, distSq);
                                    }
                                    totalOresFound++;
                                }
                            }
                        }
                    }
                }
            }
        }

        if (totalOresFound == 0) {
            sendNoneFound(client, radius, filter, loadedChunksScanned, fullHeight);
            return;
        }

        // Output header
        MutableComponent radiusComp = Component.literal(radius + "m" + (fullHeight ? " ↕" : ""))
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
        MutableComponent headerBody = (filter != null)
                ? Component.translatable("oreradar.scan.header_filtered",
                        filter.getDisplayName().copy().withStyle(style -> style.withColor(filter.getColorRgb()).withBold(true)),
                        radiusComp)
                : Component.translatable("oreradar.scan.header", radiusComp);
        sendClientChat(client, prefix().append(headerBody.withStyle(ChatFormatting.GRAY)));

        // Combine & sort: vanilla ores by rarity priority, modded ores by nearest squared distance
        int modCount = (moddedOres != null) ? moddedOres.size() : 0;
        List<OreDetectionResult> sortedResults = new ArrayList<>(vanillaTypesFound + modCount);
        for (OreDetectionResult res : vanillaOres) {
            if (res != null) {
                sortedResults.add(res);
            }
        }
        if (moddedOres != null) {
            sortedResults.addAll(moddedOres.values());
        }
        sortedResults.sort(RESULT_ORDER);

        boolean showDirection = config.isShowDirection();

        for (OreDetectionResult res : sortedResults) {
            OreType type = res.getOreType();
            BlockPos closest = res.getClosestPos();
            if (closest == null) continue;

            String distStr = String.format(Locale.ROOT, "%.1fm", res.getMinDistance());
            MutableComponent coordComp = buildClickableCoord(closest, ChatFormatting.YELLOW);

            MutableComponent oreLabel = Component.empty()
                    .append(Component.literal(type.getIcon() + " "))
                    .append(res.getDisplayName().copy())
                    .withStyle(style -> style.withColor(type.getColorRgb()).withBold(true));

            MutableComponent line = Component.empty()
                    .append(oreLabel)
                    .append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("oreradar.scan.count", res.getCount()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("oreradar.scan.nearest").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(" "))
                    .append(Component.literal(distStr).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));

            if (showDirection) {
                String dir = ScanMath.formatRelativeDirection(px, py, pz, closest.getX(), closest.getY(), closest.getZ());
                line.append(Component.literal(" (" + dir + ")").withStyle(ChatFormatting.GRAY));
            }

            line.append(Component.literal(" ")).append(coordComp);
            sendClientChat(client, line);

            // In focused single-ore scans (/oreradar Netherite) or explicit detail mode, list closest coordinates
            boolean showCoordinateList = detailed || (filter != null && res.getCount() > 1);
            if (showCoordinateList) {
                List<OreDetectionResult.Entry> entries = res.getClosestEntries();
                for (OreDetectionResult.Entry entry : entries) {
                    BlockPos entryPos = entry.pos();
                    String subDist = String.format(Locale.ROOT, "%.1fm", entry.distance());
                    MutableComponent subCoordComp = buildClickableCoord(entryPos, ChatFormatting.AQUA);

                    MutableComponent subLine = Component.empty()
                            .append(Component.literal("   » ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.literal(subDist).withStyle(ChatFormatting.WHITE));

                    if (showDirection) {
                        String subDir = ScanMath.formatRelativeDirection(px, py, pz, entryPos.getX(), entryPos.getY(), entryPos.getZ());
                        subLine.append(Component.literal(" (" + subDir + ")").withStyle(ChatFormatting.GRAY));
                    }

                    subLine.append(Component.literal(" ")).append(subCoordComp);
                    sendClientChat(client, subLine);
                }

                int remaining = res.getCount() - entries.size();
                if (remaining > 0) {
                    sendClientChat(client, Component.empty()
                            .append(Component.literal("   » ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable("oreradar.scan.more", remaining).withStyle(ChatFormatting.GRAY)));
                }
            }
        }

        MutableComponent totalComp = Component.literal(String.valueOf(totalOresFound))
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
        sendClientChat(client, prefix().append(
                Component.translatable("oreradar.scan.footer", totalComp).withStyle(ChatFormatting.GRAY)
        ));
    }

    private static void sendNoneFound(
            Minecraft client,
            int radius,
            OreType filter,
            int loadedChunksScanned,
            boolean fullHeight
    ) {
        Component noneComponent = (filter != null)
                ? Component.translatable("oreradar.scan.none_filtered", filter.getDisplayName(), radius + "m")
                : Component.translatable("oreradar.scan.none", radius + "m");
        sendClientChat(client, prefix().append(noneComponent.copy().withStyle(ChatFormatting.RED)));

        if (loadedChunksScanned == 0) {
            sendClientChat(client, Component.literal("   » ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("oreradar.scan.hint_no_chunks").withStyle(ChatFormatting.GRAY)));
            return;
        }
        if (!fullHeight && (filter == OreType.ANCIENT_DEBRIS || filter == OreType.DIAMOND)) {
            sendClientChat(client, Component.literal("   » ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("oreradar.scan.hint_fullheight").withStyle(ChatFormatting.GRAY)));
        } else if (!client.isLocalServer()) {
            sendClientChat(client, Component.literal("   » ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("oreradar.scan.hint_antixray", loadedChunksScanned).withStyle(ChatFormatting.GRAY)));
        }
    }

    private static Component resolveBlockLabel(Block block) {
        Component name = block.getName();
        return name.getString().isBlank() ? OreType.OTHER.getDisplayName() : name;
    }

    private static MutableComponent buildClickableCoord(BlockPos pos, ChatFormatting color) {
        String coordStr = "X: " + pos.getX() + ", Y: " + pos.getY() + ", Z: " + pos.getZ();
        String copyPayload = pos.getX() + " " + pos.getY() + " " + pos.getZ();

        MutableComponent hoverText = Component.translatable("oreradar.scan.copy_hint")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("\n"))
                .append(Component.literal(copyPayload).withStyle(color));

        return Component.literal("[" + coordStr + "]")
                .withStyle(style -> style
                        .withColor(color)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.CopyToClipboard(copyPayload))
                        .withHoverEvent(new HoverEvent.ShowText(hoverText))
                );
    }
}
