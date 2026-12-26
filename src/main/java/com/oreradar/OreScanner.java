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
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

public final class OreScanner {
    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 64;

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
        OreType.OreLookup lookup = OreType.getLookup(config.isIncludeRawBlocks(), config.isIncludeModdedOres());

        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        Vec3 playerPos = player.position();

        double px = playerPos.x;
        double py = playerPos.y;
        double pz = playerPos.z;
        double radiusSq = (double) radius * radius;

        int minX = ScanMath.minBlockCoord(px, radius);
        int maxX = ScanMath.maxBlockCoord(px, radius);
        int minY = Math.max(level.getMinY(), ScanMath.minBlockCoord(py, radius));
        int maxY = Math.min(level.getMaxY(), ScanMath.maxBlockCoord(py, radius));
        int minZ = ScanMath.minBlockCoord(pz, radius);
        int maxZ = ScanMath.maxBlockCoord(pz, radius);

        Map<OreType, OreDetectionResult> vanillaOres = new EnumMap<>(OreType.class);
        Map<Block, OreDetectionResult> moddedOres = new IdentityHashMap<>();
        int totalOresFound = 0;

        if (minX <= maxX && minY <= maxY && minZ <= maxZ) {
            Predicate<BlockState> sectionPredicate = (filter == null)
                    ? lookup::isOre
                    : state -> lookup.matchesFilter(state, filter);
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

                        double sectionDistSq = chunkDxzSq + ScanMath.distSqPointToSegment(py, startY + 0.5, endY + 0.5);
                        if (sectionDistSq > radiusSq) {
                            continue;
                        }

                        PalettedContainer<BlockState> states = section.getStates();
                        // Palette-level check skips entire 16x16x16 section if no matching ore exists in its palette
                        if (!states.maybeHas(sectionPredicate)) {
                            continue;
                        }

                        // Register-cached last non-ore BlockState skips ~90% of contiguous underground blocks in 1 cycle
                        BlockState lastNonOre = airState;

                        // Iterate Y -> Z -> X to match PalettedContainer's linear memory layout
                        for (int y = startY; y <= endY; y++) {
                            double dy = (y + 0.5) - py;
                            double dySq = dy * dy;
                            double remZ = radiusSq - dySq;
                            if (remZ < 0.0) continue;

                            double maxDz = Math.sqrt(remZ);
                            int z0 = Math.max(startZ, ScanMath.minBlockCoord(pz, maxDz));
                            int z1 = Math.min(endZ, ScanMath.maxBlockCoord(pz, maxDz));
                            if (z0 > z1) continue;

                            int localY = y & 15;

                            for (int z = z0; z <= z1; z++) {
                                double dz = (z + 0.5) - pz;
                                double dyzSq = dySq + dz * dz;
                                double remX = radiusSq - dyzSq;
                                if (remX < 0.0) continue;

                                double maxDx = Math.sqrt(remX);
                                int x0 = Math.max(startX, ScanMath.minBlockCoord(px, maxDx));
                                int x1 = Math.min(endX, ScanMath.maxBlockCoord(px, maxDx));
                                if (x0 > x1) continue;

                                int localZ = z & 15;

                                for (int x = x0; x <= x1; x++) {
                                    BlockState state = states.get(x & 15, localY, localZ);
                                    if (state == lastNonOre) {
                                        continue;
                                    }

                                    OreType ore = lookup.classify(state);
                                    if (ore == null || (filter != null && ore != filter)) {
                                        lastNonOre = state;
                                        continue;
                                    }

                                    double dx = (x + 0.5) - px;
                                    double distSq = dyzSq + dx * dx;
                                    if (distSq > radiusSq) {
                                        continue;
                                    }

                                    if (ore == OreType.OTHER) {
                                        Block block = state.getBlock();
                                        moddedOres.computeIfAbsent(block, b -> new OreDetectionResult(OreType.OTHER, resolveBlockLabel(b), detailed))
                                                  .addBlock(x, y, z, distSq);
                                    } else {
                                        vanillaOres.computeIfAbsent(ore, o -> new OreDetectionResult(o, o.getDisplayName(), detailed))
                                                   .addBlock(x, y, z, distSq);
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
            Component noneComponent = (filter != null)
                    ? Component.translatable("oreradar.scan.none_filtered", filter.getDisplayName(), radius + "m")
                    : Component.translatable("oreradar.scan.none", radius + "m");
            sendClientChat(client, prefix().append(noneComponent.copy().withStyle(ChatFormatting.RED)));
            return;
        }

        // Output header
        MutableComponent radiusComp = Component.literal(radius + "m").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
        MutableComponent headerBody = (filter != null)
                ? Component.translatable("oreradar.scan.header_filtered",
                        filter.getDisplayName().copy().withStyle(style -> style.withColor(filter.getColorRgb()).withBold(true)),
                        radiusComp)
                : Component.translatable("oreradar.scan.header", radiusComp);
        sendClientChat(client, prefix().append(headerBody.withStyle(ChatFormatting.GRAY)));

        // Combine & sort: vanilla ores by rarity priority, modded ores by nearest squared distance
        List<OreDetectionResult> sortedResults = new ArrayList<>(vanillaOres.size() + moddedOres.size());
        sortedResults.addAll(vanillaOres.values());
        sortedResults.addAll(moddedOres.values());
        sortedResults.sort(Comparator
                .comparingInt((OreDetectionResult r) -> r.getOreType().getPriority())
                .thenComparingDouble(OreDetectionResult::getMinDistanceSq));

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

            if (detailed) {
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
