package com.divarchanger;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class DivarChangerClient implements ClientModInitializer {
    private static final Path CONFIG_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("divarchanger_buyer.txt");

    private static final Path STATE_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("divarchanger_enabled.txt");

    private static final Path TEMPLATE_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("divarchanger_template.json");

    private static String fakeBuyer = "Player123";
    private static boolean isEnabled = true;

    @Override
    public void onInitializeClient() {
        loadBuyer();
        loadState();

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("divaron")
                    .executes(context -> {
                        isEnabled = true;
                        saveState();
                        context.getSource().sendFeedback(
                                Text.literal("[DivarChanger] ").formatted(Formatting.GREEN)
                                        .append(Text.literal("Roshan shod (ON).").formatted(Formatting.WHITE))
                        );
                        return 1;
                    })
            );

            dispatcher.register(ClientCommandManager.literal("divaroff")
                    .executes(context -> {
                        isEnabled = false;
                        saveState();
                        context.getSource().sendFeedback(
                                Text.literal("[DivarChanger] ").formatted(Formatting.RED)
                                        .append(Text.literal("Khamoosh shod (OFF).").formatted(Formatting.WHITE))
                        );
                        return 1;
                    })
            );

            dispatcher.register(ClientCommandManager.literal("setbuyer")
                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString())
                            .executes(context -> {
                                fakeBuyer = StringArgumentType.getString(context, "name").trim();
                                saveBuyer();
                                context.getSource().sendFeedback(
                                        Text.literal("[DivarChanger] ").formatted(Formatting.GREEN)
                                                .append(Text.literal("Esm kharidar shod: ").formatted(Formatting.WHITE))
                                                .append(Text.literal(fakeBuyer).setStyle(Style.EMPTY.withColor(0xF7A8D8)))
                                );
                                return 1;
                            })
                    )
            );

            dispatcher.register(ClientCommandManager.literal("testdivar")
                    .executes(context -> {
                        try {
                            if (Files.exists(TEMPLATE_FILE)) {
                                String json = Files.readString(TEMPLATE_FILE, StandardCharsets.UTF_8);
                                MutableText savedText = Text.Serialization.fromJson(json, registryAccess);
                                if (savedText != null) {
                                    String plain = savedText.getString();
                                    if (plain.startsWith("[Divar] ") && plain.contains(" just bought ")) {
                                        String afterPrefix = plain.substring("[Divar] ".length());
                                        int spaceIdx = afterPrefix.indexOf(' ');
                                        if (spaceIdx > 0) {
                                            String oldBuyer = afterPrefix.substring(0, spaceIdx);
                                            context.getSource().sendFeedback(replaceFirstInText(savedText, oldBuyer, fakeBuyer, new boolean[]{false}));
                                            return 1;
                                        }
                                    }
                                }
                            }
                        } catch (Exception ignored) {
                        }

                        MutableText preview = Text.empty()
                                .append(Text.literal("[").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                                .append(Text.literal("Divar").setStyle(Style.EMPTY.withColor(Formatting.WHITE).withBold(true)))
                                .append(Text.literal("]").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                                .append(Text.literal(" " + fakeBuyer).setStyle(Style.EMPTY.withColor(0xF7A8D8).withBold(false)))
                                .append(Text.literal(" just bought ").setStyle(Style.EMPTY.withColor(0xE2F1FF).withBold(false)))
                                .append(Text.literal("x4 ").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(false)))
                                .append(Text.literal("سیگار ").setStyle(Style.EMPTY.withColor(Formatting.YELLOW).withBold(false)))
                                .append(Text.literal("بهمن ").setStyle(Style.EMPTY.withColor(0xE87A24).withBold(false)))
                                .append(Text.literal("for ").setStyle(Style.EMPTY.withColor(0xE2F1FF).withBold(true)))
                                .append(Text.literal("$12.").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true)));
                        context.getSource().sendFeedback(preview);
                        return 1;
                    })
            );
        });

        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            if (overlay || !isEnabled) {
                return message;
            }
            String plain = message.getString();
            if (plain.startsWith("[Divar] ") && plain.contains(" just bought ")) {
                saveTemplate(message);
                String afterPrefix = plain.substring("[Divar] ".length());
                int spaceIdx = afterPrefix.indexOf(' ');
                if (spaceIdx > 0) {
                    String oldBuyer = afterPrefix.substring(0, spaceIdx);
                    return replaceFirstInText(message, oldBuyer, fakeBuyer, new boolean[]{false});
                }
            }
            return message;
        });
    }

    private static void saveTemplate(Text message) {
        try {
            ClientPlayNetworkHandler handler = MinecraftClient.getInstance().getNetworkHandler();
            if (handler != null) {
                String json = Text.Serialization.toJsonString(message, handler.getRegistryManager());
                Files.writeString(TEMPLATE_FILE, json, StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
        }
    }

    private static MutableText replaceFirstInText(Text text, String target, String replacement, boolean[] replaced) {
        MutableText result = text.copyContentOnly().setStyle(text.getStyle());
        String ownStr = result.getString();
        if (!replaced[0] && ownStr.contains(target)) {
            int idx = ownStr.indexOf(target);
            String newStr = ownStr.substring(0, idx) + replacement + ownStr.substring(idx + target.length());
            result = Text.literal(newStr).setStyle(text.getStyle());
            replaced[0] = true;
        }
        for (Text sibling : text.getSiblings()) {
            result.append(replaceFirstInText(sibling, target, replacement, replaced));
        }
        return result;
    }

    private static void loadBuyer() {
        try {
            if (Files.exists(CONFIG_FILE)) {
                String saved = Files.readString(CONFIG_FILE, StandardCharsets.UTF_8).trim();
                if (!saved.isEmpty()) {
                    fakeBuyer = saved;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void saveBuyer() {
        try {
            Files.writeString(CONFIG_FILE, fakeBuyer, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    private static void loadState() {
        try {
            if (Files.exists(STATE_FILE)) {
                String saved = Files.readString(STATE_FILE, StandardCharsets.UTF_8).trim();
                if (!saved.isEmpty()) {
                    isEnabled = Boolean.parseBoolean(saved);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void saveState() {
        try {
            Files.writeString(STATE_FILE, Boolean.toString(isEnabled), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
