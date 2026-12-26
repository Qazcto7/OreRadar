package com.oreradar;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

import java.util.Locale;

public final class OreRadarClient implements ClientModInitializer {
    public static final String MOD_ID = "oreradar";

    private static final KeyMapping.Category ORE_RADAR_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"));

    private static final SuggestionProvider<FabricClientCommandSource> ORE_TYPE_SUGGESTIONS = (context, builder) -> {
        String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String id : OreType.allIds()) {
            if (id.startsWith(remaining)) {
                builder.suggest(id);
            }
        }
        return builder.buildFuture();
    };

    private KeyMapping scanKeyMapping;

    @Override
    public void onInitializeClient() {
        // 1. Load persistent client config (config/oreradar.json)
        OreRadarConfig.loadDefault();

        // 2. Register IN_GAME scoped keybind (Fabric 26.4 KeyMappingContext API prevents false screen conflicts)
        scanKeyMapping = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(
                        "key.oreradar.scan",
                        InputConstants.Type.KEYBOARD,
                        InputConstants.KEY_O,
                        ORE_RADAR_CATEGORY
                ),
                KeyMappingContext.IN_GAME
        );

        // 3. Invalidate precomputed ore lookup table on datapack tag sync and world/server switches
        CommonLifecycleEvents.TAGS_LOADED.register((registries, isClient) -> {
            if (isClient) {
                OreType.clearCache();
            }
        });
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> OreType.clearCache());

        // 4. Client tick listener for key press (trigger at most once per tick, only while in-game)
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean inGame = KeyMappingContext.IN_GAME.isActive(client)
                    && client.gui != null
                    && client.gui.overlay() == null
                    && client.player != null
                    && client.level != null;

            boolean triggered = false;
            while (scanKeyMapping.consumeClick()) {
                triggered = true;
            }

            if (triggered && inGame) {
                OreScanner.scan(client, OreRadarConfig.get().getDefaultRadius(), false);
            }
        });

        // 5. Register client commands: /oreradar and /orescan
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
            registerCommands(dispatcher, "oreradar");
            registerCommands(dispatcher, "orescan");
        });
    }

    private void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher, String commandName) {
        dispatcher.register(
            ClientCommands.literal(commandName)
                .executes(context -> {
                    OreScanner.scan(context.getSource().getClient(), OreRadarConfig.get().getDefaultRadius(), false);
                    return 1;
                })
                .then(ClientCommands.literal("help")
                    .executes(context -> {
                        sendHelp(context.getSource().getClient(), commandName);
                        return 1;
                    })
                )
                .then(ClientCommands.literal("detail")
                    .executes(context -> {
                        OreScanner.scan(context.getSource().getClient(), OreRadarConfig.get().getDefaultRadius(), true);
                        return 1;
                    })
                    .then(ClientCommands.argument("radius", IntegerArgumentType.integer(OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS))
                        .executes(context -> {
                            int radius = IntegerArgumentType.getInteger(context, "radius");
                            OreScanner.scan(context.getSource().getClient(), radius, true);
                            return 1;
                        })
                    )
                )
                .then(ClientCommands.literal("filter")
                    .then(ClientCommands.argument("ore", StringArgumentType.word())
                        .suggests(ORE_TYPE_SUGGESTIONS)
                        .executes(context -> runFilteredScan(
                                context.getSource().getClient(),
                                StringArgumentType.getString(context, "ore"),
                                OreRadarConfig.get().getDefaultRadius(),
                                false
                        ))
                        .then(ClientCommands.literal("detail")
                            .executes(context -> runFilteredScan(
                                    context.getSource().getClient(),
                                    StringArgumentType.getString(context, "ore"),
                                    OreRadarConfig.get().getDefaultRadius(),
                                    true
                            ))
                        )
                        .then(ClientCommands.argument("radius", IntegerArgumentType.integer(OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS))
                            .executes(context -> runFilteredScan(
                                    context.getSource().getClient(),
                                    StringArgumentType.getString(context, "ore"),
                                    IntegerArgumentType.getInteger(context, "radius"),
                                    false
                            ))
                            .then(ClientCommands.literal("detail")
                                .executes(context -> runFilteredScan(
                                        context.getSource().getClient(),
                                        StringArgumentType.getString(context, "ore"),
                                        IntegerArgumentType.getInteger(context, "radius"),
                                        true
                                ))
                            )
                        )
                    )
                )
                .then(ClientCommands.literal("config")
                    .executes(context -> {
                        sendConfigStatus(context.getSource().getClient());
                        return 1;
                    })
                    .then(ClientCommands.literal("radius")
                        .then(ClientCommands.argument("value", IntegerArgumentType.integer(OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS))
                            .executes(context -> {
                                int value = IntegerArgumentType.getInteger(context, "value");
                                OreRadarConfig.get().setDefaultRadius(value);
                                OreRadarConfig.saveDefault();
                                OreScanner.sendClientChat(context.getSource().getClient(), OreScanner.prefix().append(
                                        Component.translatable("oreradar.config.updated_radius",
                                                Component.literal(value + "m").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                                                .withStyle(ChatFormatting.GREEN)
                                ));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommands.literal("rawblocks")
                        .then(ClientCommands.argument("enabled", BoolArgumentType.bool())
                            .executes(context -> {
                                boolean enabled = BoolArgumentType.getBool(context, "enabled");
                                OreRadarConfig.get().setIncludeRawBlocks(enabled);
                                OreRadarConfig.saveDefault();
                                sendToggleFeedback(context.getSource().getClient(), "oreradar.config.option.rawblocks", enabled);
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommands.literal("modded")
                        .then(ClientCommands.argument("enabled", BoolArgumentType.bool())
                            .executes(context -> {
                                boolean enabled = BoolArgumentType.getBool(context, "enabled");
                                OreRadarConfig.get().setIncludeModdedOres(enabled);
                                OreRadarConfig.saveDefault();
                                sendToggleFeedback(context.getSource().getClient(), "oreradar.config.option.modded", enabled);
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommands.literal("direction")
                        .then(ClientCommands.argument("enabled", BoolArgumentType.bool())
                            .executes(context -> {
                                boolean enabled = BoolArgumentType.getBool(context, "enabled");
                                OreRadarConfig.get().setShowDirection(enabled);
                                OreRadarConfig.saveDefault();
                                sendToggleFeedback(context.getSource().getClient(), "oreradar.config.option.direction", enabled);
                                return 1;
                            })
                        )
                    )
                )
                .then(ClientCommands.argument("radius", IntegerArgumentType.integer(OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS))
                    .executes(context -> {
                        int radius = IntegerArgumentType.getInteger(context, "radius");
                        OreScanner.scan(context.getSource().getClient(), radius, false);
                        return 1;
                    })
                    .then(ClientCommands.literal("detail")
                        .executes(context -> {
                            int radius = IntegerArgumentType.getInteger(context, "radius");
                            OreScanner.scan(context.getSource().getClient(), radius, true);
                            return 1;
                        })
                    )
                )
        );
    }

    private int runFilteredScan(Minecraft client, String oreId, int radius, boolean detailed) {
        OreType filter = OreType.byId(oreId);
        if (filter == null) {
            OreScanner.sendClientChat(client, OreScanner.prefix().append(
                    Component.translatable("oreradar.filter.unknown",
                            Component.literal(oreId).withStyle(ChatFormatting.YELLOW),
                            String.join(", ", OreType.allIds()))
                            .withStyle(ChatFormatting.RED)
            ));
            return 0;
        }
        OreScanner.scan(client, radius, detailed, filter);
        return 1;
    }

    private void sendToggleFeedback(Minecraft client, String optionKey, boolean enabled) {
        Component stateComp = Component.translatable(enabled ? "oreradar.config.on" : "oreradar.config.off")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD);
        OreScanner.sendClientChat(client, OreScanner.prefix().append(
                Component.translatable("oreradar.config.updated_toggle",
                        Component.translatable(optionKey).withStyle(ChatFormatting.WHITE),
                        stateComp)
                        .withStyle(ChatFormatting.GRAY)
        ));
    }

    private void sendConfigStatus(Minecraft client) {
        OreRadarConfig cfg = OreRadarConfig.get();
        OreScanner.sendClientChat(client, OreScanner.prefix().append(
                Component.translatable("oreradar.config.header").withStyle(ChatFormatting.GRAY)
        ));
        OreScanner.sendClientChat(client, Component.literal("   » ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.translatable("oreradar.config.option.radius").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(cfg.getDefaultRadius() + "m").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)));
        sendConfigBoolLine(client, "oreradar.config.option.rawblocks", cfg.isIncludeRawBlocks());
        sendConfigBoolLine(client, "oreradar.config.option.modded", cfg.isIncludeModdedOres());
        sendConfigBoolLine(client, "oreradar.config.option.direction", cfg.isShowDirection());
    }

    private void sendConfigBoolLine(Minecraft client, String optionKey, boolean value) {
        Component stateComp = Component.translatable(value ? "oreradar.config.on" : "oreradar.config.off")
                .withStyle(value ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD);
        OreScanner.sendClientChat(client, Component.literal("   » ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.translatable(optionKey).withStyle(ChatFormatting.GRAY))
                .append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY))
                .append(stateComp));
    }

    private void sendHelp(Minecraft client, String commandName) {
        if (client == null) return;

        Component divider = Component.literal("----------------------------------------")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH);

        MutableComponent keyBadge = Component.empty()
                .append(Component.literal("[").withStyle(ChatFormatting.WHITE))
                .append(scanKeyMapping.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
                .append(Component.literal("]").withStyle(ChatFormatting.WHITE));

        int defaultRadius = OreRadarConfig.get().getDefaultRadius();

        OreScanner.sendClientChat(client, divider);
        OreScanner.sendClientChat(client, Component.translatable("oreradar.help.title")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName, "oreradar.help.scan", defaultRadius + "m"));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " <radius>", "oreradar.help.radius", OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " detail [radius]", "oreradar.help.detail"));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " filter <ore> [radius] [detail]", "oreradar.help.filter"));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " config [radius|rawblocks|modded|direction]", "oreradar.help.config"));
        OreScanner.sendClientChat(client, Component.translatable("oreradar.help.keybind", keyBadge).withStyle(ChatFormatting.GRAY));
        OreScanner.sendClientChat(client, Component.translatable("oreradar.help.keybind_note").withStyle(ChatFormatting.DARK_GRAY));
        OreScanner.sendClientChat(client, Component.translatable("oreradar.help.tip").withStyle(ChatFormatting.GREEN));
        OreScanner.sendClientChat(client, divider);
    }

    private MutableComponent buildHelpCommandLine(String usage, String descKey, Object... args) {
        return Component.empty()
                .append(Component.literal(usage).withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable(descKey, args).withStyle(ChatFormatting.GRAY));
    }
}
