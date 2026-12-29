package com.oreradar;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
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

import java.util.function.Consumer;
import java.util.stream.Collectors;

public final class OreRadarClient implements ClientModInitializer {
    public static final String MOD_ID = "oreradar";

    private static final KeyMapping.Category ORE_RADAR_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"));

    private static final SuggestionProvider<FabricClientCommandSource> ORE_TYPE_SUGGESTIONS = (context, builder) -> {
        String remaining = OreType.normalizeQuery(builder.getRemaining());
        for (String id : OreType.allIds()) {
            if (id.startsWith(remaining)) {
                builder.suggest(id);
            }
        }
        if (!remaining.isEmpty()) {
            for (String alias : OreType.suggestedAliases()) {
                if (alias.startsWith(remaining)) {
                    builder.suggest(alias);
                }
            }
        }
        return builder.buildFuture();
    };

    private static final SuggestionProvider<FabricClientCommandSource> SECOND_ARG_SUGGESTIONS = (context, builder) -> {
        String firstArg = StringArgumentType.getString(context, "target");
        String remaining = OreType.normalizeQuery(builder.getRemaining());
        if ("detail".startsWith(remaining)) {
            builder.suggest("detail");
        }
        if (tryParseInt(firstArg) != null) {
            for (String id : OreType.allIds()) {
                if (id.startsWith(remaining)) {
                    builder.suggest(id);
                }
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
                    .then(buildBoolConfigNode("rawblocks", "oreradar.config.option.rawblocks", v -> OreRadarConfig.get().setIncludeRawBlocks(v)))
                    .then(buildBoolConfigNode("modded", "oreradar.config.option.modded", v -> OreRadarConfig.get().setIncludeModdedOres(v)))
                    .then(buildBoolConfigNode("direction", "oreradar.config.option.direction", v -> OreRadarConfig.get().setShowDirection(v)))
                    .then(buildBoolConfigNode("fullheight", "oreradar.config.option.fullheight", v -> OreRadarConfig.get().setFullHeightScan(v)))
                    .then(ClientCommands.literal("reset")
                        .executes(context -> {
                            OreRadarConfig.resetDefault();
                            OreScanner.sendClientChat(context.getSource().getClient(), OreScanner.prefix().append(
                                    Component.translatable("oreradar.config.reset").withStyle(ChatFormatting.GREEN)
                            ));
                            return 1;
                        })
                    )
                )
                // Unified direct shorthand: /oreradar <ore|radius> [radius|ore|detail] [detail]
                // Avoids Brigadier sibling-argument ambiguity between <radius> and <ore> while supporting:
                //   /oreradar Netherite | /oreradar neth 120 | /oreradar deb detail | /oreradar 64 | /oreradar 64 dia
                .then(ClientCommands.argument("target", StringArgumentType.word())
                    .suggests(ORE_TYPE_SUGGESTIONS)
                    .executes(context -> runShorthandScan(
                            context.getSource().getClient(),
                            StringArgumentType.getString(context, "target"),
                            null,
                            false
                    ))
                    .then(ClientCommands.literal("detail")
                        .executes(context -> runShorthandScan(
                                context.getSource().getClient(),
                                StringArgumentType.getString(context, "target"),
                                null,
                                true
                        ))
                    )
                    .then(ClientCommands.argument("second", StringArgumentType.word())
                        .suggests(SECOND_ARG_SUGGESTIONS)
                        .executes(context -> runShorthandScan(
                                context.getSource().getClient(),
                                StringArgumentType.getString(context, "target"),
                                StringArgumentType.getString(context, "second"),
                                false
                        ))
                        .then(ClientCommands.literal("detail")
                            .executes(context -> runShorthandScan(
                                    context.getSource().getClient(),
                                    StringArgumentType.getString(context, "target"),
                                    StringArgumentType.getString(context, "second"),
                                    true
                            ))
                        )
                    )
                )
        );
    }

    private LiteralArgumentBuilder<FabricClientCommandSource> buildBoolConfigNode(
            String literal,
            String optionKey,
            Consumer<Boolean> setter
    ) {
        return ClientCommands.literal(literal)
                .then(ClientCommands.argument("enabled", BoolArgumentType.bool())
                        .executes(context -> {
                            boolean enabled = BoolArgumentType.getBool(context, "enabled");
                            setter.accept(enabled);
                            OreRadarConfig.saveDefault();
                            sendToggleFeedback(context.getSource().getClient(), optionKey, enabled);
                            return 1;
                        })
                );
    }

    private int runShorthandScan(Minecraft client, String firstArg, String secondArg, boolean detailed) {
        Integer firstNum = tryParseInt(firstArg);
        if (firstNum != null) {
            if (!validateRadius(client, firstNum)) {
                return 0;
            }
            if (secondArg == null) {
                OreScanner.scan(client, firstNum, detailed);
                return 1;
            }
            if ("detail".equalsIgnoreCase(secondArg)) {
                OreScanner.scan(client, firstNum, true);
                return 1;
            }
            return runFilteredScan(client, secondArg, firstNum, detailed);
        }

        int radius = OreRadarConfig.get().getDefaultRadius();
        if (secondArg != null) {
            if ("detail".equalsIgnoreCase(secondArg)) {
                detailed = true;
            } else {
                Integer secondNum = tryParseInt(secondArg);
                if (secondNum == null || !validateRadius(client, secondNum)) {
                    if (secondNum == null) {
                        sendRadiusRangeError(client);
                    }
                    return 0;
                }
                radius = secondNum;
            }
        }
        return runFilteredScan(client, firstArg, radius, detailed);
    }

    private boolean validateRadius(Minecraft client, int radius) {
        if (radius < OreScanner.MIN_RADIUS || radius > OreScanner.MAX_RADIUS) {
            sendRadiusRangeError(client);
            return false;
        }
        return true;
    }

    private void sendRadiusRangeError(Minecraft client) {
        OreScanner.sendClientChat(client, OreScanner.prefix().append(
                Component.translatable("oreradar.scan.radius_out_of_range", OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS)
                        .withStyle(ChatFormatting.RED)
        ));
    }

    static Integer tryParseInt(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        int start = (token.charAt(0) == '-' || token.charAt(0) == '+') ? 1 : 0;
        if (start == token.length() || token.length() - start > 9) {
            return null;
        }
        for (int i = start; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c < '0' || c > '9') {
                return null;
            }
        }
        return Integer.parseInt(token);
    }

    private int runFilteredScan(Minecraft client, String oreQuery, int radius, boolean detailed) {
        return switch (OreType.resolve(oreQuery)) {
            case OreType.MatchResult.Exact(OreType filter) -> {
                OreScanner.scan(client, radius, detailed, filter);
                yield 1;
            }
            case OreType.MatchResult.Ambiguous(var matches) -> {
                String options = matches.stream().map(OreType::getId).collect(Collectors.joining(", "));
                OreScanner.sendClientChat(client, OreScanner.prefix().append(
                        Component.translatable("oreradar.filter.ambiguous",
                                Component.literal(oreQuery).withStyle(ChatFormatting.YELLOW),
                                options)
                                .withStyle(ChatFormatting.YELLOW)
                ));
                yield 0;
            }
            case OreType.MatchResult.None _ -> {
                OreScanner.sendClientChat(client, OreScanner.prefix().append(
                        Component.translatable("oreradar.filter.unknown",
                                Component.literal(oreQuery).withStyle(ChatFormatting.YELLOW),
                                String.join(", ", OreType.allIds()))
                                .withStyle(ChatFormatting.RED)
                ));
                yield 0;
            }
        };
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
        sendConfigBoolLine(client, "oreradar.config.option.fullheight", cfg.isFullHeightScan());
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
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " <ore> [radius] [detail]", "oreradar.help.ore"));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " <radius>", "oreradar.help.radius", OreScanner.MIN_RADIUS, OreScanner.MAX_RADIUS));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " detail [radius]", "oreradar.help.detail"));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " filter <ore> [radius] [detail]", "oreradar.help.filter"));
        OreScanner.sendClientChat(client, buildHelpCommandLine("/" + commandName + " config [radius|rawblocks|modded|direction|fullheight|reset]", "oreradar.help.config"));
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
